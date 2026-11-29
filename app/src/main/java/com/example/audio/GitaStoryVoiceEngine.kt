package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Log
import com.example.data.GitaVoicePersona
import com.example.data.NarrationStage
import com.example.data.ShlokaContent
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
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
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Free, gentle, expressive female storytelling voice engine powered by Firebase AI Logic
 * Gemini TTS (`gemini-3.1-flash-tts-preview`) with local WAV caching for instant replay.
 * Completely avoids robotic native Android TTS.
 */
class GitaStoryVoiceEngine(private val context: Context) {

    companion object {
        private const val TAG = "GitaStoryVoiceEngine"
        private const val TTS_MODEL = "gemini-3.1-flash-tts-preview"
        private const val DEFAULT_PCM_SAMPLE_RATE = 24000
    }

    private val cacheDir: File by lazy {
        File(context.cacheDir, "gita_voice_cache").apply { mkdirs() }
    }

    private var mediaPlayer: MediaPlayer? = null

    @OptIn(PublicPreviewAPI::class)
    private fun createTtsModel(voicePersona: GitaVoicePersona) =
        Firebase.ai.generativeModel(
            modelName = TTS_MODEL,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.AUDIO)
                speechConfig = SpeechConfig(
                    voice = Voice(voicePersona.apiVoiceName)
                )
            }
        )

    /**
     * Synthesizes (or retrieves from local cache) a gentle expressive female audio clip
     * for the requested narration stage of a Bhagavad Gita shloka.
     */
    suspend fun prepareStageAudio(
        shloka: ShlokaContent,
        stage: NarrationStage,
        persona: GitaVoicePersona
    ): Result<File> = withContext(Dispatchers.IO) {
        val cacheFile = File(cacheDir, "${shloka.id}_${stage.name}_${persona.apiVoiceName}.wav")
        if (cacheFile.exists() && cacheFile.length() > 128L) {
            return@withContext Result.success(cacheFile)
        }

        val prompt = buildStageDirectorPrompt(shloka, stage)
        synthesizeToCacheFile(prompt, persona, cacheFile)
    }

    /**
     * Synthesizes a gentle female narration clip for an Ask Gita Marathi answer.
     */
    suspend fun prepareCustomMarathiNarration(
        cacheKey: String,
        sanskritVerse: String,
        marathiText: String,
        persona: GitaVoicePersona
    ): Result<File> = withContext(Dispatchers.IO) {
        val safeKey = cacheKey.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val cacheFile = File(cacheDir, "qa_${safeKey}_${persona.apiVoiceName}.wav")
        if (cacheFile.exists() && cacheFile.length() > 128L) {
            return@withContext Result.success(cacheFile)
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
        synthesizeToCacheFile(prompt, persona, cacheFile)
    }

    private suspend fun synthesizeToCacheFile(
        prompt: String,
        persona: GitaVoicePersona,
        targetFile: File
    ): Result<File> {
        return try {
            val model = createTtsModel(persona)
            val response = withTimeout(60_000L) {
                model.generateContent(prompt)
            }

            val inlinePart = response.candidates
                .firstOrNull()
                ?.content
                ?.parts
                ?.filterIsInstance<InlineDataPart>()
                ?.firstOrNull()

            if (inlinePart == null || inlinePart.inlineData.isEmpty()) {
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

            targetFile.writeBytes(wavBytes)
            Result.success(targetFile)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini TTS timed out", e)
            Result.failure(Exception("आवाज तयार होण्यास जास्त वेळ लागला. कृपया पुन्हा प्रयत्न करा."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini TTS synthesis failed", e)
            Result.failure(
                Exception(e.localizedMessage ?: "मृदू आवाज तयार करताना त्रुटी आली.")
            )
        }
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
                appendLine("Speak strictly the Sanskrit text below in a very soft, gentle, serene, melodious female devotional voice.")
                appendLine("Chant slowly and clearly with graceful pauses at each danda (।) and double danda (॥). Do not add any extra words.")
                appendLine()
                appendLine("अध्याय ${shloka.chapter}, श्लोक ${shloka.verse}।")
                appendLine(shloka.sanskritDevanagari)
            }

            NarrationStage.MARATHI_MEANING -> buildString {
                appendLine("Speak the Marathi translation and teachings below in a very soft, gentle, warm, soothing female voice.")
                appendLine("Use natural, clear Marathi pronunciation with calm, comforting pacing and expressive warmth. Speak only the given Marathi content.")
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
                appendLine("Narrate this Marathi moral story (बोधकथा) and everyday real-life examples in a very soft, gentle, expressive female storytelling voice.")
                appendLine("Bring warmth, delicate pauses, and heartfelt emotion to the story so it feels soothing and deeply inspiring. Speak only the given Marathi text.")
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
