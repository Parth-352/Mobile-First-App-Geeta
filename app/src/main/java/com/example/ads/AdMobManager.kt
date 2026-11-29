package com.example.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Single centralized configuration for Google AdMob credentials.
 *
 * Currently configured with Google's official Test Ad Unit IDs so you can safely review,
 * test, and finalize Gita Bodh without needing an AdMob account yet.
 * When ready for Play Store release, replace the 3 unit IDs here and the App ID in AndroidManifest.xml.
 */
object AdConfig {
    const val IS_USING_TEST_IDS: Boolean = true

    const val BANNER_AD_UNIT_ID: String = "ca-app-pub-3940256099942544/9214589741"
    const val INTERSTITIAL_AD_UNIT_ID: String = "ca-app-pub-3940256099942544/1033173712"
    const val REWARDED_AD_UNIT_ID: String = "ca-app-pub-3940256099942544/5224354917"

    // Show an interstitial ad cleanly between every 2 completed audio narrations/stages
    const val AUDIO_CLIPS_PER_INTERSTITIAL: Int = 2
    const val SHLOKAS_PER_INTERSTITIAL: Int = 2
}

/**
 * Handles UMP privacy consent + MobileAds initialization and coordinates Banner,
 * Interstitial (via [InterstitialAdHelper]), and Rewarded ads.
 */
class AdMobManager(private val appContext: Context) {

    companion object {
        private const val TAG = "AdMobManager"
    }

    private val isMobileAdsStarted = AtomicBoolean(false)
    val interstitialAdHelper: InterstitialAdHelper = InterstitialAdHelper(
        context = appContext,
        adUnitId = AdConfig.INTERSTITIAL_AD_UNIT_ID,
        minIntervalMs = 0L
    )
    private var rewardedAd: RewardedAd? = null

    fun initializeWithConsent(activity: Activity) {
        try {
            val params = ConsentRequestParameters.Builder()
                .setTagForUnderAgeOfConsent(false)
                .build()
            val consentInfo = UserMessagingPlatform.getConsentInformation(activity)
            consentInfo.requestConsentInfoUpdate(
                activity,
                params,
                {
                    UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { formError ->
                        if (formError != null) {
                            Log.w(TAG, "UMP consent form notice: ${formError.message}")
                        }
                        if (consentInfo.canRequestAds()) {
                            startMobileAdsSdk()
                        }
                    }
                },
                { requestError ->
                    Log.w(TAG, "UMP consent info check skipped/failed: ${requestError.message}")
                    // In non-EEA review environments without live UMP config, initialize test ads safely
                    startMobileAdsSdk()
                }
            )
            if (consentInfo.canRequestAds()) {
                startMobileAdsSdk()
            }
        } catch (e: Throwable) {
            Log.w(TAG, "Consent flow fallback: ${e.message}")
            startMobileAdsSdk()
        }
    }

    private fun startMobileAdsSdk() {
        if (isMobileAdsStarted.getAndSet(true)) return
        try {
            MobileAds.initialize(appContext) {
                Log.d(TAG, "Google Mobile Ads SDK initialized (Test IDs active=${AdConfig.IS_USING_TEST_IDS}).")
                preloadInterstitial()
                preloadRewarded()
            }
        } catch (e: Throwable) {
            Log.e(TAG, "Failed to initialize MobileAds", e)
        }
    }

    fun preloadInterstitial() {
        interstitialAdHelper.loadAd()
    }

    fun showInterstitialIfReady(
        activity: Activity,
        onAdShowing: () -> Unit = {},
        onDismissed: () -> Unit = {}
    ) {
        interstitialAdHelper.showAd(
            activity = activity,
            onAdShowing = onAdShowing,
            onAdCompleted = onDismissed
        )
    }

    fun preloadRewarded() {
        try {
            val request = AdRequest.Builder().build()
            RewardedAd.load(
                appContext,
                AdConfig.REWARDED_AD_UNIT_ID,
                request,
                object : RewardedAdLoadCallback() {
                    override fun onAdLoaded(ad: RewardedAd) {
                        rewardedAd = ad
                        Log.d(TAG, "Rewarded ad ready.")
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        rewardedAd = null
                        Log.w(TAG, "Rewarded ad failed to load: ${error.message}")
                    }
                }
            )
        } catch (e: Throwable) {
            rewardedAd = null
            Log.w(TAG, "Unable to preload rewarded ad: ${e.message}")
        }
    }

    fun showRewardedAd(
        activity: Activity,
        onAdShowing: () -> Unit = {},
        onAdDismissed: () -> Unit = {},
        onRewardEarned: () -> Unit,
        onNotReady: (String) -> Unit
    ) {
        val ad = rewardedAd
        if (ad == null) {
            preloadRewarded()
            onNotReady("जाहिरात लोड होत आहे… काही सेकंदांनी पुन्हा प्रयत्न करा.")
            return
        }
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                onAdShowing()
            }

            override fun onAdDismissedFullScreenContent() {
                rewardedAd = null
                preloadRewarded()
                onAdDismissed()
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                rewardedAd = null
                preloadRewarded()
                onAdDismissed()
                onNotReady("जाहिरात दाखवताना अडचण आली. कृपया पुन्हा प्रयत्न करा.")
            }
        }
        try {
            ad.show(activity) {
                onRewardEarned()
            }
        } catch (e: Throwable) {
            Log.w(TAG, "Failed to show rewarded ad: ${e.message}")
            rewardedAd = null
            preloadRewarded()
            onAdDismissed()
            onNotReady("जाहिरात दाखवताना अडचण आली. कृपया पुन्हा प्रयत्न करा.")
        }
    }
}

/**
 * Lifecycle-aware Jetpack Compose wrapper for an Anchored Adaptive AdMob Banner.
 * Loads the AdRequest strictly once inside `factory` to avoid duplicate ad fetches on recomposition.
 */
@Composable
fun AdMobAdaptiveBanner(
    modifier: Modifier = Modifier,
    adUnitId: String = AdConfig.BANNER_AD_UNIT_ID
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val adView: AdView? = remember(adUnitId) {
        runCatching {
            val metrics = context.resources.displayMetrics
            val density = if (metrics.density > 0f) metrics.density else 1f
            val adWidthDp = (metrics.widthPixels / density).toInt().coerceAtLeast(320)
            val adaptiveSize = AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, adWidthDp)
            AdView(context).apply {
                setAdSize(adaptiveSize)
                this.adUnitId = adUnitId
                loadAd(AdRequest.Builder().build())
            }
        }.onFailure { err ->
            Log.w("AdMobAdaptiveBanner", "Banner unavailable on this device: ${err.message}")
        }.getOrNull()
    }

    if (adView == null) return

    DisposableEffect(lifecycleOwner, adView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> runCatching { adView.resume() }
                Lifecycle.Event.ON_PAUSE -> runCatching { adView.pause() }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { adView.destroy() }
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("admob_adaptive_banner"),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                factory = { adView }
            )
        }
    }
}
