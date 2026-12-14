package com.hinterlay.app.ui.video

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.runtime.State
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.hinterlay.app.editor.TextLayer
import com.hinterlay.app.ui.theme.pressScale
import com.hinterlay.app.video.Easing
import com.hinterlay.app.video.PathShape
import com.hinterlay.app.video.TextAnim
import com.hinterlay.app.video.Transition
import com.hinterlay.app.video.TransitionPainter
import com.hinterlay.app.video.VideoRatio
import com.hinterlay.app.video.VideoText
import android.graphics.Canvas as NativeCanvas

/*
 * Picture tiles for the video editor's options. Every icon is drawn by the real code where it can be: the
 * transition tiles run the same TransitionPainter as the export, the in / out tiles run the text's real
 * enter / exit maths, the easing tiles plot the real curve. So an icon shows exactly what the option does.
 */

/** A horizontal row of option tiles. */
@Composable
fun TileRow(content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

/** Looping 0..1 used by all animated icons: rest, play, hold, so each loop reads clearly. */
@Composable
fun rememberIconClock(): State<Float> {
    val inf = rememberInfiniteTransition(label = "icons")
    return inf.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart), label = "icon-clock")
}

/** 0 for the first 15%, 0..1 over the next 60%, then held at 1. */
fun loopProgress(clock: Float) = ((clock - 0.15f) / 0.6f).coerceIn(0f, 1f)

@Composable
fun OptionTile(label: String, selected: Boolean, onClick: () -> Unit, enabled: Boolean = true, art: DrawScope.() -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    val src = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier.width(68.dp).pressScale(src).clip(shape)
            .clickable(interactionSource = src, indication = null, enabled = enabled, onClick = onClick)
            .then(if (enabled) Modifier else Modifier.background(Color.Transparent)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Disabled tiles still show their picture (dimmed), so every option can be understood before use.
        Canvas(
            Modifier.width(68.dp).height(56.dp).clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .border(if (selected) 2.dp else 1.dp, if (selected) ink else MaterialTheme.colorScheme.outlineVariant, shape)
                .alpha(if (enabled) 1f else 0.4f),
        ) { art() }
        Text(
            label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            color = if (enabled) ink else ink.copy(alpha = 0.38f),
            modifier = Modifier.padding(top = 4.dp).fillMaxWidth(),
        )
    }
}

// ---- Transitions ---------------------------------------------------------------------------------------

/** Two little "shots", A (dark) and B (light), that every transition tile blends between. */
private class TransitionArt(val w: Int, val h: Int) {
    val a: Bitmap = shot(0xFF2B2B2B.toInt(), 0xFFF2F2F2.toInt(), "A")
    val b: Bitmap = shot(0xFFE4E4E4.toInt(), 0xFF141414.toInt(), "B")
    private fun shot(bg: Int, fg: Int, letter: String): Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { bmp ->
        val c = NativeCanvas(bmp); c.drawColor(bg)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fg; textSize = h * 0.5f; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }
        // A little person: head + shoulders, so it reads as a video frame, plus the letter.
        c.drawCircle(w * 0.72f, h * 0.42f, h * 0.13f, p)
        c.drawRoundRect(w * 0.56f, h * 0.6f, w * 0.88f, h * 1.1f, h * 0.15f, h * 0.15f, p)
        c.drawText(letter, w * 0.3f, h * 0.68f, p)
    }
}

@Composable
fun TransitionTile(t: Transition, selected: Boolean, clock: State<Float>, onClick: () -> Unit) {
    val art = remember { TransitionArt(136, 112) }
    val frame = remember { Bitmap.createBitmap(art.w, art.h, Bitmap.Config.ARGB_8888) }
    OptionTile(t.label, selected, onClick) {
        val p = loopProgress(clock.value)
        val c = NativeCanvas(frame)
        if (t == Transition.NONE) c.drawBitmap(if (p < 0.5f) art.a else art.b, 0f, 0f, null)
        else TransitionPainter.draw(c, art.a, art.b, t, p)
        drawImage(frame.asImageBitmap(), dstSize = IntSize(size.width.toInt(), size.height.toInt()))
    }
}

// ---- Text in / out -------------------------------------------------------------------------------------

private val sampleStyle = TextLayer(id = 0, text = "Hey", x = 0.5f, y = 0.5f, sizeRel = 0.4f)

/** The real enter ([leaving] = false) or exit motion of [anim], sampled at loop progress [p]. */
private fun animSample(anim: TextAnim, leaving: Boolean, p: Float): TextLayer? {
    val t = VideoText(0, sampleStyle, 0, 1000, enter = if (leaving) TextAnim.NONE else anim, exit = if (leaving) anim else TextAnim.NONE, enterMs = 600, exitMs = 600)
    val time = if (leaving) (400 + p * 599).toLong() else (p * 600).toLong().coerceAtMost(999)
    return t.layerAt(time)
}

@Composable
fun TextAnimTile(anim: TextAnim, leaving: Boolean, selected: Boolean, clock: State<Float>, onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER } }
    OptionTile(anim.label, selected, onClick) {
        val p = loopProgress(clock.value)
        val l = animSample(anim, leaving, p) ?: return@OptionTile
        val base = size.height * 0.36f
        paint.color = ink.toArgb()
        paint.alpha = (l.opacity * 255).toInt().coerceIn(0, 255)
        paint.textSize = base * (l.sizeRel / sampleStyle.sizeRel)
        // Bend: draw the word on a little arc, like the real curved text.
        val bend = if (l.curve != null) (l.curve!![3] / -0.3f) else 0f
        drawIntoCanvas { cv ->
            val n = cv.nativeCanvas
            n.save()
            n.translate(size.width * l.x, size.height * l.y + base * 0.35f)
            n.rotate(l.rotation)
            if (kotlin.math.abs(bend) > 0.02f) {
                val w = paint.measureText(l.text) * 1.1f
                val path = android.graphics.Path().apply { moveTo(-w / 2, 0f); quadTo(0f, -bend * base * 0.9f, w / 2, 0f) }
                n.drawTextOnPath(l.text, path, 0f, 0f, paint)
            } else n.drawText(l.text, 0f, 0f, paint)
            n.restore()
        }
    }
}

// ---- Easing --------------------------------------------------------------------------------------------

@Composable
fun EasingTile(e: Easing, selected: Boolean, enabled: Boolean, clock: State<Float>, onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    val faint = MaterialTheme.colorScheme.outlineVariant
    OptionTile(e.label, selected, onClick, enabled) {
        val pad = 10.dp.toPx()
        val w = size.width - pad * 2; val h = size.height - pad * 2
        // Room above and below for overshoot / elastic.
        fun y(v: Float) = pad + h * (1f - (v + 0.25f) / 1.5f)
        drawLine(faint, Offset(pad, y(0f)), Offset(pad + w, y(0f)), 1f)
        drawLine(faint, Offset(pad, y(1f)), Offset(pad + w, y(1f)), 1f)
        val path = Path()
        for (i in 0..40) { val x = i / 40f; val px = pad + w * x; val py = y(e.apply(x)); if (i == 0) path.moveTo(px, py) else path.lineTo(px, py) }
        drawPath(path, ink, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        val p = loopProgress(clock.value)
        drawCircle(ink, 3.5.dp.toPx(), Offset(pad + w * p, y(e.apply(p))))
    }
}

// ---- Path, bend, ratio ---------------------------------------------------------------------------------

@Composable
fun PathTile(s: PathShape, selected: Boolean, clock: State<Float>, onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    OptionTile(s.label, selected, onClick) {
        val pts = listOf(Offset(0.15f, 0.75f), Offset(0.5f, 0.25f), Offset(0.85f, 0.7f)).map { Offset(it.x * size.width, it.y * size.height) }
        val path = Path().apply {
            moveTo(pts[0].x, pts[0].y)
            if (s == PathShape.STRAIGHT) { lineTo(pts[1].x, pts[1].y); lineTo(pts[2].x, pts[2].y) }
            else { quadraticTo(pts[0].x + (pts[1].x - pts[0].x) * 0.1f, pts[1].y, pts[1].x, pts[1].y); quadraticTo(pts[2].x - (pts[2].x - pts[1].x) * 0.1f, pts[1].y, pts[2].x, pts[2].y) }
        }
        drawPath(path, ink.copy(alpha = 0.55f), style = Stroke(1.5.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6f, 5f))))
        pts.forEach { drawCircle(ink, 2.5.dp.toPx(), it) }
        val m = androidx.compose.ui.graphics.PathMeasure().apply { setPath(path, false) }
        drawCircle(ink, 5.dp.toPx(), m.getPosition(m.length * loopProgress(clock.value)))
    }
}

@Composable
fun BendTile(label: String, bend: Float, selected: Boolean, onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER } }
    OptionTile(label, selected, onClick) {
        paint.color = ink.toArgb(); paint.textSize = size.height * 0.3f
        drawIntoCanvas { cv ->
            val n = cv.nativeCanvas
            val w = size.width * 0.8f
            val path = android.graphics.Path().apply { moveTo((size.width - w) / 2, size.height * 0.62f); quadTo(size.width / 2, size.height * 0.62f - bend * size.height * 0.5f, (size.width + w) / 2, size.height * 0.62f) }
            n.drawTextOnPath("Hello", path, 0f, 0f, paint)
        }
    }
}

@Composable
fun RatioTile(r: VideoRatio, selected: Boolean, onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    OptionTile(r.label, selected, onClick) {
        val maxW = size.width * 0.6f; val maxH = size.height * 0.7f
        val s = minOf(maxW / r.w, maxH / r.h)
        val w = r.w * s; val h = r.h * s
        drawRoundRect(ink, Offset((size.width - w) / 2, (size.height - h) / 2), androidx.compose.ui.geometry.Size(w, h), androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()), style = Stroke(2.dp.toPx()))
    }
}
