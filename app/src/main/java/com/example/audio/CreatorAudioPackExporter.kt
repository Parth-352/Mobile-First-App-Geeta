package com.example.audio

import android.content.Context
import com.example.data.NarrationStage
import com.example.data.ShlokaContent
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class AudioPackZipResult(
    val clipCount: Int,
    val totalBytes: Long
)

data class SavedAudioLibrarySummary(
    val clipCount: Int,
    val totalBytes: Long
)

/**
 * Handles canonical file naming (`ch02/ch2_v47_sanskrit.mp3`), exporting the structured shloka
 * catalog JSON (ready for Google Cloud $300 Trial bulk MP3 generation via `tools/gita_bulk_audio_generator.py`),
 * and packaging locally saved shloka audio clips into a properly organized ZIP archive.
 */
object CreatorAudioPackExporter {

    private val shlokaClipRegex = Regex("^ch(\\d+)_v(\\d+)_(SANSKRIT|MARATHI_MEANING|SEEKH_AND_EXAMPLES)_(.+)\\.(wav|mp3)$")
    private val hostedClipRegex = Regex("^hosted_ch(\\d+)_v(\\d+)_(sanskrit|meaning|story)\\.(mp3|wav)$")

    fun stageSlug(stage: NarrationStage): String = when (stage) {
        NarrationStage.SANSKRIT -> "sanskrit"
        NarrationStage.MARATHI_MEANING -> "meaning"
        NarrationStage.SEEKH_AND_EXAMPLES -> "story"
        NarrationStage.IDLE -> "sanskrit"
    }

    fun canonicalRelativePath(
        chapter: Int,
        verse: Int,
        stage: NarrationStage,
        extension: String = "mp3"
    ): String {
        val chFolder = String.format(Locale.US, "ch%02d", chapter)
        val slug = stageSlug(stage)
        return "$chFolder/ch${chapter}_v${verse}_${slug}.$extension"
    }

    fun buildSpokenScript(shloka: ShlokaContent, stage: NarrationStage): String {
        return when (stage) {
            NarrationStage.SANSKRIT ->
                "अध्याय ${shloka.chapter}, श्लोक ${shloka.verse}. ${shloka.sanskritDevanagari}"

            NarrationStage.MARATHI_MEANING -> buildString {
                append("मराठी अर्थ. ")
                append(shloka.marathiMeaning)
                if (shloka.keyTeachings.isNotEmpty()) {
                    append(" मुख्य शिकवणी. ")
                    shloka.keyTeachings.forEach { append(it).append(" ") }
                }
            }.trim()

            NarrationStage.SEEKH_AND_EXAMPLES -> buildString {
                append("बोधकथा. ${shloka.seekhStory.title}. ")
                append("${shloka.seekhStory.setup} ${shloka.seekhStory.turningPoint} ")
                append("शिकवण. ${shloka.seekhStory.moralLesson} ")
                shloka.realLifeExamples.take(2).forEach { ex ->
                    append("${ex.domainLabel}. ${ex.title}. ${ex.gitaApplication} ${ex.outcome} ")
                }
            }.trim()

            NarrationStage.IDLE -> shloka.sanskritDevanagari
        }
    }

    /**
     * Builds the clean JSON catalog consumed directly by `tools/gita_bulk_audio_generator.py`
     * for Google Cloud Text-to-Speech bulk MP3 generation.
     */
    fun buildShlokaCatalogJson(shlokas: List<ShlokaContent>): String {
        val sorted = shlokas
            .distinctBy { it.id }
            .sortedWith(compareBy<ShlokaContent> { it.chapter }.thenBy { it.verse })

        val itemsArray = JSONArray()
        sorted.forEach { shloka ->
            val obj = JSONObject().apply {
                put("id", shloka.id)
                put("chapter", shloka.chapter)
                put("verse", shloka.verse)
                put("chapterNameMarathi", shloka.chapterNameMarathi)
                put("themeTagMarathi", shloka.themeTagMarathi)
                put("sanskritDevanagari", shloka.sanskritDevanagari)
                put("marathiMeaning", shloka.marathiMeaning)
                put("sanskritScript", buildSpokenScript(shloka, NarrationStage.SANSKRIT))
                put("meaningScript", buildSpokenScript(shloka, NarrationStage.MARATHI_MEANING))
                put("storyScript", buildSpokenScript(shloka, NarrationStage.SEEKH_AND_EXAMPLES))
                put(
                    "expectedFiles",
                    JSONObject().apply {
                        put("sanskrit", canonicalRelativePath(shloka.chapter, shloka.verse, NarrationStage.SANSKRIT, "mp3"))
                        put("meaning", canonicalRelativePath(shloka.chapter, shloka.verse, NarrationStage.MARATHI_MEANING, "mp3"))
                        put("story", canonicalRelativePath(shloka.chapter, shloka.verse, NarrationStage.SEEKH_AND_EXAMPLES, "mp3"))
                    }
                )
            }
            itemsArray.put(obj)
        }

        return JSONObject().apply {
            put("app", "Gita Bodh")
            put("schemaVersion", 1)
            put("exportedAtUtc", nowIsoUtc())
            put("shlokaCount", sorted.size)
            put("shlokas", itemsArray)
        }.toString(2)
    }

    fun getAudioCacheDir(context: Context): File =
        File(context.applicationContext.filesDir, "gita_voice_cache").apply { mkdirs() }

    /**
     * Counts all saved shloka audio files (excluding Ask Gita Q&A temporary clips).
     */
    fun getSavedLibrarySummary(context: Context): SavedAudioLibrarySummary {
        val clips = collectCanonicalAudioClips(context)
        val totalBytes = clips.sumOf { it.file.length() }
        return SavedAudioLibrarySummary(clipCount = clips.size, totalBytes = totalBytes)
    }

    private data class CanonicalClipEntry(
        val chapter: Int,
        val verse: Int,
        val slug: String,
        val extension: String,
        val canonicalPath: String,
        val file: File
    )

    private fun collectCanonicalAudioClips(context: Context): List<CanonicalClipEntry> {
        val dir = getAudioCacheDir(context)
        val files = dir.listFiles()?.filter { it.isFile && it.length() > 256L }.orEmpty()
        val deduped = linkedMapOf<String, CanonicalClipEntry>()

        for (file in files.sortedByDescending { it.lastModified() }) {
            val name = file.name
            val hostedMatch = hostedClipRegex.matchEntire(name)
            if (hostedMatch != null) {
                val ch = hostedMatch.groupValues[1].toIntOrNull() ?: continue
                val vs = hostedMatch.groupValues[2].toIntOrNull() ?: continue
                val slug = hostedMatch.groupValues[3]
                val ext = hostedMatch.groupValues[4]
                val key = "${ch}_${vs}_$slug"
                val rel = String.format(Locale.US, "ch%02d/ch%d_v%d_%s.%s", ch, ch, vs, slug, ext)
                deduped.putIfAbsent(key, CanonicalClipEntry(ch, vs, slug, ext, rel, file))
                continue
            }

            val stageMatch = shlokaClipRegex.matchEntire(name)
            if (stageMatch != null) {
                val ch = stageMatch.groupValues[1].toIntOrNull() ?: continue
                val vs = stageMatch.groupValues[2].toIntOrNull() ?: continue
                val rawStage = stageMatch.groupValues[3]
                val ext = stageMatch.groupValues[5]
                val slug = when (rawStage) {
                    NarrationStage.SANSKRIT.name -> "sanskrit"
                    NarrationStage.MARATHI_MEANING.name -> "meaning"
                    NarrationStage.SEEKH_AND_EXAMPLES.name -> "story"
                    else -> continue
                }
                val key = "${ch}_${vs}_$slug"
                val rel = String.format(Locale.US, "ch%02d/ch%d_v%d_%s.%s", ch, ch, vs, slug, ext)
                deduped.putIfAbsent(key, CanonicalClipEntry(ch, vs, slug, ext, rel, file))
            }
        }

        return deduped.values.sortedWith(
            compareBy<CanonicalClipEntry> { it.chapter }
                .thenBy { it.verse }
                .thenBy {
                    when (it.slug) {
                        "sanskrit" -> 0
                        "meaning" -> 1
                        else -> 2
                    }
                }
        )
    }

    /**
     * Writes all locally saved shloka audio clips into [outputStream] as a properly organized ZIP:
     * `ch01/ch1_v1_sanskrit.wav`, `ch02/ch2_v47_meaning.wav`, ..., plus `manifest.json`.
     */
    fun writeSavedAudioPackZip(
        context: Context,
        outputStream: OutputStream
    ): AudioPackZipResult {
        val clips = collectCanonicalAudioClips(context)
        val manifestClips = JSONArray()
        var totalBytes = 0L

        ZipOutputStream(outputStream).use { zos ->
            val buffer = ByteArray(16 * 1024)
            for (clip in clips) {
                val entry = ZipEntry(clip.canonicalPath)
                zos.putNextEntry(entry)
                BufferedInputStream(FileInputStream(clip.file)).use { bis ->
                    var read = bis.read(buffer)
                    while (read != -1) {
                        zos.write(buffer, 0, read)
                        read = bis.read(buffer)
                    }
                }
                zos.closeEntry()

                val size = clip.file.length()
                totalBytes += size
                manifestClips.put(
                    JSONObject().apply {
                        put("path", clip.canonicalPath)
                        put("chapter", clip.chapter)
                        put("verse", clip.verse)
                        put("stage", clip.slug)
                        put("bytes", size)
                    }
                )
            }

            val manifestJson = JSONObject().apply {
                put("app", "Gita Bodh")
                put("exportedAtUtc", nowIsoUtc())
                put("clipCount", clips.size)
                put("totalBytes", totalBytes)
                put("clips", manifestClips)
            }.toString(2).toByteArray(Charsets.UTF_8)

            zos.putNextEntry(ZipEntry("manifest.json"))
            zos.write(manifestJson)
            zos.closeEntry()
        }

        return AudioPackZipResult(clipCount = clips.size, totalBytes = totalBytes)
    }

    private fun nowIsoUtc(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date())
    }
}
