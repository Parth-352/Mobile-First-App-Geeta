package com.example.data.local

import android.content.Context
import android.util.Log
import com.example.data.CuratedShlokaCatalog
import com.example.data.GitaVoicePersona
import com.example.data.NarrationStage
import com.example.data.RealLifeExample
import com.example.data.SeekhStory
import com.example.data.ShlokaContent
import com.example.data.ShlokaLocalCache
import com.example.data.ShlokaPreview
import com.example.data.WordMeaning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Repository abstracting Room database access for locally cached shloka text,
 * chapter verse previews, and voice narration audio metadata.
 *
 * Exposes reactive [Flow] streams for instant UI hydration and ensures all database
 * and disk I/O runs safely off the main thread.
 */
class GitaCacheRepository(
    context: Context,
    private val database: GitaCacheDatabase = GitaCacheDatabase.getInstance(context)
) {

    companion object {
        private const val TAG = "GitaCacheRepository"
    }

    private val appContext = context.applicationContext
    private val shlokaDao = database.shlokaCacheDao()
    private val previewDao = database.shlokaPreviewDao()
    private val audioDao = database.audioMetadataDao()

    fun observeCachedShlokas(): Flow<Map<String, ShlokaContent>> =
        shlokaDao.observeAllShlokas().map { entities ->
            entities.associate { entity ->
                entity.id to entity.toDomainModel()
            }
        }

    fun observeAllChapterPreviews(): Flow<Map<Int, Map<Int, ShlokaPreview>>> =
        previewDao.observeAllPreviews().map { entities ->
            val grouped = mutableMapOf<Int, MutableMap<Int, ShlokaPreview>>()
            entities.forEach { entity ->
                val chapterMap = grouped.getOrPut(entity.chapter) { mutableMapOf() }
                chapterMap[entity.verse] = ShlokaPreview(
                    chapter = entity.chapter,
                    verse = entity.verse,
                    sanskritFirstLine = entity.sanskritFirstLine,
                    themeTagMarathi = entity.themeTagMarathi
                )
            }
            grouped
        }

    fun observeCachedAudioShlokaIds(): Flow<Set<String>> =
        audioDao.observeAllAudioMetadata().map { list ->
            list.asSequence()
                .filter { it.chapter > 0 && it.verse > 0 && it.fileSizeBytes > 128L }
                .map { it.shlokaId }
                .toSet()
        }

    /**
     * Seeds Room with curated offline shlokas and migrates any legacy JSON-file cache entries
     * once so every previously opened verse and chapter preview is indexed in SQLite immediately.
     */
    suspend fun warmUpAndMigrateCache(legacyCache: ShlokaLocalCache) = withContext(Dispatchers.IO) {
        try {
            val now = System.currentTimeMillis()

            // 1. Seed curated offline starter shlokas & previews if Room is empty
            if (shlokaDao.getCachedShlokaCount() == 0) {
                val curatedEntities = CuratedShlokaCatalog.curatedShlokas.map { it.toEntity(now) }
                val curatedPreviews = CuratedShlokaCatalog.curatedShlokas.mapNotNull { it.toPreviewEntity(now) }
                shlokaDao.upsertShlokas(curatedEntities)
                if (curatedPreviews.isNotEmpty()) {
                    previewDao.upsertPreviews(curatedPreviews)
                }
            }

            // 2. Migrate any legacy file-based cached shlokas into Room
            val legacyShlokas = legacyCache.loadAllCachedShlokas()
            if (legacyShlokas.isNotEmpty()) {
                val entities = legacyShlokas.values.map { it.toEntity(now) }
                val previewEntities = legacyShlokas.values.mapNotNull { it.toPreviewEntity(now) }
                shlokaDao.upsertShlokas(entities)
                if (previewEntities.isNotEmpty()) {
                    previewDao.upsertPreviews(previewEntities)
                }
            }

            // 3. Migrate legacy chapter previews
            for (chapter in 1..18) {
                val legacyPreviews = legacyCache.loadChapterPreviews(chapter)
                if (legacyPreviews.isNotEmpty()) {
                    previewDao.upsertPreviews(
                        legacyPreviews.values.map { preview ->
                            CachedShlokaPreviewEntity(
                                id = preview.id,
                                chapter = preview.chapter,
                                verse = preview.verse,
                                sanskritFirstLine = preview.sanskritFirstLine,
                                themeTagMarathi = preview.themeTagMarathi,
                                cachedAtMs = now
                            )
                        }
                    )
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Cache warm-up/migration notice: ${e.message}")
        }
    }

    suspend fun getShloka(chapter: Int, verse: Int): ShlokaContent? = withContext(Dispatchers.IO) {
        val entity = shlokaDao.getShloka(chapter, verse) ?: return@withContext null
        shlokaDao.touchLastAccessed(entity.id, System.currentTimeMillis())
        entity.toDomainModel()
    }

    suspend fun saveShloka(shloka: ShlokaContent) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        shlokaDao.upsertShloka(shloka.toEntity(now))
        shloka.toPreviewEntity(now)?.let { previewDao.upsertPreview(it) }
    }

    suspend fun getChapterPreviews(chapter: Int): Map<Int, ShlokaPreview> = withContext(Dispatchers.IO) {
        previewDao.getChapterPreviews(chapter).associate { entity ->
            entity.verse to ShlokaPreview(
                chapter = entity.chapter,
                verse = entity.verse,
                sanskritFirstLine = entity.sanskritFirstLine,
                themeTagMarathi = entity.themeTagMarathi
            )
        }
    }

    suspend fun saveChapterPreviews(chapter: Int, previews: List<ShlokaPreview>) = withContext(Dispatchers.IO) {
        if (previews.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        val entities = previews.mapNotNull { preview ->
            val cleanLine = preview.sanskritFirstLine.trim()
            if (cleanLine.isBlank()) return@mapNotNull null
            CachedShlokaPreviewEntity(
                id = "ch${chapter}_v${preview.verse}",
                chapter = chapter,
                verse = preview.verse,
                sanskritFirstLine = cleanLine,
                themeTagMarathi = preview.themeTagMarathi.trim(),
                cachedAtMs = now
            )
        }
        if (entities.isNotEmpty()) {
            previewDao.upsertPreviews(entities)
        }
    }

    /**
     * Looks up cached audio metadata in Room and verifies the underlying WAV file still exists
     * on disk. Removes stale DB entries automatically if the file was deleted externally.
     */
    suspend fun getValidAudioMetadata(cacheKey: String): CachedAudioMetadataEntity? = withContext(Dispatchers.IO) {
        val record = audioDao.getAudioMetadata(cacheKey) ?: return@withContext null
        val file = File(record.filePath)
        if (!file.exists() || file.length() <= 128L) {
            audioDao.deleteAudioMetadata(cacheKey)
            return@withContext null
        }
        audioDao.touchLastPlayed(cacheKey, System.currentTimeMillis())
        record
    }

    suspend fun recordCachedAudio(
        cacheKey: String,
        shlokaId: String,
        chapter: Int,
        verse: Int,
        stage: NarrationStage,
        persona: GitaVoicePersona,
        file: File,
        durationMs: Int,
        sampleRateHz: Int
    ) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        audioDao.upsertAudioMetadata(
            CachedAudioMetadataEntity(
                cacheKey = cacheKey,
                shlokaId = shlokaId,
                chapter = chapter,
                verse = verse,
                stage = stage.name,
                voicePersona = persona.apiVoiceName,
                filePath = file.absolutePath,
                fileSizeBytes = file.length(),
                durationMs = durationMs.coerceAtLeast(0),
                sampleRateHz = sampleRateHz.coerceAtLeast(8000),
                createdAtMs = now,
                lastPlayedAtMs = now
            )
        )
    }

    /**
     * Clears all AI-generated shlokas, previews, and cached audio files + Room metadata,
     * then immediately restores the curated bundled shlokas so offline viewing stays instant.
     */
    suspend fun clearAllCaches() = withContext(Dispatchers.IO) {
        try {
            val allAudio = audioDao.getAllAudioMetadataOnce()
            allAudio.forEach { entry ->
                runCatching { File(entry.filePath).delete() }
            }
            audioDao.clearAllAudioMetadata()
            shlokaDao.clearAllShlokas()
            previewDao.clearAllPreviews()

            // Remove any leftover WAV files in persistent or temp voice cache directories
            listOf(
                File(appContext.filesDir, "gita_voice_cache"),
                File(appContext.cacheDir, "gita_voice_cache")
            ).forEach { dir ->
                runCatching {
                    dir.listFiles()?.forEach { it.delete() }
                }
            }

            // Re-seed curated bundled shlokas so offline access stays instantaneous
            val now = System.currentTimeMillis()
            shlokaDao.upsertShlokas(CuratedShlokaCatalog.curatedShlokas.map { it.toEntity(now) })
            previewDao.upsertPreviews(CuratedShlokaCatalog.curatedShlokas.mapNotNull { it.toPreviewEntity(now) })
        } catch (e: Exception) {
            Log.w(TAG, "Error clearing Room caches: ${e.message}")
        }
    }

    // --- Entity <-> Domain Mappers ---

    private fun ShlokaContent.toEntity(timestampMs: Long): CachedShlokaEntity {
        val wordsArr = JSONArray().apply {
            wordMeanings.forEach { wm ->
                put(JSONObject().apply {
                    put("sanskritWord", wm.sanskritWord)
                    put("marathiGloss", wm.marathiGloss)
                })
            }
        }
        val teachingsArr = JSONArray().apply {
            keyTeachings.forEach { put(it) }
        }
        val examplesArr = JSONArray().apply {
            realLifeExamples.forEach { ex ->
                put(JSONObject().apply {
                    put("domainLabel", ex.domainLabel)
                    put("title", ex.title)
                    put("situation", ex.situation)
                    put("gitaApplication", ex.gitaApplication)
                    put("outcome", ex.outcome)
                })
            }
        }
        return CachedShlokaEntity(
            id = id,
            chapter = chapter,
            verse = verse,
            chapterNameMarathi = chapterNameMarathi,
            themeTagMarathi = themeTagMarathi,
            sanskritDevanagari = sanskritDevanagari,
            transliteration = transliteration,
            marathiMeaning = marathiMeaning,
            wordMeaningsJson = wordsArr.toString(),
            keyTeachingsJson = teachingsArr.toString(),
            seekhStoryTitle = seekhStory.title,
            seekhStorySetup = seekhStory.setup,
            seekhStoryTurningPoint = seekhStory.turningPoint,
            seekhStoryMoralLesson = seekhStory.moralLesson,
            realLifeExamplesJson = examplesArr.toString(),
            generatedByAi = generatedByAi,
            cachedAtMs = timestampMs,
            lastAccessedAtMs = timestampMs
        )
    }

    private fun ShlokaContent.toPreviewEntity(timestampMs: Long): CachedShlokaPreviewEntity? {
        val firstLine = sanskritDevanagari.lineSequence().firstOrNull()?.trim().orEmpty()
        if (firstLine.isBlank()) return null
        return CachedShlokaPreviewEntity(
            id = id,
            chapter = chapter,
            verse = verse,
            sanskritFirstLine = firstLine,
            themeTagMarathi = themeTagMarathi,
            cachedAtMs = timestampMs
        )
    }

    private fun CachedShlokaEntity.toDomainModel(): ShlokaContent {
        val words = runCatching {
            val arr = JSONArray(wordMeaningsJson)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                WordMeaning(
                    sanskritWord = obj.optString("sanskritWord", ""),
                    marathiGloss = obj.optString("marathiGloss", "")
                )
            }
        }.getOrElse { emptyList() }

        val teachings = runCatching {
            val arr = JSONArray(keyTeachingsJson)
            (0 until arr.length()).map { arr.optString(it, "") }.filter { it.isNotBlank() }
        }.getOrElse { emptyList() }

        val examples = runCatching {
            val arr = JSONArray(realLifeExamplesJson)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                RealLifeExample(
                    domainLabel = obj.optString("domainLabel", "दैनंदिन जीवन"),
                    title = obj.optString("title", ""),
                    situation = obj.optString("situation", ""),
                    gitaApplication = obj.optString("gitaApplication", ""),
                    outcome = obj.optString("outcome", "")
                )
            }
        }.getOrElse { emptyList() }

        return ShlokaContent(
            id = id,
            chapter = chapter,
            verse = verse,
            chapterNameMarathi = chapterNameMarathi,
            themeTagMarathi = themeTagMarathi,
            sanskritDevanagari = sanskritDevanagari,
            transliteration = transliteration,
            wordMeanings = words,
            marathiMeaning = marathiMeaning,
            keyTeachings = teachings,
            seekhStory = SeekhStory(
                title = seekhStoryTitle.ifBlank { "बोधकथा" },
                setup = seekhStorySetup,
                turningPoint = seekhStoryTurningPoint,
                moralLesson = seekhStoryMoralLesson
            ),
            realLifeExamples = examples,
            generatedByAi = generatedByAi
        )
    }
}
