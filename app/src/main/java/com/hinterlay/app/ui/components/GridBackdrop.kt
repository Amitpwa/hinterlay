package com.hinterlay.app.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin

/**
 * A faint wireframe backdrop: a graph grid bent into a tunnel seen from inside, covering the whole area. Rings grow
 * by (1 + 2π/spokes) each step so every cell stays about square; lines fade out only near the vanishing point, so
 * the grid reaches every edge; the vanishing point sits above the screen so there is no empty hole. [travel] (scroll distance in px, read at draw time) moves you along the tunnel: every
 * [RING_TRAVEL] of scrolling it advances exactly one ring, so it is endless and always looks the same. Purely
 * decorative: keep [color] very low-contrast. [tunnel] = false draws a plain square graph grid (for small strips
 * like the nav bar), fading towards [fromTop]'s opposite edge.
 */
fun Modifier.gridBackdrop(
    color: Color,
    tunnel: Boolean = true,
    fromTop: Boolean = false,
    travel: (() -> Float)? = null,
): Modifier = drawWithCache {
    val w = size.width
    val h = size.height
    val hair = 0.8f * density
    val bands = ArrayList<Pair<Path, Float>>()
    if (tunnel && w > 0f && h > 0f) {
        val spokes = 56
        val grow = 1f + 2f * PI.toFloat() / spokes
        val vx = w * 0.5f
        val vy = -h * 0.32f // the far end of the tunnel sits beyond the screen edge (below, after the flip), so no empty hole shows
        val big = kotlin.math.hypot(w * 0.5f, h - vy) / 0.86f * 1.05f // reaches the bottom corners
        val small = big * 0.01f
        val rings = (ln(big / small) / ln(grow)).toInt() + 2
        val step = RING_TRAVEL * density
        val moved = (travel?.invoke() ?: 0f) / step
        val frac = moved - kotlin.math.floor(moved) // 0..1: how far into the next ring
        var prev: List<Offset>? = null
        for (k in 0..rings) {
            val r = small * grow.pow(k - 1 + frac)
            val s = r / big
            val cy = vy + h * 0.14f * s.pow(0.8f) // the tube bends gently towards the viewer
            val ring = List(spokes + 1) { i ->
                val a = 2 * PI * i / spokes - PI / 2
                Offset(vx + r * cos(a).toFloat(), h - (cy + r * 0.86f * sin(a).toFloat())) // mirrored: the tunnel opens upwards
            }
            val path = Path()
            ring.forEachIndexed { i, p -> if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y) }
            prev?.let { inner -> for (i in 0 until spokes) { path.moveTo(inner[i].x, inner[i].y); path.lineTo(ring[i].x, ring[i].y) } }
            prev = ring
            // Hidden only where it gets too dense (off screen, above the top); even everywhere on screen.
            val alpha = smooth(0.02f, 0.07f, s)
            if (alpha > 0.02f) bands += path to alpha
        }
    } else if (w > 0f && h > 0f) {
        val step = 12f * density
        var y = step / 2
        while (y < h) {
            val t = (if (fromTop) 1f - y / h else y / h).coerceIn(0f, 1f)
            bands += Path().apply { moveTo(0f, y); lineTo(w, y) } to (0.25f + 0.75f * t)
            y += step
        }
        var x = step / 2
        val col = Path()
        while (x < w) { col.moveTo(x, 0f); col.lineTo(x, h); x += step }
        bands += col to 0.6f
    }
    onDrawBehind {
        for ((path, a) in bands) drawPath(path, color.copy(alpha = color.alpha * a), style = Stroke(hair, cap = StrokeCap.Round))
    }
}

private fun smooth(e0: Float, e1: Float, x: Float): Float {
    val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}

/** Scroll distance (dp) that moves the tunnel forward by one ring. */
const val RING_TRAVEL = 40f
