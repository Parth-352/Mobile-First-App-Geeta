package com.example.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Lightweight preview metadata shown immediately inside a chapter's full shloka checklist
 * without waiting to generate full stories/examples for unopened verses.
 */
data class ShlokaPreview(
    val chapter: Int,
    val verse: Int,
    val sanskritFirstLine: String,
    val themeTagMarathi: String
) {
    val id: String get() = "ch${chapter}_v${verse}"
}

/**
 * Persistent on-device JSON cache for AI-generated full [ShlokaContent] records and
 * chapter-level [ShlokaPreview] batches. Ensures previously opened shlokas and previews
 * load in milliseconds across app restarts, even offline.
 */
class ShlokaLocalCache(context: Context) {

    companion object {
        private const val TAG = "ShlokaLocalCache"
        private const val CACHE_FOLDER = "gita_shloka_cache"
    }

    private val cacheDir: File by lazy {
        File(context.filesDir, CACHE_FOLDER).apply { mkdirs() }
    }

    suspend fun loadAllCachedShlokas(): Map<String, ShlokaContent> = withContext(Dispatchers.IO) {
        val result = mutableMapOf<String, ShlokaContent>()
        try {
            cacheDir.listFiles { file ->
                file.isFile && file.name.startsWith("shloka_") && file.name.endsWith(".json")
            }?.forEach { file ->
                runCatching {
                    val content = decodeShloka(JSONObject(file.readText()))
                    result[content.id] = content
                }.onFailure { err ->
                    Log.w(TAG, "Skipping corrupt shloka cache ${file.name}: ${err.message}")
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed reading shloka disk cache: ${e.message}")
        }
        result
    }

    suspend fun loadShloka(chapter: Int, verse: Int): ShlokaContent? = withContext(Dispatchers.IO) {
        val file = File(cacheDir, "shloka_ch${chapter}_v${verse}.json")
        if (!file.exists()) return@withContext null
        runCatching { decodeShloka(JSONObject(file.readText())) }.getOrNull()
    }

    suspend fun saveShloka(shloka: ShlokaContent) = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(cacheDir, "shloka_${shloka.id}.json")
            file.writeText(encodeShloka(shloka).toString())
        }.onFailure { err ->
            Log.w(TAG, "Failed writing shloka cache ${shloka.id}: ${err.message}")
        }
    }

    suspend fun loadChapterPreviews(chapter: Int): Map<Int, ShlokaPreview> = withContext(Dispatchers.IO) {
        val file = File(cacheDir, "previews_ch${chapter}.json")
        if (!file.exists()) return@withContext emptyMap()
        runCatching {
            val arr = JSONArray(file.readText())
            val map = mutableMapOf<Int, ShlokaPreview>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val v = obj.optInt("verse", 0)
                val line = obj.optString("sanskritFirstLine", "").trim()
                val theme = obj.optString("themeTagMarathi", "").trim()
                if (v > 0 && line.isNotBlank()) {
                    map[v] = ShlokaPreview(chapter, v, line, theme)
                }
            }
            map
        }.getOrElse { emptyMap() }
    }

    suspend fun saveChapterPreviews(chapter: Int, newPreviews: List<ShlokaPreview>) = withContext(Dispatchers.IO) {
        if (newPreviews.isEmpty()) return@withContext
        runCatching {
            val existing = loadChapterPreviews(chapter).toMutableMap()
            newPreviews.forEach { existing[it.verse] = it }
            val arr = JSONArray()
            existing.values.sortedBy { it.verse }.forEach { preview ->
                arr.put(
                    JSONObject().apply {
                        put("chapter", preview.chapter)
                        put("verse", preview.verse)
                        put("sanskritFirstLine", preview.sanskritFirstLine)
                        put("themeTagMarathi", preview.themeTagMarathi)
                    }
                )
            }
            val file = File(cacheDir, "previews_ch${chapter}.json")
            file.writeText(arr.toString())
        }.onFailure { err ->
            Log.w(TAG, "Failed saving chapter $chapter previews: ${err.message}")
        }
    }

    suspend fun loadGuestQuestions(): List<GitaQuestionRecord> = withContext(Dispatchers.IO) {
        val file = File(cacheDir, "guest_questions.json")
        if (!file.exists()) return@withContext emptyList()
        runCatching {
            val arr = JSONArray(file.readText())
            val list = mutableListOf<GitaQuestionRecord>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val stepsArr = obj.optJSONArray("actionSteps") ?: JSONArray()
                val steps = (0 until stepsArr.length())
                    .mapNotNull { idx -> stepsArr.optString(idx, "").trim().takeIf { it.isNotEmpty() } }
                val id = obj.optString("id", "").trim()
                val qText = obj.optString("questionText", "").trim()
                val ans = obj.optString("marathiAnswer", "").trim()
                if (id.isNotBlank() && qText.isNotBlank() && ans.isNotBlank()) {
                    list.add(
                        GitaQuestionRecord(
                            id = id,
                            questionText = qText,
                            shlokaRef = obj.optString("shlokaRef", "श्रीमद्भगवद्गीता"),
                            sanskritVerse = obj.optString("sanskritVerse", ""),
                            marathiAnswer = ans,
                            seekhSummary = obj.optString("seekhSummary", ""),
                            actionSteps = steps
                        )
                    )
                }
            }
            list
        }.getOrElse { emptyList() }
    }

    suspend fun saveGuestQuestions(questions: List<GitaQuestionRecord>) = withContext(Dispatchers.IO) {
        runCatching {
            val arr = JSONArray()
            questions.take(40).forEach { record ->
                val stepsArr = JSONArray()
                record.actionSteps.forEach { stepsArr.put(it) }
                arr.put(
                    JSONObject().apply {
                        put("id", record.id)
                        put("questionText", record.questionText)
                        put("shlokaRef", record.shlokaRef)
                        put("sanskritVerse", record.sanskritVerse)
                        put("marathiAnswer", record.marathiAnswer)
                        put("seekhSummary", record.seekhSummary)
                        put("actionSteps", stepsArr)
                    }
                )
            }
            File(cacheDir, "guest_questions.json").writeText(arr.toString())
        }.onFailure { err ->
            Log.w(TAG, "Failed saving guest Ask Gita history: ${err.message}")
        }
    }

    suspend fun clearAllCache() = withContext(Dispatchers.IO) {
        runCatching {
            cacheDir.listFiles()?.forEach { it.delete() }
        }.onFailure { err ->
            Log.w(TAG, "Failed clearing local cache: ${err.message}")
        }
    }

    private fun encodeShloka(shloka: ShlokaContent): JSONObject = JSONObject().apply {
        put("id", shloka.id)
        put("chapter", shloka.chapter)
        put("verse", shloka.verse)
        put("chapterNameMarathi", shloka.chapterNameMarathi)
        put("themeTagMarathi", shloka.themeTagMarathi)
        put("sanskritDevanagari", shloka.sanskritDevanagari)
        put("transliteration", shloka.transliteration)
        put("marathiMeaning", shloka.marathiMeaning)
        put("generatedByAi", shloka.generatedByAi)

        val words = JSONArray()
        shloka.wordMeanings.forEach { wm ->
            words.put(JSONObject().apply {
                put("sanskritWord", wm.sanskritWord)
                put("marathiGloss", wm.marathiGloss)
            })
        }
        put("wordMeanings", words)

        val teachings = JSONArray()
        shloka.keyTeachings.forEach { teachings.put(it) }
        put("keyTeachings", teachings)

        put("seekhStory", JSONObject().apply {
            put("title", shloka.seekhStory.title)
            put("setup", shloka.seekhStory.setup)
            put("turningPoint", shloka.seekhStory.turningPoint)
            put("moralLesson", shloka.seekhStory.moralLesson)
        })

        val examples = JSONArray()
        shloka.realLifeExamples.forEach { ex ->
            examples.put(JSONObject().apply {
                put("domainLabel", ex.domainLabel)
                put("title", ex.title)
                put("situation", ex.situation)
                put("gitaApplication", ex.gitaApplication)
                put("outcome", ex.outcome)
            })
        }
        put("realLifeExamples", examples)
    }

    private fun decodeShloka(json: JSONObject): ShlokaContent {
        val wordsArr = json.optJSONArray("wordMeanings") ?: JSONArray()
        val words = (0 until wordsArr.length()).map { i ->
            val obj = wordsArr.getJSONObject(i)
            WordMeaning(
                sanskritWord = obj.optString("sanskritWord", ""),
                marathiGloss = obj.optString("marathiGloss", "")
            )
        }

        val teachArr = json.optJSONArray("keyTeachings") ?: JSONArray()
        val teachings = (0 until teachArr.length()).map { teachArr.optString(it, "") }.filter { it.isNotBlank() }

        val storyObj = json.optJSONObject("seekhStory") ?: JSONObject()
        val story = SeekhStory(
            title = storyObj.optString("title", "बोधकथा"),
            setup = storyObj.optString("setup", ""),
            turningPoint = storyObj.optString("turningPoint", ""),
            moralLesson = storyObj.optString("moralLesson", "")
        )

        val exArr = json.optJSONArray("realLifeExamples") ?: JSONArray()
        val examples = (0 until exArr.length()).map { i ->
            val obj = exArr.getJSONObject(i)
            RealLifeExample(
                domainLabel = obj.optString("domainLabel", "दैनंदिन जीवन"),
                title = obj.optString("title", ""),
                situation = obj.optString("situation", ""),
                gitaApplication = obj.optString("gitaApplication", ""),
                outcome = obj.optString("outcome", "")
            )
        }

        val chapter = json.getInt("chapter")
        val verse = json.getInt("verse")
        return ShlokaContent(
            id = json.optString("id", "ch${chapter}_v${verse}"),
            chapter = chapter,
            verse = verse,
            chapterNameMarathi = json.optString("chapterNameMarathi", "अध्याय $chapter"),
            themeTagMarathi = json.optString("themeTagMarathi", ""),
            sanskritDevanagari = json.getString("sanskritDevanagari"),
            transliteration = json.optString("transliteration", ""),
            wordMeanings = words,
            marathiMeaning = json.getString("marathiMeaning"),
            keyTeachings = teachings,
            seekhStory = story,
            realLifeExamples = examples,
            generatedByAi = json.optBoolean("generatedByAi", true)
        )
    }
}
