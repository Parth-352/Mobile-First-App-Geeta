package com.example.ads

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Dedicated helper responsible for preloading, caching, and reliably displaying
 * full-screen interstitial ads before shloka audio playback.
 *
 * Keeps only an application [Context] reference (and weak activity reference while waiting
 * briefly for an in-flight ad load), prevents duplicate concurrent loads or overlapping ad
 * presentations, and always guarantees completion callbacks run on the main thread.
 */
class InterstitialAdHelper(
    context: Context,
    private val adUnitId: String = AdConfig.INTERSTITIAL_AD_UNIT_ID,
    private val minIntervalMs: Long = 0L
) {

    companion object {
        private const val TAG = "InterstitialAdHelper"
    }

    private data class PendingShowRequest(
        val activityRef: WeakReference<Activity>,
        val onAdShowing: () -> Unit,
        val onAdCompleted: (Boolean) -> Unit,
        val completed: AtomicBoolean = AtomicBoolean(false),
        var timeoutRunnable: Runnable? = null
    )

    private val appContext: Context = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var interstitialAd: InterstitialAd? = null
    private var pendingShowRequest: PendingShowRequest? = null

    private val isLoading = AtomicBoolean(false)
    private val isShowing = AtomicBoolean(false)
    private var lastShownElapsedMs: Long = 0L

    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    /**
     * Loads an interstitial ad instance if one is not already cached or currently loading.
     */
    fun loadAd() {
        if (interstitialAd != null || !isLoading.compareAndSet(false, true)) {
            return
        }

        mainHandler.post {
            try {
                val request = AdRequest.Builder().build()
                InterstitialAd.load(
                    appContext,
                    adUnitId,
                    request,
                    object : InterstitialAdLoadCallback() {
                        override fun onAdLoaded(ad: InterstitialAd) {
                            interstitialAd = ad
                            isLoading.set(false)
                            _isReady.value = true
                            Log.d(TAG, "Interstitial ad loaded and ready (testIds=${AdConfig.IS_USING_TEST_IDS}).")

                            val pending = pendingShowRequest
                            if (pending != null) {
                                pendingShowRequest = null
                                pending.timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
                                val activity = pending.activityRef.get()
                                if (activity != null && !activity.isFinishing && !activity.isDestroyed) {
                                    presentLoadedAd(
                                        ad = ad,
                                        activity = activity,
                                        onAdShowing = pending.onAdShowing,
                                        onFinished = { shown ->
                                            if (pending.completed.compareAndSet(false, true)) {
                                                pending.onAdCompleted(shown)
                                            }
                                        }
                                    )
                                } else if (pending.completed.compareAndSet(false, true)) {
                                    pending.onAdCompleted(false)
                                }
                            }
                        }

                        override fun onAdFailedToLoad(error: LoadAdError) {
                            interstitialAd = null
                            isLoading.set(false)
                            _isReady.value = false
                            Log.w(TAG, "Interstitial ad failed to load (${error.code}): ${error.message}")

                            val pending = pendingShowRequest
                            if (pending != null) {
                                pendingShowRequest = null
                                pending.timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
                                if (pending.completed.compareAndSet(false, true)) {
                                    pending.onAdCompleted(false)
                                }
                            }
                        }
                    }
                )
            } catch (e: Throwable) {
                interstitialAd = null
                isLoading.set(false)
                _isReady.value = false
                Log.w(TAG, "Interstitial ad SDK unavailable: ${e.message}")
                val pending = pendingShowRequest
                if (pending != null) {
                    pendingShowRequest = null
                    pending.timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
                    if (pending.completed.compareAndSet(false, true)) {
                        pending.onAdCompleted(false)
                    }
                }
            }
        }
    }

    /**
     * Returns true when an interstitial ad instance is loaded and eligible to display.
     */
    fun isAdReady(): Boolean = interstitialAd != null && !isShowing.get()

    /**
     * Displays the cached interstitial ad immediately if ready, or briefly waits (up to
     * [waitTimeoutMs]) for an active ad load to complete before displaying it.
     *
     * Always invokes [onAdCompleted] on the main thread with `true` if the ad was presented
     * and dismissed, or `false` if unavailable/timed out.
     */
    fun loadAndShowAd(
        activity: Activity,
        ignoreCooldown: Boolean = true,
        waitTimeoutMs: Long = 5_000L,
        onAdShowing: () -> Unit = {},
        onAdCompleted: (wasShown: Boolean) -> Unit = {}
    ) {
        mainHandler.post {
            if (activity.isFinishing || activity.isDestroyed) {
                onAdCompleted(false)
                return@post
            }

            if (!ignoreCooldown && minIntervalMs > 0L && lastShownElapsedMs > 0L) {
                val elapsed = SystemClock.elapsedRealtime() - lastShownElapsedMs
                if (elapsed < minIntervalMs) {
                    onAdCompleted(false)
                    return@post
                }
            }

            val cachedAd = interstitialAd
            if (cachedAd != null) {
                presentLoadedAd(
                    ad = cachedAd,
                    activity = activity,
                    onAdShowing = onAdShowing,
                    onFinished = onAdCompleted
                )
                return@post
            }

            if (isShowing.get()) {
                onAdCompleted(false)
                return@post
            }

            // Cancel any stale pending waiter before registering this new foreground request
            pendingShowRequest?.let { stale ->
                stale.timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
                if (stale.completed.compareAndSet(false, true)) {
                    stale.onAdCompleted(false)
                }
            }

            val req = PendingShowRequest(
                activityRef = WeakReference(activity),
                onAdShowing = onAdShowing,
                onAdCompleted = onAdCompleted
            )
            val timeoutTask = Runnable {
                if (pendingShowRequest === req) {
                    pendingShowRequest = null
                }
                if (req.completed.compareAndSet(false, true)) {
                    Log.w(TAG, "Interstitial ad load wait timed out after ${waitTimeoutMs}ms.")
                    req.onAdCompleted(false)
                }
            }
            req.timeoutRunnable = timeoutTask
            pendingShowRequest = req
            mainHandler.postDelayed(timeoutTask, waitTimeoutMs)
            loadAd()
        }
    }

    /**
     * Convenience wrapper that shows a cached interstitial immediately without waiting.
     */
    fun showAd(
        activity: Activity,
        ignoreCooldown: Boolean = false,
        onAdShowing: () -> Unit = {},
        onAdCompleted: () -> Unit = {}
    ) {
        mainHandler.post {
            if (activity.isFinishing || activity.isDestroyed) {
                onAdCompleted()
                return@post
            }

            if (!ignoreCooldown && minIntervalMs > 0L && lastShownElapsedMs > 0L) {
                val elapsed = SystemClock.elapsedRealtime() - lastShownElapsedMs
                if (elapsed < minIntervalMs) {
                    onAdCompleted()
                    return@post
                }
            }

            val ad = interstitialAd
            if (ad == null) {
                _isReady.value = false
                loadAd()
                onAdCompleted()
                return@post
            }

            presentLoadedAd(
                ad = ad,
                activity = activity,
                onAdShowing = onAdShowing,
                onFinished = { onAdCompleted() }
            )
        }
    }

    private fun presentLoadedAd(
        ad: InterstitialAd,
        activity: Activity,
        onAdShowing: () -> Unit,
        onFinished: (Boolean) -> Unit
    ) {
        if (!isShowing.compareAndSet(false, true)) {
            onFinished(false)
            return
        }

        interstitialAd = null
        _isReady.value = false

        val finishedOnce = AtomicBoolean(false)
        fun complete(shown: Boolean) {
            if (finishedOnce.compareAndSet(false, true)) {
                isShowing.set(false)
                loadAd()
                onFinished(shown)
            }
        }

        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                lastShownElapsedMs = SystemClock.elapsedRealtime()
                Log.d(TAG, "Interstitial ad showed full-screen content.")
                onAdShowing()
            }

            override fun onAdDismissedFullScreenContent() {
                Log.d(TAG, "Interstitial ad dismissed; preloading next instance.")
                complete(true)
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                Log.w(TAG, "Interstitial ad failed to show: ${adError.message}")
                complete(false)
            }
        }

        try {
            ad.show(activity)
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error presenting interstitial ad", e)
            complete(false)
        }
    }

    /**
     * Releases any cached ad reference. Safe to call when tearing down resources.
     */
    fun clear() {
        pendingShowRequest?.let { pending ->
            pending.timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
            if (pending.completed.compareAndSet(false, true)) {
                pending.onAdCompleted(false)
            }
        }
        pendingShowRequest = null
        interstitialAd?.fullScreenContentCallback = null
        interstitialAd = null
        isLoading.set(false)
        isShowing.set(false)
        _isReady.value = false
    }
}
