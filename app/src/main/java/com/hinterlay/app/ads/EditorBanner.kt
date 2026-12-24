package com.hinterlay.app.ads

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError

/**
 * A slim banner for the editors: full width, as tall as an anchored adaptive banner (~50-60 dp), placed in its own
 * strip under the top bar so it never covers the picture or a control and nothing can be skipped or closed.
 *
 * The strip keeps its height from the start (so the editor doesn't jump under the finger when the ad arrives) and
 * only folds away if no ad can be had. Hidden while the keyboard is up (typing needs the room), for ad-free users
 * (lifetime supporters, an ad-free hour) and before consent.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditorBanner(modifier: Modifier = Modifier) {
    val allowed by AdsManager.canRequestAds.collectAsState()
    val adFree by com.hinterlay.app.data.AdFree.sessionActive.collectAsState()
    if (!allowed || adFree || AdConfig.BANNER_ID.isBlank()) return
    if (WindowInsets.isImeVisible) return
    val context = LocalContext.current
    val widthDp = LocalConfiguration.current.screenWidthDp
    val size = remember(widthDp) { AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, widthDp) }
    var failed by remember { mutableStateOf(false) }
    if (failed) return
    val adView = remember(size) {
        AdView(context).apply {
            setAdSize(size)
            adUnitId = AdConfig.BANNER_ID
            adListener = object : AdListener() {
                override fun onAdFailedToLoad(error: LoadAdError) {
                    android.util.Log.d("EditorBanner", "no banner: ${error.code} ${error.message}")
                    failed = true
                }
            }
            // Collapsible, opening downwards from the strip under the top bar: larger once per editor visit,
            // then the same slim strip after one tap. Pays more than a plain banner.
            loadAd(AdConfig.request(collapsible = "top"))
        }
    }
    DisposableEffect(adView) {
        adView.resume()
        onDispose { adView.destroy() }
    }
    Box(modifier.fillMaxWidth().height(size.height.dp), contentAlignment = Alignment.Center) {
        AndroidView(factory = { adView })
    }
}
