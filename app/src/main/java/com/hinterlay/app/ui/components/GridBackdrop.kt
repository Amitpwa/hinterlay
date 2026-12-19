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
 * A faint wireframe backdrop, like a graph grid bent into a tunnel that opens towards the viewer: rings that get
 * closer together as they recede to a point near the top, joined by lines along the tube. Lines fade out at the far
 * centre and at the near edge, so it reads as texture, not a picture. Purely decorative: keep [color] very
 * low-contrast. [tunnel] = false draws a plain square graph grid (for small strips like the nav bar), fading
 * towards [fromTop]'s opposite edge.
 */
fun Modifier.gridBackdrop(color: Color, tunnel: Boolean = true, fromTop: Boolean = false): Modifier = drawWithCache {
    val w = size.width
    val h = size.height
    val hair = 0.8f * density
    val bands = ArrayList<Pair<Path, Float>>()
    if (tunnel && w > 0f && h > 0f) {
        // Log-polar spacing: each ring is (1 + 2π/spokes) times the last, so every cell stays about square, like a
        // real grid seen down a tube.
        val spokes = 36
        val grow = 1f + 2f * PI.toFloat() / spokes
        val big = maxOf(w, h) * 1.2f
        val small = big * 0.012f
        val rings = (ln(big / small) / ln(grow)).toInt()
        val vx = w * 0.5f
        val vy = h * 0.06f // the far end of the tunnel
        var prev: List<Offset>? = null
        for (k in 0..rings) {
            val s = k / rings.toFloat()
            val r = small * grow.pow(k)
            val cy = vy + h * 0.6f * (r / big).pow(0.8f) // the tube bends down towards the viewer
            val ring = List(spokes + 1) { i ->
                val a = 2 * PI * i / spokes - PI / 2
                Offset(vx + r * cos(a).toFloat(), cy + r * 0.86f * sin(a).toFloat())
            }
            val path = Path()
            ring.forEachIndexed { i, p -> if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y) }
            prev?.let { inner -> for (i in 0 until spokes) { path.moveTo(inner[i].x, inner[i].y); path.lineTo(ring[i].x, ring[i].y) } }
            prev = ring
            // Hidden at the vanishing point (too dense), strongest in the middle, fading again at the near edge.
            val alpha = smooth(0.38f, 0.62f, s) * (1f - 0.7f * smooth(0.8f, 1f, s))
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
