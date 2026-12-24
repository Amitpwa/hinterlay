package com.hinterlay.app.ads

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.nativead.MediaView
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdView

/** Colours the ad is drawn with, taken from the app theme so it looks like part of Hinterlay. */
class AdColors(val ink: Int, val paper: Int, val muted: Int, val line: Int)

@Composable
fun rememberAdColors(): AdColors {
    val c = MaterialTheme.colorScheme
    return AdColors(c.onSurface.toArgb(), c.surfaceContainerLow.toArgb(), c.onSurfaceVariant.toArgb(), c.outlineVariant.toArgb())
}

/**
 * A native ad drawn in the app's own black-and-white style (hairline card, ink button, "Ad" badge),
 * loaded with photography keywords so it fits the screen around it. Shows nothing until an ad
 * arrives, and nothing at all for ad-free users or before consent.
 */
@Composable
fun NativeAdCard(modifier: Modifier = Modifier, showMedia: Boolean = true, placement: String? = null) {
    val allowed by AdsManager.canRequestAds.collectAsState()
    val adFree by com.hinterlay.app.data.AdFree.sessionActive.collectAsState()
    if (!allowed || adFree) return
    var ad by remember { mutableStateOf<NativeAd?>(null) }
    DisposableEffect(placement) {
        var alive = true
        if (placement != null) {
            // A list card: AdsManager keeps the ad for this spot, so scrolling away and back reuses it.
            AdsManager.nativeFor(placement) { loaded -> if (alive) ad = loaded }
            onDispose { alive = false }
        } else {
            AdsManager.loadNative { loaded -> if (alive) ad = loaded else loaded?.destroy() }
            onDispose { alive = false; ad?.destroy() }
        }
    }
    ad?.let { ThemedNativeAd(it, modifier, showMedia) }
}

/** Renders an already-loaded [ad] (the caller owns it) in the themed layout. */
@Composable
fun ThemedNativeAd(ad: NativeAd, modifier: Modifier = Modifier, showMedia: Boolean = true, mediaHeightDp: Int = 170) {
    val colors = rememberAdColors()
    AndroidView(
        factory = { ctx -> buildAdView(ctx, colors, showMedia, mediaHeightDp) },
        update = { view -> bind(view, ad) },
        modifier = modifier.fillMaxWidth(),
    )
}

private fun Context.dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)
private fun Context.px(v: Int) = dp(v.toFloat()).toInt()

private fun buildAdView(ctx: Context, c: AdColors, showMedia: Boolean, mediaHeightDp: Int = 170): NativeAdView {
    val root = NativeAdView(ctx)
    val card = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(ctx.px(14), ctx.px(14), ctx.px(14), ctx.px(14))
        background = GradientDrawable().apply {
            cornerRadius = ctx.dp(20f)
            setColor(c.paper)
            setStroke(ctx.px(1), c.line)
        }
    }
    // Header: icon, headline + advertiser, and the "Ad" badge.
    val header = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    val icon = ImageView(ctx).apply {
        layoutParams = LinearLayout.LayoutParams(ctx.px(40), ctx.px(40)).apply { marginEnd = ctx.px(10) }
        scaleType = ImageView.ScaleType.CENTER_CROP
        clipToOutline = true
        background = GradientDrawable().apply { cornerRadius = ctx.dp(10f); setColor(c.line) }
    }
    val texts = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
    }
    val headline = TextView(ctx).apply {
        setTextColor(c.ink); setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f); typeface = Typeface.DEFAULT_BOLD
        maxLines = 1; ellipsize = TextUtils.TruncateAt.END
    }
    val advertiser = TextView(ctx).apply {
        setTextColor(c.muted); setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f); maxLines = 1; ellipsize = TextUtils.TruncateAt.END
    }
    texts.addView(headline); texts.addView(advertiser)
    val badge = TextView(ctx).apply {
        text = "Ad"
        setTextColor(c.paper); setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f); typeface = Typeface.DEFAULT_BOLD
        setPadding(ctx.px(7), ctx.px(2), ctx.px(7), ctx.px(2))
        background = GradientDrawable().apply { cornerRadius = ctx.dp(8f); setColor(c.ink) }
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = ctx.px(8); marginEnd = ctx.px(22) }
    }
    header.addView(icon); header.addView(texts); header.addView(badge)
    card.addView(header)

    val media = MediaView(ctx).apply {
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ctx.px(mediaHeightDp)).apply { topMargin = ctx.px(12) }
        clipToOutline = true
        background = GradientDrawable().apply { cornerRadius = ctx.dp(14f); setColor(c.line) }
        visibility = if (showMedia) View.VISIBLE else View.GONE
    }
    card.addView(media)

    val body = TextView(ctx).apply {
        setTextColor(c.muted); setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f); maxLines = 2; ellipsize = TextUtils.TruncateAt.END
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = ctx.px(10) }
    }
    card.addView(body)

    val cta = TextView(ctx).apply {
        setTextColor(c.paper); setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f); typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setPadding(0, ctx.px(11), 0, ctx.px(11))
        background = GradientDrawable().apply { cornerRadius = ctx.dp(24f); setColor(c.ink) }
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = ctx.px(12) }
    }
    card.addView(cta)

    root.addView(card, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    root.headlineView = headline
    root.advertiserView = advertiser
    root.iconView = icon
    root.mediaView = if (showMedia) media else null
    root.bodyView = body
    root.callToActionView = cta
    return root
}

private fun bind(root: NativeAdView, ad: NativeAd) {
    (root.headlineView as TextView).text = ad.headline
    (root.advertiserView as TextView).apply {
        text = ad.advertiser ?: ad.store ?: "Sponsored"
    }
    (root.iconView as ImageView).apply {
        val d = ad.icon?.drawable
        setImageDrawable(d); visibility = if (d == null) View.GONE else View.VISIBLE
    }
    root.mediaView?.mediaContent = ad.mediaContent
    (root.bodyView as TextView).apply { text = ad.body; visibility = if (ad.body.isNullOrBlank()) View.GONE else View.VISIBLE }
    (root.callToActionView as TextView).apply {
        text = ad.callToAction ?: "Open"; visibility = if (ad.callToAction.isNullOrBlank()) View.GONE else View.VISIBLE
    }
    root.setNativeAd(ad)
}
