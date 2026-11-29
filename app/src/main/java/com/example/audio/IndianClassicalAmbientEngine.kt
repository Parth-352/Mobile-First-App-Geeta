package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import com.example.data.AmbientMusicStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Real-time procedural Indian classical temple soundscape in serene Raga Yaman (C tonic).
 *
 * Synthesizes:
 * - Authentic staggered 4-string Tanpura cycle (Pa - Sa' - Sa' - Sa) with warm jawari overtones
 * - Deep, velvety Bass Bansuri (bamboo flute) playing unhurried Raga Yaman alaap phrases
 *   with delayed breath vibrato, smooth meend pitch glides, and filtered air texture
 * - Polyphonic soft Sitar / Santoor resonant plucks (3 overlapping voices) with warm damping
 * - Whisper-quiet distant Tibetan/Temple singing bowl harmonic swells
 * - Warm low-pass damped dual-tap stereo temple reverb
 *
 * Smoothly auto-ducks when the gentle female voice speaks and fades to silence during ads.
 */
class IndianClassicalAmbientEngine {

    companion object {
        private const val TAG = "AmbientClassicalEngine"
        private const val SAMPLE_RATE = 32000
        private const val CHUNK_FRAMES = 1024
        private const val TWO_PI = 2.0 * PI

        // Raga Yaman in warm bass register (Tonic Sa = C4 = 261.63 Hz; Tivra Ma = F#4)
        private val YAMAN_FLUTE_NOTES = doubleArrayOf(
            246.94, // 0: Mandra Ni (B3)
            261.63, // 1: Sa (C4)
            293.66, // 2: Re (D4)
            329.63, // 3: Ga (E4) — Vadi (soul note of Yaman)
            369.99, // 4: Ma# (F#4) — Tivra Madhyam
            392.00, // 5: Pa (G4)
            440.00, // 6: Dha (A4)
            493.88, // 7: Ni (B4) — Samvadi
            523.25  // 8: Sa' (C5)
        )

        // Traditional meditative Raga Yaman alaap phrases (indices into YAMAN_FLUTE_NOTES)
        private val YAMAN_PHRASES = arrayOf(
            intArrayOf(0, 2, 3, 2, 1),          // Ni - Re - Ga - Re - Sa
            intArrayOf(1, 2, 3, 4, 3, 2, 1),    // Sa - Re - Ga - Ma# - Ga - Re - Sa
            intArrayOf(0, 2, 3, 4, 5, 4, 3),    // Ni - Re - Ga - Ma# - Pa - Ma# - Ga
            intArrayOf(3, 4, 6, 5, 4, 3),       // Ga - Ma# - Dha - Pa - Ma# - Ga
            intArrayOf(4, 6, 7, 6, 5, 3),       // Ma# - Dha - Ni - Dha - Pa - Ga
            intArrayOf(5, 6, 7, 8, 7, 6, 5),    // Pa - Dha - Ni - Sa' - Ni - Dha - Pa
            intArrayOf(5, 4, 3, 2, 1)           // Pa - Ma# - Ga - Re - Sa (peaceful cadence)
        )

        // Warm Sitar / Santoor chordal resonance notes in Raga Yaman
        private val YAMAN_PLUCK_NOTES = doubleArrayOf(
            130.81, // Mandra Sa (C3)
            196.00, // Mandra Pa (G3)
            246.94, // Mandra Ni (B3)
            261.63, // Sa (C4)
            293.66, // Re (D4)
            329.63, // Ga (E4)
            369.99, // Ma# (F#4)
            392.00, // Pa (G4)
            493.88  // Ni (B4)
        )

        // 4-string Tanpura tuning: Pa (G2), Sa (C3), Sa (C3 slight detune), Mandra Sa (C2)
        private val TANPURA_STRINGS = doubleArrayOf(
            196.00,
            261.63,
            262.10,
            130.81
        )
    }

    private class PluckVoice(
        var active: Boolean = false,
        var freq: Double = 261.63,
        var phase: Double = 0.0,
        var elapsed: Double = 0.0,
        var duration: Double = 4.5,
        var pan: Double = 0.5, // 0 = left, 1 = right
        var amp: Double = 0.18,
        var lpState: Double = 0.0
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var renderJob: Job? = null

    @Volatile private var enabled: Boolean = true
    @Volatile private var lifecycleActive: Boolean = false
    @Volatile private var style: AmbientMusicStyle = AmbientMusicStyle.FLUTE_AND_SITAR
    @Volatile private var baseVolume: Float = 0.22f
    @Volatile private var ducked: Boolean = false
    @Volatile private var adMuted: Boolean = false

    fun updateSettings(
        isEnabled: Boolean,
        musicStyle: AmbientMusicStyle,
        volume: Float
    ) {
        enabled = isEnabled
        style = musicStyle
        baseVolume = volume.coerceIn(0.05f, 0.45f)
        syncPlayback()
    }

    fun setDucked(isDucked: Boolean) {
        ducked = isDucked
    }

    fun setAdMuted(isMuted: Boolean) {
        adMuted = isMuted
    }

    fun onAppForeground() {
        lifecycleActive = true
        syncPlayback()
    }

    fun onAppBackground() {
        lifecycleActive = false
        stopRendering()
    }

    fun release() {
        lifecycleActive = false
        enabled = false
        stopRendering()
    }

    private fun syncPlayback() {
        if (enabled && lifecycleActive) {
            if (renderJob?.isActive != true) {
                startRendering()
            }
        } else {
            stopRendering()
        }
    }

    private fun startRendering() {
        stopRendering()
        renderJob = scope.launch {
            var audioTrack: AudioTrack? = null
            try {
                var activeSampleRate = SAMPLE_RATE
                var minBuf = AudioTrack.getMinBufferSize(
                    activeSampleRate,
                    AudioFormat.CHANNEL_OUT_STEREO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                if (minBuf <= 0) {
                    activeSampleRate = 44100
                    minBuf = AudioTrack.getMinBufferSize(
                        activeSampleRate,
                        AudioFormat.CHANNEL_OUT_STEREO,
                        AudioFormat.ENCODING_PCM_16BIT
                    )
                }
                if (minBuf <= 0) {
                    Log.w(TAG, "AudioTrack unsupported on this device (minBuf=$minBuf)")
                    return@launch
                }
                val bufferBytes = maxOf(minBuf * 2, CHUNK_FRAMES * 4 * 4)

                audioTrack = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(activeSampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build()
                    )
                    .setBufferSizeInBytes(bufferBytes)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()

                audioTrack.play()

                val pcm = ShortArray(CHUNK_FRAMES * 2)
                val dt = 1.0 / activeSampleRate
                val random = Random(System.currentTimeMillis())

                // Warm dual-tap stereo temple reverb buffers (0.29s and 0.44s)
                val delayLenA = (activeSampleRate * 0.29).toInt()
                val delayLenB = (activeSampleRate * 0.44).toInt()
                val delayAL = DoubleArray(delayLenA)
                val delayAR = DoubleArray(delayLenA)
                val delayBL = DoubleArray(delayLenB)
                val delayBR = DoubleArray(delayLenB)
                var idxA = 0
                var idxB = 0
                var reverbLpL = 0.0
                var reverbLpR = 0.0

                // Staggered 4-string Tanpura state
                val tanpuraPhases = DoubleArray(4)
                val tanpuraElapsed = doubleArrayOf(0.0, 1.15, 2.30, 3.45)
                var tanpuraStringIdx = 0
                var tanpuraPluckTimer = 0.4
                var tanpuraLp = 0.0
                var warmPadPhase1 = 0.0
                var warmPadPhase2 = 0.0
                var warmPadLfo = 0.0

                // Velvety Bass Bansuri state
                var flutePhase = 0.0
                var fluteVibPhase = 0.0
                var currentFluteFreq = YAMAN_FLUTE_NOTES[1]
                var targetFluteFreq = YAMAN_FLUTE_NOTES[1]
                var phraseIndex = 0
                var noteInPhrase = 0
                var fluteNoteElapsed = 0.0
                var fluteNoteDuration = 3.2
                var fluteRestRemaining = 1.2
                var breathNoiseLp = 0.0

                // Polyphonic Sitar / Santoor voices (3 overlapping voices)
                val plucks = Array(3) { PluckVoice() }
                var nextPluckVoice = 0
                var pluckCooldown = 1.8

                // Distant Temple Singing Bowl shimmer (gentle harmonic swell every ~14s)
                var bowlPhase1 = 0.0
                var bowlPhase2 = 0.0
                var bowlElapsed = 20.0
                var bowlCooldown = 5.5
                var bowlFreq = 261.63

                // Master warm smoothing & gentle low-pass
                var smoothedGain = 0.0
                var masterLpL = 0.0
                var masterLpR = 0.0

                while (isActive && enabled && lifecycleActive) {
                    val activeStyle = style
                    val targetGain = when {
                        adMuted -> 0.0
                        ducked -> baseVolume * 0.22
                        else -> baseVolume.toDouble()
                    }
                    val fluteAllowed = activeStyle == AmbientMusicStyle.FLUTE_AND_SITAR ||
                        activeStyle == AmbientMusicStyle.BANSURI_FLUTE
                    val sitarAllowed = activeStyle == AmbientMusicStyle.FLUTE_AND_SITAR ||
                        activeStyle == AmbientMusicStyle.SITAR_TANPURA

                    for (i in 0 until CHUNK_FRAMES) {
                        // Ultra-smooth fade-in, ducking, and ad muting
                        smoothedGain += (targetGain - smoothedGain) * 0.00032

                        // ---------------------------------------------------------
                        // 1. STAGGERED 4-STRING TEMPLE TANPURA + VELVET OM DRONE
                        // ---------------------------------------------------------
                        tanpuraPluckTimer -= dt
                        if (tanpuraPluckTimer <= 0.0) {
                            tanpuraElapsed[tanpuraStringIdx] = 0.0
                            tanpuraStringIdx = (tanpuraStringIdx + 1) % 4
                            // Traditional meditative spacing (slightly longer breath after Mandra Sa)
                            tanpuraPluckTimer = if (tanpuraStringIdx == 0) 1.55 else 1.12
                        }

                        var rawTanpura = 0.0
                        for (s in 0 until 4) {
                            tanpuraElapsed[s] += dt
                            val freq = TANPURA_STRINGS[s]
                            tanpuraPhases[s] = (tanpuraPhases[s] + TWO_PI * freq * dt) % TWO_PI
                            val t = tanpuraElapsed[s]
                            // Smooth soft-finger pluck attack + long organic shimmer decay
                            val atk = (t / 0.14).coerceAtMost(1.0)
                            val dec = exp(-t * 0.42)
                            // Jawari bridge overtones bloom gently after the pluck
                            val jawariBloom = (1.0 - exp(-t * 1.4)) * exp(-t * 0.55)
                            val p = tanpuraPhases[s]
                            val stringVal = (
                                0.52 * sin(p) +
                                    0.22 * sin(p * 2.0) +
                                    0.12 * jawariBloom * sin(p * 3.0) +
                                    0.07 * jawariBloom * sin(p * 4.0) +
                                    0.04 * jawariBloom * sin(p * 5.0)
                                ) * atk * dec
                            rawTanpura += stringVal * (if (s == 3) 0.34 else 0.24)
                        }
                        // Warm low-pass filter on tanpura for wooden gourd mellowness
                        tanpuraLp += (rawTanpura - tanpuraLp) * 0.16

                        // Subtle warm harmonic pad (C2 + G2) breathing slowly underneath
                        warmPadPhase1 = (warmPadPhase1 + TWO_PI * 130.81 * dt) % TWO_PI
                        warmPadPhase2 = (warmPadPhase2 + TWO_PI * 196.00 * dt) % TWO_PI
                        warmPadLfo = (warmPadLfo + TWO_PI * 0.08 * dt) % TWO_PI
                        val padBreath = 0.65 + 0.35 * sin(warmPadLfo)
                        val padSample = (0.65 * sin(warmPadPhase1) + 0.35 * sin(warmPadPhase2)) * 0.10 * padBreath

                        val droneL = tanpuraLp * 0.36 + padSample * 0.92
                        val droneR = tanpuraLp * 0.36 + padSample * 1.08

                        // ---------------------------------------------------------
                        // 2. DEEP VELVETY BASS BANSURI (RAGA YAMAN ALAAP)
                        // ---------------------------------------------------------
                        var fluteSample = 0.0
                        if (fluteAllowed) {
                            if (fluteRestRemaining > 0.0) {
                                fluteRestRemaining -= dt
                                if (fluteRestRemaining <= 0.0) {
                                    val phrase = YAMAN_PHRASES[phraseIndex]
                                    val noteIdx = phrase[noteInPhrase]
                                    targetFluteFreq = YAMAN_FLUTE_NOTES[noteIdx]
                                    fluteNoteElapsed = 0.0
                                    // Hold Vadi (Ga), Samvadi (Ni), and Sa longer for true classical rasa
                                    val isRestNote = noteIdx == 1 || noteIdx == 3 || noteIdx == 5
                                    fluteNoteDuration = if (isRestNote) {
                                        3.1 + random.nextDouble() * 1.5
                                    } else {
                                        2.1 + random.nextDouble() * 1.1
                                    }
                                    noteInPhrase++
                                    if (noteInPhrase >= phrase.size) {
                                        noteInPhrase = 0
                                        phraseIndex = (phraseIndex + 1 + random.nextInt(2)) % YAMAN_PHRASES.size
                                    }
                                }
                            } else {
                                fluteNoteElapsed += dt
                                // Expressive slow meend glide into the target note
                                currentFluteFreq += (targetFluteFreq - currentFluteFreq) * 0.0011

                                val progress = (fluteNoteElapsed / fluteNoteDuration).coerceIn(0.0, 1.0)
                                // Delayed gentle breath vibrato (blooms naturally after 25% of note)
                                val vibDepth = ((progress - 0.22) / 0.35).coerceIn(0.0, 1.0) * 0.0032
                                fluteVibPhase = (fluteVibPhase + TWO_PI * 3.8 * dt) % TWO_PI
                                val vibrato = 1.0 + vibDepth * sin(fluteVibPhase)

                                flutePhase = (flutePhase + TWO_PI * currentFluteFreq * vibrato * dt) % TWO_PI

                                // Soft breathy attack & lingering taper envelope
                                val attackEnv = sin((progress / 0.35).coerceAtMost(1.0) * (PI * 0.5))
                                val releaseEnv = sin(((1.0 - progress) / 0.42).coerceAtMost(1.0) * (PI * 0.5))
                                val env = attackEnv * releaseEnv

                                // Warm low-pass filtered air breath texture (no harsh hiss)
                                val white = random.nextDouble() * 2.0 - 1.0
                                breathNoiseLp += (white - breathNoiseLp) * 0.09
                                val softBreath = breathNoiseLp * 0.032 * env

                                // Hollow bamboo flute timbre (rich warm fundamental + soft 2nd harmonic)
                                fluteSample = (
                                    0.84 * sin(flutePhase) +
                                        0.13 * sin(flutePhase * 2.0) +
                                        0.022 * sin(flutePhase * 3.0) +
                                        softBreath
                                    ) * env * 0.29

                                if (fluteNoteElapsed >= fluteNoteDuration) {
                                    fluteRestRemaining = if (noteInPhrase == 0) {
                                        2.8 + random.nextDouble() * 2.2 // Contemplative silence between alaap phrases
                                    } else {
                                        0.18 + random.nextDouble() * 0.38
                                    }
                                }
                            }
                        }

                        // ---------------------------------------------------------
                        // 3. POLYPHONIC SOFT SITAR / SANTOOR RESONANT CHIMES
                        // ---------------------------------------------------------
                        var pluckL = 0.0
                        var pluckR = 0.0
                        if (sitarAllowed) {
                            pluckCooldown -= dt
                            if (pluckCooldown <= 0.0) {
                                val v = plucks[nextPluckVoice]
                                nextPluckVoice = (nextPluckVoice + 1) % plucks.size
                                v.active = true
                                v.freq = YAMAN_PLUCK_NOTES[random.nextInt(YAMAN_PLUCK_NOTES.size)]
                                v.phase = 0.0
                                v.elapsed = 0.0
                                v.duration = 4.6
                                v.pan = 0.25 + random.nextDouble() * 0.50
                                v.amp = if (activeStyle == AmbientMusicStyle.SITAR_TANPURA) 0.21 else 0.15
                                v.lpState = 0.0
                                pluckCooldown = if (activeStyle == AmbientMusicStyle.SITAR_TANPURA) {
                                    1.6 + random.nextDouble() * 1.9
                                } else {
                                    3.2 + random.nextDouble() * 3.4
                                }
                            }

                            for (v in plucks) {
                                if (!v.active) continue
                                v.elapsed += dt
                                if (v.elapsed >= v.duration) {
                                    v.active = false
                                    continue
                                }
                                v.phase = (v.phase + TWO_PI * v.freq * dt) % TWO_PI
                                val t = v.elapsed
                                val attack = (t / 0.018).coerceAtMost(1.0)
                                // Higher harmonics decay faster than fundamental — warm plucked string physics!
                                val env1 = exp(-t * 0.95)
                                val env2 = exp(-t * 1.85)
                                val env3 = exp(-t * 3.10)
                                val raw = (
                                    0.58 * env1 * sin(v.phase) +
                                        0.26 * env2 * sin(v.phase * 2.0) +
                                        0.12 * env3 * sin(v.phase * 3.0) +
                                        0.05 * env3 * sin(v.phase * 4.0)
                                    ) * attack * v.amp

                                // Gentle damping filter for silk-soft santoor/sitar warmth
                                v.lpState += (raw - v.lpState) * 0.24
                                pluckL += v.lpState * (1.0 - v.pan * 0.5)
                                pluckR += v.lpState * (0.5 + v.pan * 0.5)
                            }
                        }

                        // ---------------------------------------------------------
                        // 4. DISTANT TEMPLE SINGING BOWL HARMONIC SWELL
                        // ---------------------------------------------------------
                        var bowlSample = 0.0
                        bowlCooldown -= dt
                        if (bowlCooldown <= 0.0) {
                            bowlFreq = if (random.nextBoolean()) 261.63 else 392.00 // Sa or Pa
                            bowlElapsed = 0.0
                            bowlCooldown = 13.0 + random.nextDouble() * 7.0
                        }
                        if (bowlElapsed < 9.5) {
                            bowlElapsed += dt
                            bowlPhase1 = (bowlPhase1 + TWO_PI * bowlFreq * dt) % TWO_PI
                            // Characteristic shimmering beat overtone of a bronze singing bowl
                            bowlPhase2 = (bowlPhase2 + TWO_PI * (bowlFreq * 2.756) * dt) % TWO_PI
                            val atk = (bowlElapsed / 0.35).coerceAtMost(1.0)
                            val dec = exp(-bowlElapsed * 0.48)
                            bowlSample = (0.78 * sin(bowlPhase1) + 0.14 * exp(-bowlElapsed * 0.9) * sin(bowlPhase2)) * atk * dec * 0.085
                        }

                        // ---------------------------------------------------------
                        // 5. WARM DAMPED DUAL-TAP STEREO TEMPLE REVERB
                        // ---------------------------------------------------------
                        val dryL = droneL + fluteSample * 0.88 + pluckL + bowlSample * 0.95
                        val dryR = droneR + fluteSample * 1.06 + pluckR + bowlSample * 1.05

                        val tapAL = delayAL[idxA]
                        val tapAR = delayAR[idxA]
                        val tapBL = delayBL[idxB]
                        val tapBR = delayBR[idxB]

                        // Low-pass damp feedback so reverb decays warm and plush (never metallic)
                        reverbLpL += ((tapAR * 0.52 + tapBL * 0.48) - reverbLpL) * 0.28
                        reverbLpR += ((tapAL * 0.52 + tapBR * 0.48) - reverbLpR) * 0.28

                        delayAL[idxA] = dryL + reverbLpR * 0.36
                        delayAR[idxA] = dryR + reverbLpL * 0.36
                        delayBL[idxB] = dryL * 0.72 + reverbLpL * 0.30
                        delayBR[idxB] = dryR * 0.72 + reverbLpR * 0.30

                        idxA = (idxA + 1) % delayLenA
                        idxB = (idxB + 1) % delayLenB

                        val wetMixL = dryL * 0.76 + (tapAL * 0.55 + tapBL * 0.45) * 0.42
                        val wetMixR = dryR * 0.76 + (tapAR * 0.55 + tapBR * 0.45) * 0.42

                        // Gentle analog warmth & soft tanh saturation limiter (zero digital clipping)
                        masterLpL += (wetMixL - masterLpL) * 0.48
                        masterLpR += (wetMixR - masterLpR) * 0.48

                        val outL = tanh(masterLpL * smoothedGain * 1.35).coerceIn(-0.92, 0.92)
                        val outR = tanh(masterLpR * smoothedGain * 1.35).coerceIn(-0.92, 0.92)

                        pcm[i * 2] = (outL * Short.MAX_VALUE).toInt().toShort()
                        pcm[i * 2 + 1] = (outR * Short.MAX_VALUE).toInt().toShort()
                    }

                    audioTrack.write(pcm, 0, pcm.size)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.w(TAG, "Ambient audio render loop stopped: ${e.message}")
            } finally {
                try {
                    audioTrack?.pause()
                    audioTrack?.flush()
                    audioTrack?.stop()
                    audioTrack?.release()
                } catch (_: Throwable) {
                }
            }
        }
    }

    private fun stopRendering() {
        renderJob?.cancel()
        renderJob = null
    }
}
