package com.hinterlay.app.editor

import kotlin.math.abs
import kotlin.math.atan2

/**
 * Stretch, skew and "fit to 4 points" for a layer, all expressed through [TextLayer.perspective]: the 8 corner
 * offsets (TL, TR, BR, BL; x then y) in widths / heights of the layer's box. Any four-sided shape is a set of
 * offsets, so these need no new saved fields and work in the photo editor, video editor, export and the 3D planes
 * alike, because all of them already draw the perspective quad.
 */
object Quad {
    val FLAT: List<Float> = List(8) { 0f }

    /** Box-unit corner positions (base corners at ±0.5 plus the offsets). */
    private fun pos(p: List<Float>?): FloatArray {
        val o = p ?: FLAT
        val base = floatArrayOf(-0.5f, -0.5f, 0.5f, -0.5f, 0.5f, 0.5f, -0.5f, 0.5f)
        return FloatArray(8) { base[it] + o[it] }
    }

    private fun offsets(q: FloatArray): List<Float> {
        val base = floatArrayOf(-0.5f, -0.5f, 0.5f, -0.5f, 0.5f, 0.5f, -0.5f, 0.5f)
        return List(8) { (q[it] - base[it]).coerceIn(-3f, 3f) }
    }

    /** Average width of the top and bottom edges, 1 = the box's own width. */
    fun stretchX(p: List<Float>?): Float { val q = pos(p); return ((q[2] - q[0]) + (q[4] - q[6])) / 2f }

    /** Average height of the left and right edges, 1 = the box's own height. */
    fun stretchY(p: List<Float>?): Float { val q = pos(p); return ((q[7] - q[1]) + (q[5] - q[3])) / 2f }

    /** How far the top edge's middle sits right of the bottom edge's middle, in box widths. */
    fun skew(p: List<Float>?): Float { val q = pos(p); return (q[0] + q[2]) / 2f - (q[4] + q[6]) / 2f }

    /** The same shape made [v] times as wide as the box, around its own middle (tilt and skew kept). */
    fun withStretchX(p: List<Float>?, v: Float): List<Float> {
        val q = pos(p); val cur = stretchX(p)
        if (abs(cur) < 1e-4f) return p ?: FLAT
        val cx = (q[0] + q[2] + q[4] + q[6]) / 4f
        for (i in 0 until 8 step 2) q[i] = cx + (q[i] - cx) * v / cur
        return offsets(q)
    }

    fun withStretchY(p: List<Float>?, v: Float): List<Float> {
        val q = pos(p); val cur = stretchY(p)
        if (abs(cur) < 1e-4f) return p ?: FLAT
        val cy = (q[1] + q[3] + q[5] + q[7]) / 4f
        for (i in 1 until 8 step 2) q[i] = cy + (q[i] - cy) * v / cur
        return offsets(q)
    }

    /** Slides the top edge one way and the bottom edge the other so the shape leans by [v] box widths. */
    fun withSkew(p: List<Float>?, v: Float): List<Float> {
        val q = pos(p); val d = (v - skew(p)) / 2f
        q[0] += d; q[2] += d; q[4] -= d; q[6] -= d
        return offsets(q)
    }

    /**
     * The lean as an angle in degrees (right = positive), the same feel on a long word and a tall picture.
     * [aspect] is the layer box's height / width ([boxAspect]).
     */
    fun lean(p: List<Float>?, aspect: Float): Float {
        val h = stretchY(p) * aspect
        return if (h <= 1e-4f) 0f else Math.toDegrees(kotlin.math.atan((skew(p) / h).toDouble())).toFloat()
    }

    fun withLean(p: List<Float>?, degrees: Float, aspect: Float): List<Float> =
        withSkew(p, kotlin.math.tan(Math.toRadians(degrees.coerceIn(-70f, 70f).toDouble())).toFloat() * stretchY(p) * aspect)

    /** Height / width of a layer's unwarped box (text or picture). */
    fun boxAspect(layer: com.hinterlay.app.editor.TextLayer): Float =
        com.hinterlay.app.render.Compositor.measure(layer.copy(perspective = null), 1000)
            ?.let { if (it.width > 0f) it.height / it.width else null } ?: 0.3f

    /**
     * Moves one edge (0 = top, 1 = right, 2 = bottom, 3 = left) so its middle lands on [local] (layer-local, box
     * units), pushing only across the edge: a one-way stretch, the way a side handle works in a desktop editor.
     */
    fun withEdgeAt(p: List<Float>?, edge: Int, localX: Float, localY: Float): List<Float> {
        val q = pos(p)
        val a = edge; val b = (edge + 1) % 4
        if (edge % 2 == 0) { // top / bottom: move in y
            val d = localY - (q[a * 2 + 1] + q[b * 2 + 1]) / 2f
            q[a * 2 + 1] += d; q[b * 2 + 1] += d
        } else { // right / left: move in x
            val d = localX - (q[a * 2] + q[b * 2]) / 2f
            q[a * 2] += d; q[b * 2] += d
        }
        return offsets(q)
    }

    /**
     * Four points the user tapped, in any order, put in TL, TR, BR, BL order: sorted around their middle, then
     * started from the one nearest the top-left.
     */
    fun order(xs: FloatArray, ys: FloatArray): IntArray {
        val mx = xs.average().toFloat(); val my = ys.average().toFloat()
        val byAngle = (0 until 4).sortedBy { atan2((ys[it] - my).toDouble(), (xs[it] - mx).toDouble()) } // clockwise on screen (y down)
        val start = byAngle.indices.minBy { xs[byAngle[it]] + ys[byAngle[it]] }
        return IntArray(4) { byAngle[(start + it) % 4] }
    }
}
