package com.hinterlay.app.ads

import android.app.Activity
import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdLoader
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdOptions
import com.hinterlay.app.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min

object AdConfig {
    val BANNER_ID: String = BuildConfig.AD_BANNER_ID
    val INTERSTITIAL_ID: String = BuildConfig.AD_INTERSTITIAL_ID
    val NATIVE_ID: String = BuildConfig.AD_NATIVE_ID

    /** How long the full-screen native export ad stays (the fallback when no interstitial is ready). */
    const val EXPORT_AD_SECONDS = 10

    /**
     * After one full-screen export ad, further exports within this window get only the small native
     * card. Short enough for revenue, long enough that quick re-exports are not punished.
     */
    const val EXPORT_AD_MIN_GAP_MS = 90_000L

    /**
     * Words describing what the app is about. AdMob uses them as hints, so the ads lean towards
     * photography, design and creative apps instead of random ones.
     */
    val KEYWORDS = listOf("photo editor", "photography", "camera", "graphic design", "fonts", "instagram stories", "creative apps")

    fun request(): AdRequest = AdRequest.Builder().apply {
        KEYWORDS.forEach { addKeyword(it) }
        setContentUrl("https://play.google.com/store/apps/details?id=com.hinterlay.app")
    }.build()

    /**
     * Minimum gap between "start editing" interstitials. Google discourages showing
     * interstitials after every user action; a cap keeps the app policy-friendly.
     */
    const val INTERSTITIAL_MIN_INTERVAL_MS = 90_000L
}

/**
 * Loads and shows full-screen ads. Rules this class follows:
 *  - Nothing is requested before consent allows it (UMP canRequestAds).
 *  - Ads are only shown at natural breaks the user triggered (picking a photo, tapping Export).
 *  - If an ad is not available, the user is never blocked: the action simply continues.
 */
object AdsManager {
    private const val TAG = "AdsManager"

    private val initStarted = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var appContext: Context

    private val _canRequestAds = MutableStateFlow(false)
    val canRequestAds: StateFlow<Boolean> = _canRequestAds.asStateFlow()

    private var interstitial: InterstitialAd? = null
    private val _interstitialReady = MutableStateFlow(false)
    val interstitialReady: StateFlow<Boolean> = _interstitialReady.asStateFlow()
    private var interstitialLoading = false
    private var interstitialRetries = 0
    private var lastInterstitialShownAt = 0L

    // A themed native ad kept ready for the export screen, so the short ad can show the moment Export is tapped.
    private var exportNative: NativeAd? = null
    private var exportNativeLoading = false
    private var exportNativeRetries = 0
    private var lastExportAdAt = 0L

    fun initializeIfAllowed(context: Context, consent: ConsentManager) {
        if (BuildConfig.CAPTURE) return // capture build for screen recordings: the ads SDK never starts
        if (!consent.canRequestAds) return
        if (!initStarted.compareAndSet(false, true)) return
        appContext = context.applicationContext
        scope.launch {
            // Owner's own phones: real ad units, but they receive "Test Ad" creatives, so tapping can never count as invalid traffic.
            val testIds = com.hinterlay.app.BuildConfig.ADMOB_TEST_DEVICE_IDS.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            if (testIds.isNotEmpty()) {
                MobileAds.setRequestConfiguration(
                    com.google.android.gms.ads.RequestConfiguration.Builder().setTestDeviceIds(testIds).build()
                )
            }
            withContext(Dispatchers.IO) { MobileAds.initialize(appContext) }
            _canRequestAds.value = true
            loadInterstitial()
            loadExportNative()
        }
    }

    private fun backoff(retries: Int): Long = min(60_000L, 5_000L shl min(retries, 4))

    private fun loadInterstitial() {
        if (!_canRequestAds.value || interstitial != null || interstitialLoading) return
        interstitialLoading = true
        InterstitialAd.load(appContext, AdConfig.INTERSTITIAL_ID, AdConfig.request(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    interstitialLoading = false
                    interstitialRetries = 0
                    interstitial = ad
                    _interstitialReady.value = true
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    interstitialLoading = false
                    Log.w(TAG, "Interstitial failed: ${error.message}")
                    scope.launch { delay(backoff(interstitialRetries++)); loadInterstitial() }
                }
            })
    }

    /** Loads one native ad (the caller destroys it). [onLoaded] gets null when none was filled. */
    fun loadNative(onLoaded: (NativeAd?) -> Unit) {
        if (!_canRequestAds.value || AdConfig.NATIVE_ID.isBlank() || com.hinterlay.app.data.AdFree.active()) {
            onLoaded(null); return
        }
        var delivered = false
        AdLoader.Builder(appContext, AdConfig.NATIVE_ID)
            .forNativeAd { ad -> delivered = true; onLoaded(ad) }
            .withAdListener(object : AdListener() {
                override fun onAdFailedToLoad(error: LoadAdError) {
                    Log.w(TAG, "Native failed: ${error.message}")
                    if (!delivered) onLoaded(null)
                }
            })
            .withNativeAdOptions(
                NativeAdOptions.Builder()
                    .setAdChoicesPlacement(NativeAdOptions.ADCHOICES_TOP_RIGHT)
                    .setMediaAspectRatio(com.google.android.gms.ads.nativead.NativeAdOptions.NATIVE_MEDIA_ASPECT_RATIO_LANDSCAPE)
                    .build(),
            )
            .build()
            .loadAd(AdConfig.request())
    }

    private fun loadExportNative() {
        if (!_canRequestAds.value || exportNative != null || exportNativeLoading || AdConfig.NATIVE_ID.isBlank()) return
        exportNativeLoading = true
        loadNative { ad ->
            exportNativeLoading = false
            Log.d(TAG, "Export native preloaded: ${ad != null}")
            if (ad != null) { exportNative = ad; exportNativeRetries = 0 }
            else scope.launch { delay(backoff(exportNativeRetries++)); loadExportNative() }
        }
    }

    /**
     * The ad for this export, or null when none should show: ad-free, nothing loaded yet, or an
     * export ad was already shown in the last few minutes. The caller owns (and destroys) it.
     */
    fun takeExportAd(): NativeAd? {
        if (com.hinterlay.app.data.AdFree.active()) return null
        val now = SystemClock.elapsedRealtime()
        if (lastExportAdAt != 0L && now - lastExportAdAt < AdConfig.EXPORT_AD_MIN_GAP_MS) { Log.d(TAG, "Export ad skipped: shown recently"); return null }
        val ad = exportNative ?: run { Log.d(TAG, "Export ad not ready (loading=$exportNativeLoading)"); loadExportNative(); return null }
        exportNative = null
        lastExportAdAt = now
        loadExportNative()
        return ad
    }

    /**
     * Full-screen interstitial on export (the best-paying format; image ads close after a few seconds,
     * video ads become skippable after about 5). Respects the export cap. Returns false if nothing
     * showed, so the caller falls back to the full-screen native ad.
     */
    fun showExportInterstitial(activity: Activity, onClosed: () -> Unit): Boolean {
        if (!exportAdAllowed()) return false
        val ad = interstitial ?: run { loadInterstitial(); return false }
        interstitial = null
        _interstitialReady.value = false
        lastExportAdAt = SystemClock.elapsedRealtime()
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() { loadInterstitial(); onClosed() }
            override fun onAdFailedToShowFullScreenContent(error: AdError) { loadInterstitial(); onClosed() }
        }
        ad.show(activity)
        Log.d(TAG, "Export interstitial shown")
        return true
    }

    /** True when an export ad may show now (not ad-free, not shown in the last few minutes). */
    fun exportAdAllowed(): Boolean {
        if (com.hinterlay.app.data.AdFree.active() || !_canRequestAds.value) return false
        val now = SystemClock.elapsedRealtime()
        return lastExportAdAt == 0L || now - lastExportAdAt >= AdConfig.EXPORT_AD_MIN_GAP_MS
    }

    /** Counts a just-in-time export ad (loaded on the spot because none was ready) towards the cap. */
    fun markExportAdShown() { lastExportAdAt = SystemClock.elapsedRealtime() }

    /** Interstitial shown when an editing session starts. Returns false if nothing was shown. */
    fun showStartInterstitial(activity: Activity, onClosed: () -> Unit = {}): Boolean {
        if (com.hinterlay.app.data.AdFree.active()) return false
        val ad = interstitial ?: return false
        val now = SystemClock.elapsedRealtime()
        if (lastInterstitialShownAt != 0L && now - lastInterstitialShownAt < AdConfig.INTERSTITIAL_MIN_INTERVAL_MS) {
            return false
        }
        interstitial = null
        _interstitialReady.value = false
        lastInterstitialShownAt = now
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                loadInterstitial(); onClosed()
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                loadInterstitial(); onClosed()
            }
        }
        ad.show(activity)
        return true
    }
}
