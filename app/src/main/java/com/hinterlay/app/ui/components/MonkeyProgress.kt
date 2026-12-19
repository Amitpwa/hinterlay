package com.hinterlay.app.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * A progress bar with a little monkey swinging along under it, hand over hand, towards a banana at the end.
 * The further the work gets, the livelier it is: it swings wider and faster, its tail wags harder and it grins
 * more; at the end it grabs the banana and bounces. Drawn in the theme's ink and paper (no colour), so it inverts
 * with dark mode. The fill has a soft light passing along it so the bar feels alive even when progress is slow.
 */
@Composable
fun MonkeyProgress(progress: Float, modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.onSurface
    val paper = MaterialTheme.colorScheme.surfaceContainerLow
    val track = MaterialTheme.colorScheme.outlineVariant
    val p by animateFloatAsState(progress.coerceIn(0f, 1f), spring(stiffness = Spring.StiffnessVeryLow), label = "monkeyP")
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { time = (it - start) / 1e9f }
    }
    Canvas(modifier.fillMaxWidth().height(76.dp)) {
        val u = density
        val barY = 10 * u
        val left = 26 * u
        val end = size.width - 22 * u // the bar stops here; the banana hangs past it
        val right = end - 12 * u
        val x = left + (right - left) * p
        // Track and fill.
        drawRoundRect(track, Offset(0f, barY - 1.5f * u), Size(end, 3 * u), CornerRadius(2 * u))
        drawRoundRect(ink, Offset(0f, barY - 2 * u), Size(x + 2 * u, 4 * u), CornerRadius(2 * u))
        // A soft light gliding along the fill.
        val sweep = ((time * 0.6f) % 1.4f - 0.2f) * (x + 2 * u)
        drawRoundRect(
            Brush.horizontalGradient(listOf(Color.Transparent, paper.copy(alpha = 0.55f), Color.Transparent), sweep - 24 * u, sweep + 24 * u),
            Offset(0f, barY - 2 * u), Size(x + 2 * u, 4 * u), CornerRadius(2 * u),
        )
        val done = p >= 0.995f
        // The banana waits at the end until the monkey gets there.
        if (!done) rotate(sin(time * 2.2f) * 7f, Offset(end, barY)) {
            drawLine(ink, Offset(end, barY), Offset(end + 2 * u, barY + 5 * u), 1.4f * u, StrokeCap.Round) // string
            scale(1.4f, Offset(end + 6 * u, barY + 10 * u)) { banana(Offset(end + 6 * u, barY + 10 * u), u, ink, paper, 25f) }
        }
        val excite = 0.25f + 0.75f * p
        val swing = if (done) 0f else sin(time * 2 * PI.toFloat() * (0.55f + 0.9f * p)) * (8f + 14f * excite)
        val hop = if (done) -abs(sin(time * 7f)) * 6 * u else 0f
        translate(x, barY + hop) {
            rotate(swing, Offset.Zero) { scale(1.3f, Offset.Zero) { monkey(u, ink, paper, time, excite, done) } }
        }
    }
}

private fun DrawScope.monkey(u: Float, ink: Color, paper: Color, t: Float, excite: Float, done: Boolean) {
    val thick = Stroke(3.2f * u, cap = StrokeCap.Round)
    // Gripping arm up to the bar (both arms up when it has the banana).
    drawLine(ink, Offset(0f, 0f), Offset(-1 * u, 13 * u), 3.2f * u, StrokeCap.Round)
    drawCircle(ink, 2.6f * u, Offset(0f, 0f))
    // Tail: a curl that wags harder as it gets excited.
    val wag = sin(t * (4f + 8f * excite)) * (2f + 4f * excite) * u
    val tail = Path().apply {
        moveTo(-4 * u, 29 * u)
        cubicTo(-12 * u, 33 * u, -17 * u + wag, 24 * u, -13 * u + wag, 18 * u)
        cubicTo(-11 * u + wag, 15 * u, -7 * u + wag, 17 * u, -9 * u + wag, 20 * u)
    }
    drawPath(tail, ink, style = Stroke(2.2f * u, cap = StrokeCap.Round))
    // Legs, kicking a little against the swing.
    val kick = sin(t * 5f) * 2 * u * excite
    drawLine(ink, Offset(-1 * u, 31 * u), Offset(-4 * u + kick, 39 * u), 3.2f * u, StrokeCap.Round)
    drawLine(ink, Offset(4 * u, 31 * u), Offset(8 * u - kick, 38 * u), 3.2f * u, StrokeCap.Round)
    drawCircle(ink, 2f * u, Offset(-4 * u + kick, 39.5f * u))
    drawCircle(ink, 2f * u, Offset(8.5f * u - kick, 38.5f * u))
    // Body with a pale belly.
    drawOval(ink, Offset(-5 * u, 15 * u), Size(13 * u, 18 * u))
    drawOval(paper, Offset(-1.5f * u, 19 * u), Size(7 * u, 11 * u))
    // Free arm reaches forward for the next grip (or holds the banana up).
    val reach = Offset(15 * u, (4 + 3 * sin(t * 3f)) * u)
    val hand = if (done) Offset(9 * u, -3 * u) else reach
    val arm = Path().apply { moveTo(5 * u, 18 * u); quadraticTo(13 * u, 15 * u, hand.x, hand.y) }
    drawPath(arm, ink, style = thick)
    drawCircle(ink, 2.4f * u, hand)
    if (done) banana(hand + Offset(1 * u, -5 * u), u, ink, paper, -30f)
    // Head beside the raised arm.
    val head = Offset(5 * u, 10 * u)
    drawCircle(ink, 2.9f * u, head + Offset(-6.6f * u, 0.5f * u)) // ears
    drawCircle(ink, 2.9f * u, head + Offset(6.6f * u, 0.5f * u))
    drawCircle(paper, 1.4f * u, head + Offset(-6.6f * u, 0.5f * u))
    drawCircle(paper, 1.4f * u, head + Offset(6.6f * u, 0.5f * u))
    drawCircle(ink, 7 * u, head)
    // Face mask: two eye patches and a muzzle, like a real monkey's.
    drawCircle(paper, 2.9f * u, head + Offset(-2.2f * u, -0.6f * u))
    drawCircle(paper, 2.9f * u, head + Offset(2.2f * u, -0.6f * u))
    drawOval(paper, head + Offset(-4.4f * u, 0.6f * u), Size(8.8f * u, 6 * u))
    // Eyes blink now and then and grow wider near the end.
    val blink = if ((t % 3.7f) < 0.12f) 0.25f else 1f
    val er = (0.95f + 0.45f * excite) * u
    drawOval(ink, head + Offset(-2.2f * u - er, -0.8f * u - er * blink), Size(2 * er, 2 * er * blink))
    drawOval(ink, head + Offset(2.2f * u - er, -0.8f * u - er * blink), Size(2 * er, 2 * er * blink))
    // Nostrils and a grin that widens with progress; an open laugh at the end.
    drawCircle(ink, 0.45f * u, head + Offset(-0.7f * u, 2 * u))
    drawCircle(ink, 0.45f * u, head + Offset(0.7f * u, 2 * u))
    if (done) {
        drawOval(ink, head + Offset(-1.8f * u, 3 * u), Size(3.6f * u, 2.8f * u))
    } else {
        val wide = (1.3f + 1.4f * excite) * u
        val mouth = Path().apply { moveTo(-wide, 3.6f * u); quadraticTo(0f, (3.6f + 2.2f * excite) * u, wide, 3.6f * u) }
        translate(head.x, head.y) { drawPath(mouth, ink, style = Stroke(0.9f * u, cap = StrokeCap.Round)) }
    }
}

/** A small banana: a curved, pointed crescent with a stalk. */
private fun DrawScope.banana(at: Offset, u: Float, ink: Color, paper: Color, tilt: Float) {
    rotate(tilt, at) {
        val b = Path().apply {
            moveTo(at.x - 6 * u, at.y - 3 * u)
            quadraticTo(at.x - 4 * u, at.y + 5 * u, at.x + 6 * u, at.y + 1 * u)
            quadraticTo(at.x - 1 * u, at.y + 2 * u, at.x - 6 * u, at.y - 3 * u)
            close()
        }
        drawPath(b, paper)
        drawPath(b, ink, style = Stroke(1.4f * u))
        drawLine(ink, Offset(at.x - 6 * u, at.y - 3 * u), Offset(at.x - 7 * u, at.y - 5 * u), 1.6f * u, StrokeCap.Round)
    }
}
