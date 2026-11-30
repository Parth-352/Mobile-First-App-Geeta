package com.example.core

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Centralized, crystal-clear error classification so EVERY failure across AI, Audio, Firestore,
 * Auth, and Partner flows tells the user specifically WHAT failed, WHY it failed, and WHAT to do.
 */
object AppErrorFormatter {

    data class ExplainedError(
        val code: String,
        val userMessage: String,
        val technicalSummary: String
    )

    fun explain(areaMarathi: String, throwable: Throwable?): ExplainedError {
        if (throwable == null) {
            return ExplainedError(
                code = "ERR-UNKNOWN",
                userMessage = "$areaMarathi: अनपेक्षित त्रुटी आली. कृपया पुन्हा प्रयत्न करा. [ERR-UNKNOWN]",
                technicalSummary = "Unknown null throwable"
            )
        }

        val root = unwrapCause(throwable)
        val rawMsg = listOfNotNull(throwable.message, root.message).joinToString(" | ")
        val lower = rawMsg.lowercase(Locale.US)
        val className = root.javaClass.simpleName

        val (code, reason) = when {
            root is UnknownHostException || root is FirebaseNetworkException ||
                lower.contains("unable to resolve host") || lower.contains("network error") ||
                lower.contains("no address associated") -> {
                "ERR-NET" to "इंटरनेट कनेक्शन तुटले आहे किंवा नेटवर्क उपलब्ध नाही. कृपया Wi-Fi / Mobile Data तपासा."
            }

            root is TimeoutCancellationException || root is SocketTimeoutException ||
                lower.contains("timed out") || lower.contains("timeout") || lower.contains("deadline_exceeded") -> {
                "ERR-TIMEOUT" to "सर्व्हरकडून प्रतिसाद येण्यास जास्त वेळ लागला (Request Timeout). कृपया पुन्हा प्रयत्न करा."
            }

            lower.contains("app check") || lower.contains("appcheck") ||
                (lower.contains("403") && lower.contains("token")) -> {
                "ERR-APPCHECK" to "Firebase App Check टोकन अवैध किंवा कालबाह्य आहे. कृपया डिव्हाइसचा Debug Token तपासा किंवा अ‍ॅप पुन्हा सुरू करा."
            }

            lower.contains("safety") || className.contains("ResponseStopped", ignoreCase = true) -> {
                "ERR-SAFETY" to "सामग्री सुरक्षा फिल्टरमुळे (Safety Filter) उत्तर थांबवले गेले. कृपया प्रश्न वेगळ्या शब्दांत विचारा."
            }

            root is FirebaseTooManyRequestsException || lower.contains("429") ||
                lower.contains("quota") || lower.contains("resource_exhausted") ||
                lower.contains("too many requests") -> {
                "ERR-QUOTA" to "अल्पकाळात खूप विनंत्या गेल्या आहेत (Rate/Quota Limit). कृपया १ मिनिटाने पुन्हा प्रयत्न करा."
            }

            root is FirebaseAuthRecentLoginRequiredException -> {
                "ERR-REAUTH" to "सुरक्षेसाठी खाते कायमचे हटवण्यापूर्वी कृपया एकदा साइन आउट करून पुन्हा साइन इन करा."
            }

            root is FirebaseAuthInvalidCredentialsException -> {
                "ERR-AUTH-CRED" to "साइन-इन प्रमाणपत्र किंवा OTP अवैध/कालबाह्य आहे. कृपया पुन्हा प्रयत्न करा."
            }

            root is FirebaseAuthException -> {
                "ERR-AUTH-${root.errorCode}" to "खाते प्रमाणीकरण त्रुटी (${root.errorCode}): कृपया पुन्हा साइन इन करा."
            }

            root is FirebaseFirestoreException -> {
                when (root.code) {
                    FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                        "ERR-FS-PERM" to "क्लाउड परवानगी नाकारली गेली (Permission Denied). कृपया साइन इन तपासा."
                    FirebaseFirestoreException.Code.UNAVAILABLE ->
                        "ERR-FS-OFFLINE" to "क्लाउड सर्व्हर तात्पुरता उपलब्ध नाही. कृपया थोड्या वेळाने पुन्हा प्रयत्न करा."
                    FirebaseFirestoreException.Code.NOT_FOUND ->
                        "ERR-FS-404" to "विनंती केलेला डेटा क्लाउडवर सापडला नाही."
                    FirebaseFirestoreException.Code.INVALID_ARGUMENT ->
                        "ERR-FS-INVALID" to "प्रविष्ट केलेली माहिती अवैध आहे. कृपया सर्व रकाने तपासा."
                    else ->
                        "ERR-FS-${root.code.name}" to "क्लाउड डेटा त्रुटी (${root.code.name}): ${root.message?.take(100) ?: "पुन्हा प्रयत्न करा."}"
                }
            }

            lower.contains("media") || lower.contains("audio") || lower.contains("wav") -> {
                "ERR-AUDIO" to "ऑडिओ फाइल प्ले करताना अडचण आली (${rawMsg.take(80)}). कृपया पुन्हा टॅप करा."
            }

            root is IllegalArgumentException || root is IllegalStateException -> {
                "ERR-VALID" to (root.message?.takeIf { it.isNotBlank() } ?: "प्रविष्ट केलेली माहिती अपूर्ण किंवा अवैध आहे.")
            }

            else -> {
                val detail = root.message?.takeIf { it.isNotBlank() }?.take(120) ?: className
                "ERR-APP" to "$detail — कृपया पुन्हा प्रयत्न करा."
            }
        }

        val formatted = "$areaMarathi — $reason [$code]"
        return ExplainedError(
            code = code,
            userMessage = formatted,
            technicalSummary = "$className: ${rawMsg.take(260)}"
        )
    }

    private fun unwrapCause(t: Throwable): Throwable {
        var cur: Throwable = t
        var depth = 0
        while (cur.cause != null && cur.cause !== cur && depth < 6) {
            cur = cur.cause!!
            depth++
        }
        return cur
    }
}

data class TrackedError(
    val id: String,
    val timestampMs: Long,
    val area: String,
    val code: String,
    val userMessage: String,
    val technicalDetail: String
) {
    fun formattedTime(): String {
        return SimpleDateFormat("dd MMM, HH:mm:ss", Locale.getDefault()).format(Date(timestampMs))
    }
}

/**
 * Lightweight, privacy-safe on-device Error Tracker & Crash Recorder.
 * Stores the last 40 errors locally so the user or developer can inspect exact error codes
 * and diagnostics inside Settings -> Error Diagnostics.
 */
object AppErrorTracker {
    private const val TAG = "AppErrorTracker"
    private const val FILE_NAME = "gita_error_diagnostics.json"
    private const val MAX_ENTRIES = 40

    @Volatile private var logFile: File? = null
    @Volatile private var crashHandlerInstalled = false

    private val _recentErrors = MutableStateFlow<List<TrackedError>>(emptyList())
    val recentErrors: StateFlow<List<TrackedError>> = _recentErrors.asStateFlow()

    fun init(context: Context) {
        val file = File(context.applicationContext.filesDir, FILE_NAME)
        logFile = file
        loadPersisted(file)

        if (!crashHandlerInstalled) {
            crashHandlerInstalled = true
            val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                runCatching {
                    record(
                        area = "Uncaught Crash (${thread.name})",
                        throwable = throwable,
                        overrideMessage = "अ‍ॅपमध्ये अनपेक्षित क्रॅश झाला: ${throwable.javaClass.simpleName}"
                    )
                }
                previousHandler?.uncaughtException(thread, throwable)
            }
        }
    }

    fun explainAndTrack(areaMarathi: String, throwable: Throwable?): String {
        val explained = AppErrorFormatter.explain(areaMarathi, throwable)
        recordEntry(
            TrackedError(
                id = "${System.currentTimeMillis()}_${explained.code}",
                timestampMs = System.currentTimeMillis(),
                area = areaMarathi,
                code = explained.code,
                userMessage = explained.userMessage,
                technicalDetail = explained.technicalSummary
            )
        )
        return explained.userMessage
    }

    fun record(area: String, throwable: Throwable?, overrideMessage: String? = null) {
        val explained = AppErrorFormatter.explain(area, throwable)
        recordEntry(
            TrackedError(
                id = "${System.currentTimeMillis()}_${explained.code}",
                timestampMs = System.currentTimeMillis(),
                area = area,
                code = explained.code,
                userMessage = overrideMessage ?: explained.userMessage,
                technicalDetail = explained.technicalSummary
            )
        )
    }

    fun recordSimple(area: String, code: String, message: String) {
        recordEntry(
            TrackedError(
                id = "${System.currentTimeMillis()}_$code",
                timestampMs = System.currentTimeMillis(),
                area = area,
                code = code,
                userMessage = message,
                technicalDetail = message
            )
        )
    }

    fun clearAll() {
        _recentErrors.value = emptyList()
        runCatching { logFile?.delete() }
    }

    fun exportAsPlainText(): String {
        val list = _recentErrors.value
        if (list.isEmpty()) return "Gita Bodh Diagnostics: No errors recorded."
        return buildString {
            appendLine("=== Gita Bodh Error Diagnostics (${list.size} entries) ===")
            list.forEach { e ->
                appendLine("[${e.formattedTime()}] [${e.code}] ${e.area}")
                appendLine("  User: ${e.userMessage}")
                appendLine("  Tech: ${e.technicalDetail}")
            }
        }
    }

    private fun recordEntry(entry: TrackedError) {
        Log.e(TAG, "[${entry.code}] ${entry.area}: ${entry.technicalDetail}")
        val updated = (listOf(entry) + _recentErrors.value).take(MAX_ENTRIES)
        _recentErrors.value = updated
        persist(updated)
    }

    private fun loadPersisted(file: File) {
        if (!file.exists()) return
        runCatching {
            val arr = JSONArray(file.readText())
            val list = buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        TrackedError(
                            id = o.optString("id"),
                            timestampMs = o.optLong("ts"),
                            area = o.optString("area"),
                            code = o.optString("code"),
                            userMessage = o.optString("userMsg"),
                            technicalDetail = o.optString("tech")
                        )
                    )
                }
            }
            _recentErrors.value = list
        }
    }

    private fun persist(list: List<TrackedError>) {
        val file = logFile ?: return
        runCatching {
            val arr = JSONArray()
            list.forEach { e ->
                arr.put(
                    JSONObject().apply {
                        put("id", e.id)
                        put("ts", e.timestampMs)
                        put("area", e.area)
                        put("code", e.code)
                        put("userMsg", e.userMessage)
                        put("tech", e.technicalDetail)
                    }
                )
            }
            file.writeText(arr.toString())
        }
    }
}

/**
 * Privacy-friendly on-device Analytics tracker for product usage insights
 * (tracks screen views, shloka listens, Ask Gita queries, sign-ins, and onboarding completion).
 */
object AppAnalytics {
    private const val TAG = "GitaAnalytics"
    private const val FILE_NAME = "gita_analytics_counts.json"

    @Volatile private var statsFile: File? = null
    private val counts = ConcurrentHashMap<String, Int>()
    private val _summary = MutableStateFlow<Map<String, Int>>(emptyMap())
    val summary: StateFlow<Map<String, Int>> = _summary.asStateFlow()

    fun init(context: Context) {
        val file = File(context.applicationContext.filesDir, FILE_NAME)
        statsFile = file
        if (file.exists()) {
            runCatching {
                val obj = JSONObject(file.readText())
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    counts[k] = obj.optInt(k, 0)
                }
                _summary.value = counts.toMap()
            }
        }
    }

    fun track(event: String, detail: String = "") {
        val next = (counts[event] ?: 0) + 1
        counts[event] = next
        _summary.value = counts.toMap()
        Log.i(TAG, "event=$event count=$next ${if (detail.isNotBlank()) "detail=$detail" else ""}")
        persist()
    }

    private fun persist() {
        val file = statsFile ?: return
        runCatching {
            val obj = JSONObject()
            counts.forEach { (k, v) -> obj.put(k, v) }
            file.writeText(obj.toString())
        }
    }
}

/**
 * Client-side sliding-window + cooldown Rate Limiter to protect AI & Auth endpoints
 * from accidental rapid double-taps or spam, returning clear retry-after wait times.
 */
object ClientRateLimiter {
    private val history = ConcurrentHashMap<String, MutableList<Long>>()

    data class RateLimitVerdict(
        val allowed: Boolean,
        val retryAfterSeconds: Int = 0
    )

    @Synchronized
    fun checkAndConsume(
        actionKey: String,
        maxRequestsInWindow: Int,
        windowMs: Long,
        minIntervalMs: Long = 0L
    ): RateLimitVerdict {
        val now = System.currentTimeMillis()
        val list = history.getOrPut(actionKey) { mutableListOf() }
        list.removeAll { now - it > windowMs }

        val lastTs = list.lastOrNull()
        if (lastTs != null && minIntervalMs > 0L && now - lastTs < minIntervalMs) {
            val waitSec = (((minIntervalMs - (now - lastTs)) + 999L) / 1000L).toInt().coerceAtLeast(1)
            return RateLimitVerdict(allowed = false, retryAfterSeconds = waitSec)
        }

        if (list.size >= maxRequestsInWindow) {
            val oldest = list.first()
            val waitSec = (((windowMs - (now - oldest)) + 999L) / 1000L).toInt().coerceAtLeast(1)
            return RateLimitVerdict(allowed = false, retryAfterSeconds = waitSec)
        }

        list.add(now)
        return RateLimitVerdict(allowed = true)
    }
}
