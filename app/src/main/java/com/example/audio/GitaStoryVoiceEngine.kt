package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.data.GitaVoicePersona
import com.example.data.NarrationStage
import com.example.data.NetworkMonitor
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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Marker exception indicating that cloud voice synthesis was bypassed because the device is
 * currently offline (allowing instant 0ms fallback to on-device Android TextToSpeech).
 */
class OfflineVoiceFallbackException(
    message: String = "ऑफलाइन मोड — डिव्हाइस आवाज वापरला जात आहे."
) : Exception(message)

/**
 * Gentle, expressive female storytelling voice engine powered by Firebase AI Logic TTS
 * (`gemini-3.1-flash-tts-preview`) backed by:
 * 1. Room audio metadata cache + persistent local WAV storage (0ms instant playback offline/online)
 * 2. In-flight request deduplication (prevents duplicate TTS requests during pre-warming + play)
 * 3. Built-in on-device Android [TextToSpeech] fallback so every bundled/cached shloka plays
 *    smoothly even when network is disabled!
 */
class GitaStoryVoiceEngine(
    private val context: Context,
    private val cacheRepository: GitaCacheRepository
) {

    companion object {
        private const val TAG = "GitaStoryVoiceEngine"
        private const val TTS_MODEL = "gemini-3.1-flash-tts-preview"
        private const val DEFAULT_PCM_SAMPLE_RATE = 24000
        private const val CLOUD_TTS_TIMEOUT_MS = 28_000L
    }

    private data class WavHeaderInfo(
        val sampleRateHz: Int,
        val durationMs: Int
    )

    private val appContext = context.applicationContext
    private val networkMonitor = NetworkMonitor.getInstance(appContext)
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())

    // Deduplicates concurrent synthesis requests for the same (shloka, stage, persona) key
    private val inFlightAudioJobs = ConcurrentHashMap<String, Deferred<Result<File>>>()

    // Persistent directory inside filesDir prevents OS cache eviction of downloaded shloka audio
    private val persistentAudioDir: File by lazy {
        File(appContext.filesDir, "gita_voice_cache").apply { mkdirs() }
    }

    // Legacy directory checked for seamless backwards compatibility with previously cached clips
    private val legacyAudioDir: File by lazy {
        File(appContext.cacheDir, "gita_voice_cache")
    }

    private var mediaPlayer: MediaPlayer? = null

    // Lazy on-device Android TextToSpeech fallback for instant offline narration
    @Volatile
    private var deviceTts: TextToSpeech? = null
    @Volatile
    private var deviceTtsReady: CompletableDeferred<Boolean>? = null
    @Volatile
    private var isDeviceTtsSpeaking: Boolean = false
    @Volatile
    private var deviceTtsStartElapsedMs: Long = 0L
    @Volatile
    private var deviceTtsEstimatedDurationMs: Int = 0
    @Volatile
    private var activeOfflineUtteranceId: String? = null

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
     * Quick non-network check used by Creator Bulk Studio to skip already-saved audio clips.
     */
    fun hasStageAudioCachedLocally(
        shlokaId: String,
        chapter: Int,
        verse: Int,
        stage: NarrationStage,
        persona: GitaVoicePersona
    ): Boolean {
        val slug = CreatorAudioPackExporter.stageSlug(stage)
        val hostedMp3 = File(persistentAudioDir, "hosted_ch${chapter}_v${verse}_${slug}.mp3")
        val hostedWav = File(persistentAudioDir, "hosted_ch${chapter}_v${verse}_${slug}.wav")
        if ((hostedMp3.exists() && hostedMp3.length() > 256L) ||
            (hostedWav.exists() && hostedWav.length() > 256L)
        ) {
            return true
        }
        val key = stageCacheKey(shlokaId, stage, persona)
        val aiWav = File(persistentAudioDir, "$key.wav")
        return aiWav.exists() && aiWav.length() > 256L
    }

    /**
     * Retrieves a cached audio clip instantaneously via local disk / Room lookup, fetches from
     * the creator's hosted MP3/WAV Audio Library URL if configured (zero AI cost, music-style
     * playback), honors [freeVoiceOnlyMode] (falling back to 100% free Android on-device TTS),
     * or synthesizes via Firebase AI Logic TTS and caches it atomically.
     */
    suspend fun prepareStageAudio(
        shloka: ShlokaContent,
        stage: NarrationStage,
        persona: GitaVoicePersona,
        hostedAudioBaseUrl: String = "",
        freeVoiceOnlyMode: Boolean = false
    ): Result<File> {
        val key = stageCacheKey(shloka.id, stage, persona)
        val slug = CreatorAudioPackExporter.stageSlug(stage)

        // Fast path 0: Locally cached pre-hosted MP3/WAV from creator's audio library
        lookupHostedLocalFile(shloka.chapter, shloka.verse, slug)?.let { return Result.success(it) }

        // Fast path 1 & 2: Room or disk hit for AI-generated WAV (instant 0ms)
        lookupCachedAudioFile(
            cacheKey = key,
            shlokaId = shloka.id,
            chapter = shloka.chapter,
            verse = shloka.verse,
            stage = stage,
            persona = persona
        )?.let { return Result.success(it) }

        // Fail fast in 0ms when offline so UI can immediately use on-device Android TextToSpeech
        if (!networkMonitor.isCurrentlyOnline()) {
            return Result.failure(OfflineVoiceFallbackException())
        }

        // Fast path 3: Stream/download ready-made MP3/WAV from configured public CDN (Cloudflare R2 / CDN)
        val cleanBaseUrl = hostedAudioBaseUrl.trim().trimEnd('/')
        if (cleanBaseUrl.startsWith("https://", ignoreCase = true)) {
            val hostedFile = downloadFromHostedLibrary(
                baseUrl = cleanBaseUrl,
                shloka = shloka,
                stage = stage,
                slug = slug,
                persona = persona
            )
            if (hostedFile != null) {
                return Result.success(hostedFile)
            }
        }

        // Fast path 4: Zero-Cost Voice Mode skips cloud AI TTS and uses 100% free Android on-device TTS
        if (freeVoiceOnlyMode) {
            return Result.failure(
                OfflineVoiceFallbackException("मोफत डिव्हाइस आवाज वापरला जात आहे (Zero Cloud AI Cost).")
            )
        }

        // Deduplicate concurrent pre-warm + foreground play calls for the exact same audio clip
        inFlightAudioJobs[key]?.let { existing ->
            if (existing.isActive) {
                return existing.await()
            }
        }

        val targetFile = File(persistentAudioDir, "$key.wav")
        val prompt = buildStageDirectorPrompt(shloka, stage)
        val fallbackPrompt = buildNeutralStageFallbackPrompt(shloka, stage)

        val deferred = engineScope.async {
            try {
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
            } finally {
                inFlightAudioJobs.remove(key)
            }
        }
        val raced = inFlightAudioJobs.putIfAbsent(key, deferred)
        if (raced != null && raced.isActive) {
            deferred.cancel()
            return raced.await()
        }
        return deferred.await()
    }

    private fun lookupHostedLocalFile(chapter: Int, verse: Int, slug: String): File? {
        val mp3 = File(persistentAudioDir, "hosted_ch${chapter}_v${verse}_${slug}.mp3")
        if (mp3.exists() && mp3.length() > 256L) return mp3
        val wav = File(persistentAudioDir, "hosted_ch${chapter}_v${verse}_${slug}.wav")
        if (wav.exists() && wav.length() > 256L) return wav
        return null
    }

    private suspend fun downloadFromHostedLibrary(
        baseUrl: String,
        shloka: ShlokaContent,
        stage: NarrationStage,
        slug: String,
        persona: GitaVoicePersona
    ): File? = withContext(Dispatchers.IO) {
        val extensions = listOf("mp3", "wav")
        for (ext in extensions) {
            val relPath = CreatorAudioPackExporter.canonicalRelativePath(
                chapter = shloka.chapter,
                verse = shloka.verse,
                stage = stage,
                extension = ext
            )
            val fullUrl = "$baseUrl/$relPath"
            val targetFile = File(persistentAudioDir, "hosted_ch${shloka.chapter}_v${shloka.verse}_${slug}.$ext")
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(fullUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8_000
                    readTimeout = 15_000
                    instanceFollowRedirects = true
                }
                if (conn.responseCode == HttpURLConnection.HTTP_OK) {
                    val bytes = conn.inputStream.use { it.readBytes() }
                    if (bytes.size > 512) {
                        val tmp = File(persistentAudioDir, "${targetFile.name}.${System.nanoTime()}.tmp")
                        tmp.writeBytes(bytes)
                        if (targetFile.exists()) targetFile.delete()
                        if (!tmp.renameTo(targetFile)) {
                            targetFile.writeBytes(bytes)
                            tmp.delete()
                        }
                        val durationMs = extractMediaDurationMs(targetFile)
                        cacheRepository.recordCachedAudio(
                            cacheKey = stageCacheKey(shloka.id, stage, persona),
                            shlokaId = shloka.id,
                            chapter = shloka.chapter,
                            verse = shloka.verse,
                            stage = stage,
                            persona = persona,
                            file = targetFile,
                            durationMs = durationMs,
                            sampleRateHz = DEFAULT_PCM_SAMPLE_RATE
                        )
                        return@withContext targetFile
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "Hosted audio fetch skipped for $fullUrl: ${e.message}")
            } finally {
                conn?.disconnect()
            }
        }
        null
    }

    private fun extractMediaDurationMs(file: File): Int {
        if (file.extension.equals("wav", ignoreCase = true)) {
            val wavMs = readWavHeaderInfo(file).durationMs
            if (wavMs > 0) return wavMs
        }
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toIntOrNull() ?: 0
        } catch (_: Exception) {
            0
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * Synthesizes (or retrieves via Room cache) a gentle female narration clip for an Ask Gita answer.
     */
    suspend fun prepareCustomMarathiNarration(
        cacheKey: String,
        sanskritVerse: String,
        marathiText: String,
        persona: GitaVoicePersona
    ): Result<File> {
        val fullKey = qaCacheKey(cacheKey, persona)

        lookupCachedAudioFile(
            cacheKey = fullKey,
            shlokaId = fullKey,
            chapter = 0,
            verse = 0,
            stage = NarrationStage.MARATHI_MEANING,
            persona = persona
        )?.let { return Result.success(it) }

        if (!networkMonitor.isCurrentlyOnline()) {
            return Result.failure(OfflineVoiceFallbackException())
        }

        inFlightAudioJobs[fullKey]?.let { existing ->
            if (existing.isActive) return existing.await()
        }

        val targetFile = File(persistentAudioDir, "$fullKey.wav")
        val prompt = buildString {
            appendLine("Read aloud in a soft, gentle, soothing female voice. First recite the Sanskrit verse calmly, then speak the Marathi guidance warmly:")
            appendLine(sanskritVerse)
            appendLine()
            appendLine(marathiText)
        }
        val fallbackPrompt = buildString {
            appendLine("Read this peaceful Bhagavad Gita guidance calmly in Marathi:")
            appendLine(sanskritVerse.take(260))
            appendLine(marathiText.take(700))
        }

        val deferred = engineScope.async {
            try {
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
            } finally {
                inFlightAudioJobs.remove(fullKey)
            }
        }
        val raced = inFlightAudioJobs.putIfAbsent(fullKey, deferred)
        if (raced != null && raced.isActive) {
            deferred.cancel()
            return raced.await()
        }
        return deferred.await()
    }

    private suspend fun lookupCachedAudioFile(
        cacheKey: String,
        shlokaId: String,
        chapter: Int,
        verse: Int,
        stage: NarrationStage,
        persona: GitaVoicePersona
    ): File? = withContext(Dispatchers.IO) {
        // Fast path 1: Room metadata hit with validated backing WAV file
        cacheRepository.getValidAudioMetadata(cacheKey)?.let { metadata ->
            return@withContext File(metadata.filePath)
        }

        // Fast path 2: Existing WAV file on disk (persistent or legacy cacheDir) -> index into Room
        val targetFile = File(persistentAudioDir, "$cacheKey.wav")
        val existingOnDisk = when {
            targetFile.exists() && targetFile.length() > 128L -> targetFile
            else -> {
                val legacyFile = File(legacyAudioDir, "$cacheKey.wav")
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
                cacheKey = cacheKey,
                shlokaId = shlokaId,
                chapter = chapter,
                verse = verse,
                stage = stage,
                persona = persona,
                file = existingOnDisk,
                durationMs = info.durationMs,
                sampleRateHz = info.sampleRateHz
            )
            return@withContext existingOnDisk
        }
        null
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
    ): Result<File> = withContext(Dispatchers.IO) {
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
                val response = withTimeout(CLOUD_TTS_TIMEOUT_MS) {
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
                    return@withContext Result.failure(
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
                val tempFile = File(targetFile.parentFile, "${targetFile.name}.${System.nanoTime()}.tmp")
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
                return@withContext Result.success(targetFile)
            } catch (e: ResponseStoppedException) {
                lastStoppedException = e
                Log.w(TAG, "TTS attempt ${attemptIndex + 1} stopped by filter (${e.message}); retrying if fallback exists.")
                if (attemptIndex < promptsToTry.lastIndex) continue
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "TTS synthesis timed out", e)
                return@withContext Result.failure(OfflineVoiceFallbackException("नेटवर्क संथ आहे — डिव्हाइस आवाज सुरू करत आहे."))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "TTS synthesis failed", e)
                val msg = e.localizedMessage.orEmpty()
                val isNetworkFailure = msg.contains("network", ignoreCase = true) ||
                    msg.contains("Unable to resolve host", ignoreCase = true) ||
                    msg.contains("Failed to connect", ignoreCase = true) ||
                    msg.contains("timeout", ignoreCase = true)
                if (isNetworkFailure) {
                    return@withContext Result.failure(OfflineVoiceFallbackException())
                }
                return@withContext Result.failure(
                    Exception(msg.ifBlank { "मृदू आवाज तयार करताना त्रुटी आली." })
                )
            }
        }

        Log.e(TAG, "TTS synthesis stopped after fallback attempt", lastStoppedException)
        Result.failure(
            Exception("या भागाचा आवाज तयार करताना अडचण आली. कृपया पुन्हा प्रयत्न करा किंवा पुढील टप्पा ऐका.")
        )
    }

    // --- ON-DEVICE OFFLINE ANDROID TEXT-TO-SPEECH FALLBACK ---

    private suspend fun ensureDeviceTtsReady(): Boolean {
        val existing = deviceTtsReady
        if (existing != null) {
            return runCatching { withTimeout(4_000L) { existing.await() } }.getOrDefault(false)
        }
        val deferred = CompletableDeferred<Boolean>()
        deviceTtsReady = deferred
        mainHandler.post {
            try {
                deviceTts = TextToSpeech(appContext) { status ->
                    if (status == TextToSpeech.SUCCESS) {
                        val tts = deviceTts
                        if (tts != null) {
                            val marathi = Locale.Builder().setLanguage("mr").setRegion("IN").build()
                            val hindi = Locale.Builder().setLanguage("hi").setRegion("IN").build()
                            val mrRes = tts.setLanguage(marathi)
                            if (mrRes == TextToSpeech.LANG_MISSING_DATA || mrRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                                tts.setLanguage(hindi)
                            }
                            tts.setSpeechRate(0.88f)
                            tts.setPitch(1.04f)
                        }
                        deferred.complete(true)
                    } else {
                        deferred.complete(false)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Device TextToSpeech initialization unavailable: ${e.message}")
                deferred.complete(false)
            }
        }
        return runCatching { withTimeout(4_000L) { deferred.await() } }.getOrDefault(false)
    }

    /**
     * Speaks a shloka stage directly on-device using Android [TextToSpeech] when offline or
     * when cloud audio isn't cached yet — guarantees 100% offline audio playback!
     */
    suspend fun playStageOfflineTts(
        shloka: ShlokaContent,
        stage: NarrationStage,
        onStarted: () -> Unit,
        onCompleted: () -> Unit,
        onError: (String) -> Unit
    ) {
        val spokenText = buildOfflineSpokenText(shloka, stage)
        playRawTextOfflineTts(spokenText, onStarted, onCompleted, onError)
    }

    suspend fun playRawTextOfflineTts(
        spokenText: String,
        onStarted: () -> Unit,
        onCompleted: () -> Unit,
        onError: (String) -> Unit
    ) {
        stopPlayback()
        val ready = ensureDeviceTtsReady()
        val tts = deviceTts
        if (!ready || tts == null || spokenText.isBlank()) {
            mainHandler.post {
                onError("ऑफलाइन आवाज सेवा या डिव्हाइसवर उपलब्ध नाही. कृपया इंटरनेट सुरू करून प्रयत्न करा.")
            }
            return
        }

        val utteranceId = "gita_offline_${UUID.randomUUID()}"
        activeOfflineUtteranceId = utteranceId
        // Estimate duration at ~11 characters/sec for calm Marathi/Sanskrit pacing
        val estimatedMs = (spokenText.length * 92).coerceIn(3_500, 95_000)
        deviceTtsEstimatedDurationMs = estimatedMs

        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {
                if (id != activeOfflineUtteranceId) return
                isDeviceTtsSpeaking = true
                deviceTtsStartElapsedMs = SystemClock.elapsedRealtime()
                mainHandler.post { onStarted() }
            }

            override fun onDone(id: String?) {
                if (id != activeOfflineUtteranceId) return
                isDeviceTtsSpeaking = false
                activeOfflineUtteranceId = null
                mainHandler.post { onCompleted() }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) {
                if (id != activeOfflineUtteranceId) return
                isDeviceTtsSpeaking = false
                activeOfflineUtteranceId = null
                mainHandler.post { onError("ऑफलाइन आवाज प्ले करताना त्रुटी आली.") }
            }

            override fun onError(id: String?, errorCode: Int) {
                if (id != activeOfflineUtteranceId) return
                isDeviceTtsSpeaking = false
                activeOfflineUtteranceId = null
                mainHandler.post { onError("ऑफलाइन आवाज प्ले करताना त्रुटी आली.") }
            }
        })

        val params = Bundle().apply {
            putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId)
        }
        val cleanText = spokenText.take(TextToSpeech.getMaxSpeechInputLength().coerceAtMost(3500))
        val result = tts.speak(cleanText, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        if (result != TextToSpeech.SUCCESS) {
            isDeviceTtsSpeaking = false
            activeOfflineUtteranceId = null
            mainHandler.post { onError("ऑफलाइन आवाज सुरू करता आला नाही.") }
        }
    }

    private fun buildOfflineSpokenText(shloka: ShlokaContent, stage: NarrationStage): String {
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
            }

            NarrationStage.SEEKH_AND_EXAMPLES -> buildString {
                append("बोधकथा. ${shloka.seekhStory.title}. ")
                append("${shloka.seekhStory.setup} ${shloka.seekhStory.turningPoint} ")
                append("शिकवण. ${shloka.seekhStory.moralLesson} ")
                shloka.realLifeExamples.take(2).forEach { ex ->
                    append("${ex.domainLabel}. ${ex.title}. ${ex.gitaApplication} ${ex.outcome} ")
                }
            }

            NarrationStage.IDLE -> shloka.sanskritDevanagari
        }
    }

    // --- MEDIA PLAYER PLAYBACK FOR CACHED / CLOUD WAV ---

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
        if (isDeviceTtsSpeaking) {
            stopDeviceTtsOnly()
            return true
        }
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

    private fun stopDeviceTtsOnly() {
        activeOfflineUtteranceId = null
        isDeviceTtsSpeaking = false
        deviceTtsEstimatedDurationMs = 0
        runCatching { deviceTts?.stop() }
    }

    fun stopPlayback() {
        stopDeviceTtsOnly()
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

    fun getPositionAndDurationMs(): Pair<Int, Int> {
        if (isDeviceTtsSpeaking && deviceTtsEstimatedDurationMs > 0) {
            val elapsed = (SystemClock.elapsedRealtime() - deviceTtsStartElapsedMs)
                .toInt()
                .coerceIn(0, (deviceTtsEstimatedDurationMs - 200).coerceAtLeast(0))
            return elapsed to deviceTtsEstimatedDurationMs
        }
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
        engineScope.cancel()
        runCatching { deviceTts?.shutdown() }
        deviceTts = null
        deviceTtsReady = null
    }

    private fun buildStageDirectorPrompt(shloka: ShlokaContent, stage: NarrationStage): String {
        return when (stage) {
            NarrationStage.SANSKRIT -> buildString {
                appendLine("Chant this Bhagavad Gita Sanskrit verse slowly in a soft, serene female voice with gentle pauses at dandas:")
                appendLine("अध्याय ${shloka.chapter}, श्लोक ${shloka.verse}।")
                appendLine(shloka.sanskritDevanagari)
            }

            NarrationStage.MARATHI_MEANING -> buildString {
                appendLine("Speak this calm Marathi explanation in a warm, gentle, soothing female voice:")
                appendLine(shloka.marathiMeaning)
                if (shloka.keyTeachings.isNotEmpty()) {
                    appendLine("मुख्य शिकवणी:")
                    shloka.keyTeachings.forEachIndexed { idx, teaching ->
                        appendLine("${idx + 1}. $teaching")
                    }
                }
            }

            NarrationStage.SEEKH_AND_EXAMPLES -> buildString {
                appendLine("Narrate this short Marathi moral story and life examples in a warm, gentle female storytelling voice:")
                appendLine("बोधकथा: ${shloka.seekhStory.title}। ${shloka.seekhStory.setup} ${shloka.seekhStory.turningPoint} शिकवण: ${shloka.seekhStory.moralLesson}")
                shloka.realLifeExamples.take(2).forEach { ex ->
                    appendLine("${ex.domainLabel} — ${ex.title}: ${ex.gitaApplication} ${ex.outcome}")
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
            putInt(16)
            putShort(1)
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
