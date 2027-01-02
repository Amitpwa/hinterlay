package com.hinterlay.app.ui.video

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.hinterlay.app.cloud.privatePhoto
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Drag a clip out of the timeline and drop it in the bin over the preview to delete it (no need to scroll to the
 * Delete tool). While a clip is held the bin shows; once the finger lifts the clip out of its lane a small copy of
 * it follows the thumb; dropped on the bin it is fed into a shredder, torn into strips and then bits, and eaten.
 * All positions are root (window) pixels.
 */
class ClipBinState {
    /** The clip being held, or null. */
    var clipId by mutableStateOf<Long?>(null)
    /** Its first thumbnail, for the copy under the thumb and the shredder. */
    var thumb by mutableStateOf<Bitmap?>(null)
    var finger by mutableStateOf(Offset.Zero)
    /** True once the clip is pulled up out of its lane (the copy follows the thumb, the lane stops reordering). */
    var lifted by mutableStateOf(false)
    var binCentre by mutableStateOf(Offset.Zero)
    var binRadius by mutableStateOf(0f)
    /** A shred in progress (its own copy, so the clip can already be gone from the project). */
    var shred by mutableStateOf<Shred?>(null)

    val over: Boolean get() = clipId != null && lifted && binRadius > 0f && (finger - binCentre).getDistance() < binRadius * 1.7f

    fun begin(id: Long, bmp: Bitmap?, at: Offset) { clipId = id; thumb = bmp; finger = at; lifted = false }
    fun end() { clipId = null; lifted = false }

    class Shred(val bmp: Bitmap?, val from: Offset, val to: Offset, val seed: Int = Random.nextInt())
}

val LocalClipBin = compositionLocalOf<ClipBinState?> { null }

/** The red bin, bottom-centre of the preview; shown while a clip is held. Lid opens when the clip is over it. */
@Composable
fun DeleteBin(state: ClipBinState, modifier: Modifier = Modifier) {
    val showing = state.clipId != null || state.shred != null
    val appear by animateFloatAsState(if (showing) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 500f), label = "bin")
    val over = state.over
    val grow by animateFloatAsState(if (over) 1.3f else 1f, spring(dampingRatio = 0.45f, stiffness = 600f), label = "binGrow")
    val lid by animateFloatAsState(if (over) -28f else 0f, spring(dampingRatio = 0.5f), label = "lid")
    if (appear <= 0.01f) return
    val red = MaterialTheme.colorScheme.error
    Box(
        modifier
            .size(60.dp)
            .onGloballyPositioned { c ->
                val p = c.positionInRoot()
                state.binCentre = Offset(p.x + c.size.width / 2f, p.y + c.size.height / 2f)
                state.binRadius = c.size.width / 2f
            }
            .graphicsLayer { scaleX = appear * grow; scaleY = appear * grow; alpha = appear.coerceIn(0f, 1f) }
            .clip(CircleShape)
            .background(red.copy(alpha = if (over) 1f else 0.85f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Outlined.Delete, "Drop here to delete the clip", Modifier.size(28.dp).graphicsLayer { rotationZ = lid }, tint = Color.White)
    }
}

/**
 * Drawn over the whole editor: the clip copy under the thumb while it is lifted, and the shredder animation.
 * [onShredDone] clears the state once the bits are eaten.
 */
@Composable
fun ClipBinOverlay(state: ClipBinState) {
    val density = LocalDensity.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
        // The copy under the thumb.
        val bmp = state.thumb
        if (state.clipId != null && state.lifted && bmp != null && state.shred == null) {
            val over = state.over
            val scale by animateFloatAsState(if (over) 0.7f else 1f, spring(dampingRatio = 0.55f), label = "ghost")
            val w = with(density) { 96.dp.toPx() }
            val h = w * 9f / 16f
            androidx.compose.foundation.Image(
                bmp.asImageBitmap(), null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier
                    .offsetPx(state.finger - origin - Offset(w / 2f, h * 1.2f))
                    .size(with(density) { w.toDp() }, with(density) { h.toDp() })
                    .graphicsLayer { scaleX = scale; scaleY = scale; rotationZ = if (over) -6f else 3f; shadowElevation = 0f }
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                    .privatePhoto(),
            )
        }
        state.shred?.let { s -> Shredder(s, origin) { state.shred = null } }
    }
}

private fun Modifier.offsetPx(p: Offset) = this.offset { IntOffset(p.x.roundToInt(), p.y.roundToInt()) }

private const val STRIPS = 9
private const val SHRED_MS = 1100

/** Fly to the bin, get cut into strips that slide into its mouth, then bits that spin in and vanish. */
@Composable
private fun Shredder(s: ClipBinState.Shred, origin: Offset, onDone: () -> Unit) {
    val density = LocalDensity.current
    val t = remember(s) { Animatable(0f) }
    LaunchedEffect(s) { t.animateTo(1f, tween(SHRED_MS, easing = LinearEasing)); onDone() }
    val img = remember(s) { s.bmp?.asImageBitmap() }
    // Bits: colours sampled from the clip picture, each with its own spin and drift.
    val bits = remember(s) {
        val rnd = Random(s.seed)
        val b = s.bmp
        List(70) {
            val u = rnd.nextFloat(); val v = rnd.nextFloat()
            val c = if (b != null && !b.isRecycled) Color(b.getPixel((u * (b.width - 1)).toInt(), (v * (b.height - 1)).toInt())) else Color.Gray
            Bit(u, v, c, angle = (rnd.nextFloat() * 2f * PI).toFloat(), reach = 0.6f + rnd.nextFloat() * 0.9f, spin = rnd.nextFloat() * 720f - 360f, delay = rnd.nextFloat() * 0.25f)
        }
    }
    val fb = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(s) { fb.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM) }
    Canvas(Modifier.fillMaxSize().privatePhoto()) {
        val p = t.value
        val to = s.to - origin
        val from = s.from - origin
        val w0 = 96.dp.toPx(); val h0 = w0 * 9f / 16f
        val binR = 30.dp.toPx() * 1.3f
        val mouthY = to.y - binR * 0.35f
        // 1) 0 - 0.28: fly from the thumb to just above the bin, shrinking to the bin's width.
        val fly = FastOutSlowInEasing.transform((p / 0.28f).coerceIn(0f, 1f))
        val w = w0 + (binR * 1.7f - w0) * fly
        val h = w * 9f / 16f
        val top = Offset(from.x + (to.x - from.x) * fly - w / 2f, (from.y - h0 * 1.2f) + (mouthY - h - (from.y - h0 * 1.2f)) * fly)
        // 2) 0.28 - 0.72: strips slide down into the mouth one after another (the shredder teeth), with a shake.
        val feed = ((p - 0.28f) / 0.44f).coerceIn(0f, 1f)
        val shake = if (feed in 0.01f..0.99f) sin(p * 90f) * 1.5.dp.toPx() else 0f
        if (img != null && feed < 1f) clipRect(bottom = mouthY) {
            val sw = w / STRIPS
            val spread = 0.6.dp.toPx()
            for (i in 0 until STRIPS) {
                val d = ((feed * 1.6f - i * 0.6f / STRIPS)).coerceIn(0f, 1f)
                val dy = d * (h + 8.dp.toPx())
                val srcW = img.width / STRIPS
                val tilt = if (d > 0f) (if (i % 2 == 0) 4f else -4f) * d else 0f
                withTransform({
                    translate(top.x + i * sw + shake + (if (d > 0f) (i - STRIPS / 2f) * spread * d else 0f), top.y + dy)
                    rotate(tilt, pivot = Offset(sw / 2f, h))
                }) {
                    drawImage(img, srcOffset = IntOffset(i * srcW, 0), srcSize = IntSize(srcW, img.height),
                        dstOffset = IntOffset.Zero, dstSize = IntSize(sw.roundToInt() - 1, h.roundToInt()))
                }
            }
        }
        // 3) 0.5 - 1: bits pop out of the mouth, swirl and fall back in, shrinking to nothing.
        val chew = ((p - 0.5f) / 0.5f).coerceIn(0f, 1f)
        if (chew > 0f) for (b in bits) {
            val q = ((chew - b.delay) / (1f - b.delay)).coerceIn(0f, 1f)
            if (q <= 0f || q >= 1f) continue
            val up = sin(q * PI).toFloat() * binR * b.reach
            val a = b.angle + q * 3f
            val x = to.x + cos(a) * binR * 0.7f * (1f - q) + (b.u - 0.5f) * binR * (1f - q)
            val y = mouthY - up + q * binR * 0.6f
            val sz = 5.dp.toPx() * (1f - q * q)
            rotate(b.spin * q, pivot = Offset(x, y)) {
                drawRect(b.color.copy(alpha = 1f - q * 0.6f), topLeft = Offset(x - sz / 2f, y - sz / 2f), size = Size(sz, sz * 0.55f))
            }
        }
    }
}

private class Bit(val u: Float, val v: Float, val color: Color, val angle: Float, val reach: Float, val spin: Float, val delay: Float)
