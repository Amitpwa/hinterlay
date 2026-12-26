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
    val REWARDED_ID: String = BuildConfig.AD_REWARDED_ID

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

    /**
     * [collapsible] = "top" or "bottom" asks for a collapsible banner: it opens larger once, anchored at
     * that edge, and folds to a normal banner with one tap. Only for the first load of a banner view.
     */
    fun request(collapsible: String? = null): AdRequest = AdRequest.Builder().apply {
        KEYWORDS.forEach { addKeyword(it) }
        setContentUrl("https://play.google.com/store/apps/details?id=com.hinterlay.app")
        if (collapsible != null) {
            addNetworkExtrasBundle(com.google.ads.mediation.admob.AdMobAdapter::class.java,
                android.os.Bundle().apply { putString("collapsible", collapsible) })
        }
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
            // Export ads are fetched only once an editor is open (warmUpExportAds): most visits never
            // export, and an ad fetched at launch then thrown away counts against the app's show rate.
            if (exportWanted) warmUpExportAds()
        }
    }

    private var exportWanted = false

    /**
     * Called when a photo or video editor opens: fetches the export interstitial and the export native
     * ad so they are ready by the time Export is tapped (editing takes far longer than loading).
     * Safe to call often; does nothing for ad-free users or while ads may not be requested yet.
     */
    fun warmUpExportAds() {
        exportWanted = true
        if (!_canRequestAds.value || com.hinterlay.app.data.AdFree.active()) return
        loadInterstitial()
        loadExportNative()
    }

    // Native ads already shown in a list card, kept by placement so a card that scrolls out of a lazy
    // list and back in shows the same ad instead of fetching (and wasting) a new one each time.
    private class Placed(val ad: NativeAd, val loadedAt: Long)
    private val placed = HashMap<String, Placed>()

    /**
     * The ad for list placement [key]: the kept one while it is still fresh, otherwise a new one.
     * Native ads may be shown for up to an hour after loading (AdMob guidance).
     */
    fun nativeFor(key: String, onLoaded: (NativeAd?) -> Unit) {
        val now = SystemClock.elapsedRealtime()
        val kept = placed[key]
        if (kept != null) {
            if (keepPlacedAd(now - kept.loadedAt)) { onLoaded(kept.ad); return }
            placed.remove(key); kept.ad.destroy()
        }
        loadNative { ad ->
            if (ad != null) placed[key] = Placed(ad, SystemClock.elapsedRealtime())
            onLoaded(ad)
        }
    }

    /** Whether a list ad that has been on show for [ageMs] is still reused rather than replaced. */
    private fun keepPlacedAd(ageMs: Long): Boolean {
        // Keep one ad per spot for half an hour: well inside AdMob's one-hour limit, long enough that
        // scrolling back and forth never refetches, short enough that a long visit sees a new ad.
        return ageMs < 30L * 60 * 1000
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

    // ---- Rewarded (opt-in only: the person taps "Watch a short ad" and gets something for it) ----
    private var rewarded: com.google.android.gms.ads.rewarded.RewardedAd? = null
    private var rewardedLoading = false
    private var rewardedRetries = 0
    private val _rewardedReady = MutableStateFlow(false)
    val rewardedReady: StateFlow<Boolean> = _rewardedReady.asStateFlow()

    /** Fetches a rewarded ad if none is ready. Called when a screen that offers one opens. */
    fun loadRewarded() {
        if (!_canRequestAds.value || rewarded != null || rewardedLoading || AdConfig.REWARDED_ID.isBlank()) return
        rewardedLoading = true
        com.google.android.gms.ads.rewarded.RewardedAd.load(appContext, AdConfig.REWARDED_ID, AdConfig.request(),
            object : com.google.android.gms.ads.rewarded.RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: com.google.android.gms.ads.rewarded.RewardedAd) {
                    rewardedLoading = false; rewardedRetries = 0; rewarded = ad; _rewardedReady.value = true
                }
                override fun onAdFailedToLoad(error: LoadAdError) {
                    rewardedLoading = false
                    Log.w(TAG, "Rewarded failed: ${error.message}")
                    // A few spaced retries (5 s, 10 s, 20 s) so an open "Watch a short ad" button can still light up.
                    if (rewardedRetries < 3) scope.launch { delay(backoff(rewardedRetries++)); loadRewarded() }
                }
            })
    }

    /**
     * Shows the ready rewarded ad. [onReward] runs only if it was watched to the end; [onClosed] always
     * runs (after [onReward]). Returns false when none was ready. A watched rewarded ad also counts as
     * this export's ad, so the export interstitial doesn't follow straight after it.
     */
    fun showRewarded(activity: Activity, onReward: () -> Unit, onClosed: () -> Unit): Boolean {
        val ad = rewarded ?: run { loadRewarded(); return false }
        rewarded = null
        _rewardedReady.value = false
        var earned = false
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                if (earned) { lastExportAdAt = SystemClock.elapsedRealtime(); onReward() }
                loadRewarded(); onClosed()
            }
            override fun onAdFailedToShowFullScreenContent(error: AdError) { loadRewarded(); onClosed() }
        }
        ad.show(activity) { earned = true }
        return true
    }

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
