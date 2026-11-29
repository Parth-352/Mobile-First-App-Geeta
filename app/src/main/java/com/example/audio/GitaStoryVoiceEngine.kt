package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Log
import com.example.data.GitaVoicePersona
import com.example.data.NarrationStage
import com.example.data.ShlokaContent
import com.example.data.local.GitaCacheRepository
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.HarmBlockThreshold
import com.google.firebase.ai.type.HarmCategory
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.ResponseStoppedException
import com.google.firebase.ai.type.SafetySetting
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Gentle, expressive female storytelling voice engine powered by Firebase AI Logic TTS
 * (`gemini-3.1-flash-tts-preview`) backed by Room audio metadata caching and persistent
 * local WAV storage for instant offline/slow-network playback.
 */
class GitaStoryVoiceEngine(
    private val context: Context,
    private val cacheRepository: GitaCacheRepository
) {

    companion object {
        private const val TAG = "GitaStoryVoiceEngine"
        private const val TTS_MODEL = "gemini-3.1-flash-tts-preview"
        private const val DEFAULT_PCM_SAMPLE_RATE = 24000
    }

    private data class WavHeaderInfo(
        val sampleRateHz: Int,
        val durationMs: Int
    )

    // Persistent directory inside filesDir prevents OS cache eviction of downloaded shloka audio
    private val persistentAudioDir: File by lazy {
        File(context.filesDir, "gita_voice_cache").apply { mkdirs() }
    }

    // Legacy directory checked for seamless backwards compatibility with previously cached clips
    private val legacyAudioDir: File by lazy {
        File(context.cacheDir, "gita_voice_cache")
    }

    private var mediaPlayer: MediaPlayer? = null

    private fun stageCacheKey(shlokaId: String, stage: NarrationStage, persona: GitaVoicePersona): String =
        "${shlokaId}_${stage.name}_${persona.apiVoiceName}"

    private fun qaCacheKey(rawKey: String, persona: GitaVoicePersona): String {
        val safeKey = rawKey.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return "qa_${safeKey}_${persona.apiVoiceName}"
    }

    private val scriptureSafetySettings = listOf(
        SafetySetting(HarmCategory.HARASSMENT, HarmBlockThreshold.ONLY_HIGH),
        SafetySetting(HarmCategory.HATE_SPEECH, HarmBlockThreshold.ONLY_HIGH),
        SafetySetting(HarmCategory.SEXUALLY_EXPLICIT, HarmBlockThreshold.ONLY_HIGH),
        SafetySetting(HarmCategory.DANGEROUS_CONTENT, HarmBlockThreshold.ONLY_HIGH)
    )

    @OptIn(PublicPreviewAPI::class)
    private fun createTtsModel(voicePersona: GitaVoicePersona) =
        Firebase.ai.generativeModel(
            modelName = TTS_MODEL,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.AUDIO)
                speechConfig = SpeechConfig(
                    voice = Voice(voicePersona.apiVoiceName)
                )
            },
            safetySettings = scriptureSafetySettings
        )

    /**
     * Returns the cached audio duration in milliseconds from Room metadata if available locally.
     */
    suspend fun getCachedStageDurationMs(
        shlokaId: String,
        stage: NarrationStage,
        persona: GitaVoicePersona
    ): Int? {
        val key = stageCacheKey(shlokaId, stage, persona)
        return cacheRepository.getValidAudioMetadata(key)?.durationMs?.takeIf { it > 0 }
    }

    /**
     * Retrieves a cached audio clip instantaneously via Room metadata lookup, or synthesizes
     * and persists it atomically along with exact WAV metadata into Room.
     */
    suspend fun prepareStageAudio(
        shloka: ShlokaContent,
        stage: NarrationStage,
        persona: GitaVoicePersona
    ): Result<File> = withContext(Dispatchers.IO) {
        val key = stageCacheKey(shloka.id, stage, persona)

        // Fast path 1: Room metadata hit with validated backing WAV file
        cacheRepository.getValidAudioMetadata(key)?.let { metadata ->
            return@withContext Result.success(File(metadata.filePath))
        }

        // Fast path 2: Existing WAV file on disk (persistent or legacy cacheDir) -> index into Room
        val targetFile = File(persistentAudioDir, "$key.wav")
        val existingOnDisk = when {
            targetFile.exists() && targetFile.length() > 128L -> targetFile
            else -> {
                val legacyFile = File(legacyAudioDir, "$key.wav")
                if (legacyFile.exists() && legacyFile.length() > 128L) {
                    runCatching {
                        legacyFile.copyTo(targetFile, overwrite = true)
                        legacyFile.delete()
                        targetFile
                    }.getOrElse { legacyFile }
                } else {
                    null
                }
            }
        }
        if (existingOnDisk != null) {
            val info = readWavHeaderInfo(existingOnDisk)
            cacheRepository.recordCachedAudio(
                cacheKey = key,
                shlokaId = shloka.id,
                chapter = shloka.chapter,
                verse = shloka.verse,
                stage = stage,
                persona = persona,
                file = existingOnDisk,
                durationMs = info.durationMs,
                sampleRateHz = info.sampleRateHz
            )
            return@withContext Result.success(existingOnDisk)
        }

        // Slow path: Synthesize via TTS, write atomically, and record metadata in Room
        val prompt = buildStageDirectorPrompt(shloka, stage)
        val fallbackPrompt = buildNeutralStageFallbackPrompt(shloka, stage)
        synthesizeAndIndexAudio(
            prompt = prompt,
            fallbackPrompt = fallbackPrompt,
            cacheKey = key,
            shlokaId = shloka.id,
            chapter = shloka.chapter,
            verse = shloka.verse,
            stage = stage,
            persona = persona,
            targetFile = targetFile
        )
    }

    /**
     * Synthesizes (or retrieves via Room cache) a gentle female narration clip for an Ask Gita answer.
     */
    suspend fun prepareCustomMarathiNarration(
        cacheKey: String,
        sanskritVerse: String,
        marathiText: String,
        persona: GitaVoicePersona
    ): Result<File> = withContext(Dispatchers.IO) {
        val fullKey = qaCacheKey(cacheKey, persona)

        // Fast path 1: Room metadata cache hit
        cacheRepository.getValidAudioMetadata(fullKey)?.let { metadata ->
            return@withContext Result.success(File(metadata.filePath))
        }

        // Fast path 2: Disk hit -> index into Room
        val targetFile = File(persistentAudioDir, "$fullKey.wav")
        val existingOnDisk = when {
            targetFile.exists() && targetFile.length() > 128L -> targetFile
            else -> {
                val legacyFile = File(legacyAudioDir, "$fullKey.wav")
                if (legacyFile.exists() && legacyFile.length() > 128L) legacyFile else null
            }
        }
        if (existingOnDisk != null) {
            val info = readWavHeaderInfo(existingOnDisk)
            cacheRepository.recordCachedAudio(
                cacheKey = fullKey,
                shlokaId = fullKey,
                chapter = 0,
                verse = 0,
                stage = NarrationStage.MARATHI_MEANING,
                persona = persona,
                file = existingOnDisk,
                durationMs = info.durationMs,
                sampleRateHz = info.sampleRateHz
            )
            return@withContext Result.success(existingOnDisk)
        }

        val prompt = buildString {
            appendLine("Read the following aloud in a very soft, gentle, soothing, expressive female storytelling voice.")
            appendLine("First recite the Sanskrit shloka slowly and serenely with devotional grace, pause softly, then speak the Marathi guidance warmly like a compassionate storyteller.")
            appendLine("Do not add extra commentary outside the given text.")
            appendLine()
            appendLine(sanskritVerse)
            appendLine()
            appendLine(marathiText)
        }
        val fallbackPrompt = buildString {
            appendLine("Read this peaceful spiritual passage from Shrimad Bhagavad Gita aloud calmly:")
            appendLine()
            appendLine(sanskritVerse.take(260))
            appendLine()
            appendLine(marathiText.take(700))
        }
        synthesizeAndIndexAudio(
            prompt = prompt,
            fallbackPrompt = fallbackPrompt,
            cacheKey = fullKey,
            shlokaId = fullKey,
            chapter = 0,
            verse = 0,
            stage = NarrationStage.MARATHI_MEANING,
            persona = persona,
            targetFile = targetFile
        )
    }

    private suspend fun synthesizeAndIndexAudio(
        prompt: String,
        fallbackPrompt: String? = null,
        cacheKey: String,
        shlokaId: String,
        chapter: Int,
        verse: Int,
        stage: NarrationStage,
        persona: GitaVoicePersona,
        targetFile: File
    ): Result<File> {
        val promptsToTry = buildList {
            add(prompt)
            if (!fallbackPrompt.isNullOrBlank() && fallbackPrompt != prompt) {
                add(fallbackPrompt)
            }
        }
        val model = createTtsModel(persona)
        var lastStoppedException: ResponseStoppedException? = null

        for ((attemptIndex, currentPrompt) in promptsToTry.withIndex()) {
            try {
                val response = withTimeout(60_000L) {
                    model.generateContent(currentPrompt)
                }

                val inlinePart = response.candidates
                    .firstOrNull()
                    ?.content
                    ?.parts
                    ?.filterIsInstance<InlineDataPart>()
                    ?.firstOrNull()

                if (inlinePart == null || inlinePart.inlineData.isEmpty()) {
                    if (attemptIndex < promptsToTry.lastIndex) {
                        Log.w(TAG, "TTS attempt ${attemptIndex + 1} returned empty audio, retrying with neutral prompt.")
                        continue
                    }
                    return Result.failure(
                        IllegalStateException("आवाज तयार होऊ शकला नाही. कृपया पुन्हा प्रयत्न करा.")
                    )
                }

                val rawBytes = inlinePart.inlineData
                val mimeType = inlinePart.mimeType.lowercase()
                val wavBytes = if (mimeType.contains("wav") && hasWavHeader(rawBytes)) {
                    rawBytes
                } else {
                    val sampleRate = extractSampleRateFromMime(mimeType) ?: DEFAULT_PCM_SAMPLE_RATE
                    wrapPcm16MonoAsWav(rawBytes, sampleRate)
                }

                // Atomic write avoids partial/corrupt audio files on slow or interrupted sessions
                val tempFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
                tempFile.writeBytes(wavBytes)
                if (targetFile.exists()) targetFile.delete()
                if (!tempFile.renameTo(targetFile)) {
                    targetFile.writeBytes(wavBytes)
                    tempFile.delete()
                }

                val info = readWavHeaderInfo(targetFile)
                cacheRepository.recordCachedAudio(
                    cacheKey = cacheKey,
                    shlokaId = shlokaId,
                    chapter = chapter,
                    verse = verse,
                    stage = stage,
                    persona = persona,
                    file = targetFile,
                    durationMs = info.durationMs,
                    sampleRateHz = info.sampleRateHz
                )
                return Result.success(targetFile)
            } catch (e: ResponseStoppedException) {
                lastStoppedException = e
                Log.w(TAG, "TTS attempt ${attemptIndex + 1} stopped by filter (${e.message}); retrying if fallback exists.")
                if (attemptIndex < promptsToTry.lastIndex) continue
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "TTS synthesis timed out", e)
                return Result.failure(Exception("आवाज तयार होण्यास जास्त वेळ लागला. कृपया पुन्हा प्रयत्न करा."))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "TTS synthesis failed", e)
                return Result.failure(
                    Exception(e.localizedMessage ?: "मृदू आवाज तयार करताना त्रुटी आली.")
                )
            }
        }

        Log.e(TAG, "TTS synthesis stopped after fallback attempt", lastStoppedException)
        return Result.failure(
            Exception("या भागाचा आवाज तयार करताना अडचण आली. कृपया पुन्हा प्रयत्न करा किंवा पुढील टप्पा ऐका.")
        )
    }

    fun playAudioFile(
        file: File,
        startPositionMs: Int = 0,
        onStarted: () -> Unit,
        onCompleted: () -> Unit,
        onError: (String) -> Unit
    ) {
        stopPlayback()
        try {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(file.absolutePath)
                setOnPreparedListener { mp ->
                    val maxSeek = (mp.duration - 600).coerceAtLeast(0)
                    val safeSeek = startPositionMs.coerceIn(0, maxSeek)
                    if (safeSeek > 300) {
                        mp.seekTo(safeSeek)
                    }
                    mp.start()
                    onStarted()
                }
                setOnCompletionListener {
                    onCompleted()
                }
                setOnErrorListener { _, what, extra ->
                    Log.e(TAG, "MediaPlayer error what=$what extra=$extra")
                    onError("ऑडिओ प्ले करताना त्रुटी आली.")
                    true
                }
                prepareAsync()
            }
            mediaPlayer = player
        } catch (e: Exception) {
            Log.e(TAG, "Failed to play cached audio file", e)
            onError(e.localizedMessage ?: "ऑडिओ प्ले करता आला नाही.")
        }
    }

    fun pausePlayback(): Boolean {
        val player = mediaPlayer ?: return false
        return try {
            if (player.isPlaying) {
                player.pause()
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    fun resumePlayback(): Boolean {
        val player = mediaPlayer ?: return false
        return try {
            if (!player.isPlaying) {
                player.start()
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    fun stopPlayback() {
        try {
            mediaPlayer?.let { mp ->
                if (mp.isPlaying) {
                    mp.stop()
                }
                mp.reset()
                mp.release()
            }
        } catch (_: Exception) {
        } finally {
            mediaPlayer = null
        }
    }

    fun getPlaybackProgress(): Float {
        val player = mediaPlayer ?: return 0f
        return try {
            val duration = player.duration
            if (duration > 0) {
                (player.currentPosition.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
        } catch (_: Exception) {
            0f
        }
    }

    fun getPositionAndDurationMs(): Pair<Int, Int> {
        val player = mediaPlayer ?: return 0 to 0
        return try {
            val duration = player.duration.coerceAtLeast(0)
            val position = player.currentPosition.coerceIn(0, duration)
            position to duration
        } catch (_: Exception) {
            0 to 0
        }
    }

    fun seekToFraction(fraction: Float): Boolean {
        val player = mediaPlayer ?: return false
        return try {
            val duration = player.duration
            if (duration > 0) {
                val targetMs = (fraction.coerceIn(0f, 1f) * duration).toInt()
                player.seekTo(targetMs)
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    fun release() {
        stopPlayback()
    }

    private fun buildStageDirectorPrompt(shloka: ShlokaContent, stage: NarrationStage): String {
        return when (stage) {
            NarrationStage.SANSKRIT -> buildString {
                appendLine("Read aloud this classical Shrimad Bhagavad Gita Sanskrit verse in a soft, serene, devotional voice.")
                appendLine("Chant slowly and clearly with gentle pauses at each danda (।) and double danda (॥). Read only the verse text below:")
                appendLine()
                appendLine("अध्याय ${shloka.chapter}, श्लोक ${shloka.verse}।")
                appendLine(shloka.sanskritDevanagari)
            }

            NarrationStage.MARATHI_MEANING -> buildString {
                appendLine("Read aloud this calm Marathi explanation of a classical Shrimad Bhagavad Gita verse in a warm, gentle, soothing voice.")
                appendLine("Use clear natural Marathi pronunciation and peaceful pacing. Read only the Marathi text below:")
                appendLine()
                appendLine("मराठी अर्थ:")
                appendLine(shloka.marathiMeaning)
                appendLine()
                appendLine("या श्लोकातील मुख्य शिकवणी:")
                shloka.keyTeachings.forEachIndexed { idx, teaching ->
                    appendLine("${idx + 1}. $teaching")
                }
            }

            NarrationStage.SEEKH_AND_EXAMPLES -> buildString {
                appendLine("Read aloud this peaceful Marathi moral story (बोधकथा) and everyday life reflections inspired by the Shrimad Bhagavad Gita in a warm, gentle storytelling voice.")
                appendLine("Read only the Marathi text below:")
                appendLine()
                appendLine("बोधकथा: ${shloka.seekhStory.title}।")
                appendLine(shloka.seekhStory.setup)
                appendLine(shloka.seekhStory.turningPoint)
                appendLine("शिकवण: ${shloka.seekhStory.moralLesson}")
                appendLine()
                appendLine("दैनंदिन जीवनातील उदाहरणे:")
                shloka.realLifeExamples.forEach { ex ->
                    appendLine("${ex.domainLabel} — ${ex.title}: ${ex.situation} ${ex.gitaApplication} ${ex.outcome}")
                }
            }

            NarrationStage.IDLE -> shloka.sanskritDevanagari
        }
    }

    private fun buildNeutralStageFallbackPrompt(shloka: ShlokaContent, stage: NarrationStage): String {
        return when (stage) {
            NarrationStage.SANSKRIT -> buildString {
                appendLine("Read aloud in a calm devotional voice:")
                appendLine(shloka.sanskritDevanagari)
            }

            NarrationStage.MARATHI_MEANING -> buildString {
                appendLine("Read aloud calmly in Marathi:")
                appendLine(shloka.marathiMeaning)
            }

            NarrationStage.SEEKH_AND_EXAMPLES -> buildString {
                appendLine("Read aloud this short Marathi moral reflection calmly:")
                appendLine(shloka.seekhStory.title)
                appendLine(shloka.seekhStory.moralLesson)
                shloka.keyTeachings.firstOrNull()?.let { appendLine(it) }
            }

            NarrationStage.IDLE -> shloka.sanskritDevanagari
        }
    }

    private fun readWavHeaderInfo(file: File): WavHeaderInfo {
        return try {
            val fileLength = file.length()
            if (fileLength <= 44L) return WavHeaderInfo(DEFAULT_PCM_SAMPLE_RATE, 0)
            val header = ByteArray(44)
            RandomAccessFile(file, "r").use { raf ->
                raf.readFully(header)
            }
            if (!hasWavHeader(header)) {
                return WavHeaderInfo(DEFAULT_PCM_SAMPLE_RATE, 0)
            }
            val buf = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
            val sampleRate = buf.getInt(24).takeIf { it > 0 } ?: DEFAULT_PCM_SAMPLE_RATE
            val byteRate = buf.getInt(28).takeIf { it > 0 } ?: (sampleRate * 2)
            val dataBytes = (fileLength - 44L).coerceAtLeast(0L)
            val durationMs = ((dataBytes * 1000L) / byteRate).toInt().coerceAtLeast(0)
            WavHeaderInfo(sampleRateHz = sampleRate, durationMs = durationMs)
        } catch (_: Exception) {
            WavHeaderInfo(DEFAULT_PCM_SAMPLE_RATE, 0)
        }
    }

    private fun hasWavHeader(bytes: ByteArray): Boolean {
        return bytes.size > 12 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte()
    }

    private fun extractSampleRateFromMime(mime: String): Int? {
        val match = Regex("rate=(\\d+)").find(mime) ?: return null
        return match.groupValues[1].toIntOrNull()
    }

    private fun wrapPcm16MonoAsWav(pcmData: ByteArray, sampleRate: Int): ByteArray {
        val channels = 1
        val bitsPerSample = 16
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val dataSize = pcmData.size
        val chunkSize = 36 + dataSize

        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(chunkSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM subchunk size
            putShort(1) // AudioFormat = PCM
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign.toShort())
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSize)
        }.array()

        return ByteArrayOutputStream(44 + dataSize).apply {
            write(header)
            write(pcmData)
        }.toByteArray()
    }
}
