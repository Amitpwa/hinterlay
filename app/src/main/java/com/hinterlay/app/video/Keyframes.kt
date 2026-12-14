package com.hinterlay.app.video

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * How a value travels from one keyframe to the next. The easing belongs to the keyframe the motion
 * LEAVES, like in After Effects / CapCut: "ease out of this key".
 */
enum class Easing(val label: String) {
    LINEAR("Linear"),
    EASE_IN("Ease in"),
    EASE_OUT("Ease out"),
    EASE_IN_OUT("Ease in-out"),
    BACK("Overshoot"),
    BOUNCE("Bounce"),
    ELASTIC("Elastic"),
    HOLD("Hold");

    /** Maps linear progress [t] in 0..1 to eased progress (may go slightly outside 0..1 for overshoot). */
    fun apply(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return when (this) {
            LINEAR -> x
            EASE_IN -> x * x * x
            EASE_OUT -> 1f - (1f - x).pow(3)
            EASE_IN_OUT -> if (x < 0.5f) 4f * x * x * x else 1f - (-2f * x + 2f).pow(3) / 2f
            BACK -> { val c1 = 1.70158f; val c3 = c1 + 1f; 1f + c3 * (x - 1f).pow(3) + c1 * (x - 1f).pow(2) }
            BOUNCE -> bounceOut(x)
            ELASTIC -> if (x == 0f || x == 1f) x else (2.0.pow(-10.0 * x) * sin((x * 10 - 0.75) * (2 * PI / 3)) + 1).toFloat()
            HOLD -> if (x < 1f) 0f else 1f
        }
    }

    private fun bounceOut(x: Float): Float {
        val n1 = 7.5625f; val d1 = 2.75f
        return when {
            x < 1f / d1 -> n1 * x * x
            x < 2f / d1 -> { val y = x - 1.5f / d1; n1 * y * y + 0.75f }
            x < 2.5f / d1 -> { val y = x - 2.25f / d1; n1 * y * y + 0.9375f }
            else -> { val y = x - 2.625f / d1; n1 * y * y + 0.984375f }
        }
    }
}

/** One keyframe of a single number (scale, rotation, opacity, bend, spacing). Time is on the whole video's timeline. */
data class Key(val timeMs: Long, val value: Float, val easing: Easing = Easing.EASE_IN_OUT)

/** One keyframe of a position (0..1 of the frame width / height). */
data class PosKey(val timeMs: Long, val x: Float, val y: Float, val easing: Easing = Easing.EASE_IN_OUT)

/** Shape of the motion path between position keyframes. */
enum class PathShape(val label: String) { CURVED("Curved"), STRAIGHT("Straight") }

/**
 * A number that can change over time. No keys = [base] all the time; one key = that value all the time;
 * two or more = interpolated with each key's easing, held flat before the first and after the last.
 */
data class Animated(val base: Float, val keys: List<Key> = emptyList()) {
    val isAnimated get() = keys.size > 1

    fun at(timeMs: Long): Float {
        if (keys.isEmpty()) return base
        if (keys.size == 1 || timeMs <= keys.first().timeMs) return keys.first().value
        if (timeMs >= keys.last().timeMs) return keys.last().value
        val i = keys.indexOfLast { it.timeMs <= timeMs }
        val a = keys[i]; val b = keys[i + 1]
        val p = a.easing.apply((timeMs - a.timeMs).toFloat() / (b.timeMs - a.timeMs).coerceAtLeast(1))
        return a.value + (b.value - a.value) * p
    }

    /** Sets the value at [timeMs]: edits/creates a key when animated, otherwise changes the base. */
    fun set(timeMs: Long, value: Float, autoKey: Boolean): Animated =
        if (keys.isEmpty() && !autoKey) copy(base = value)
        else keyAt(timeMs).let { near -> copy(keys = upsert(keys, Key(near?.timeMs ?: timeMs, value, near?.easing ?: Easing.EASE_IN_OUT))) }

    fun keyAt(timeMs: Long, toleranceMs: Long = KEY_SNAP_MS) = keys.firstOrNull { kotlin.math.abs(it.timeMs - timeMs) <= toleranceMs }

    fun addKey(timeMs: Long) = copy(keys = upsert(keys, Key(timeMs, at(timeMs))))
    fun removeKey(timeMs: Long) = copy(keys = keys.filterNot { kotlin.math.abs(it.timeMs - timeMs) <= KEY_SNAP_MS }, base = at(timeMs))
    fun setEasing(timeMs: Long, easing: Easing) = copy(keys = keys.map { if (kotlin.math.abs(it.timeMs - timeMs) <= KEY_SNAP_MS) it.copy(easing = easing) else it })
    fun shifted(deltaMs: Long) = copy(keys = keys.map { it.copy(timeMs = it.timeMs + deltaMs) })

    private fun upsert(list: List<Key>, k: Key): List<Key> =
        (list.filterNot { kotlin.math.abs(it.timeMs - k.timeMs) <= KEY_SNAP_MS } + k).sortedBy { it.timeMs }
}

/**
 * A position that can move along a path. With [PathShape.CURVED] the path is a Catmull-Rom spline through
 * every key (smooth arcs like a hand-drawn motion path); [PathShape.STRAIGHT] moves in straight lines.
 * Easing controls the SPEED along each segment, the path controls the SHAPE.
 */
data class AnimatedPos(val baseX: Float, val baseY: Float, val keys: List<PosKey> = emptyList(), val path: PathShape = PathShape.CURVED) {
    val isAnimated get() = keys.size > 1

    fun at(timeMs: Long): Pair<Float, Float> {
        if (keys.isEmpty()) return baseX to baseY
        if (keys.size == 1 || timeMs <= keys.first().timeMs) return keys.first().let { it.x to it.y }
        if (timeMs >= keys.last().timeMs) return keys.last().let { it.x to it.y }
        val i = keys.indexOfLast { it.timeMs <= timeMs }
        val a = keys[i]; val b = keys[i + 1]
        val p = a.easing.apply((timeMs - a.timeMs).toFloat() / (b.timeMs - a.timeMs).coerceAtLeast(1))
        if (path == PathShape.STRAIGHT || keys.size == 2) return (a.x + (b.x - a.x) * p) to (a.y + (b.y - a.y) * p)
        val p0 = keys.getOrElse(i - 1) { a }; val p3 = keys.getOrElse(i + 2) { b }
        return catmull(p0.x, a.x, b.x, p3.x, p) to catmull(p0.y, a.y, b.y, p3.y, p)
    }

    /** Points along the whole path, for drawing the motion path on the preview. */
    fun samples(steps: Int = 24): List<Pair<Float, Float>> {
        if (keys.size < 2) return emptyList()
        val out = ArrayList<Pair<Float, Float>>()
        for (i in 0 until keys.size - 1) {
            val a = keys[i]; val b = keys[i + 1]
            for (s in 0..steps) {
                val t = s / steps.toFloat()
                out += if (path == PathShape.STRAIGHT || keys.size == 2) (a.x + (b.x - a.x) * t) to (a.y + (b.y - a.y) * t)
                else { val p0 = keys.getOrElse(i - 1) { a }; val p3 = keys.getOrElse(i + 2) { b }; catmull(p0.x, a.x, b.x, p3.x, t) to catmull(p0.y, a.y, b.y, p3.y, t) }
            }
        }
        return out
    }

    fun set(timeMs: Long, x: Float, y: Float, autoKey: Boolean): AnimatedPos =
        if (keys.isEmpty() && !autoKey) copy(baseX = x, baseY = y)
        else keyAt(timeMs).let { near ->
            // Editing within a few frames of a key edits that key (keeps its time) instead of adding a twin.
            copy(keys = (keys.filterNot { kotlin.math.abs(it.timeMs - timeMs) <= KEY_SNAP_MS } +
                PosKey(near?.timeMs ?: timeMs, x, y, near?.easing ?: Easing.EASE_IN_OUT)).sortedBy { it.timeMs })
        }

    fun keyAt(timeMs: Long, toleranceMs: Long = KEY_SNAP_MS) = keys.firstOrNull { kotlin.math.abs(it.timeMs - timeMs) <= toleranceMs }
    fun addKey(timeMs: Long) = at(timeMs).let { (x, y) -> set(timeMs, x, y, autoKey = true) }
    fun removeKey(timeMs: Long) = at(timeMs).let { (x, y) -> copy(keys = keys.filterNot { kotlin.math.abs(it.timeMs - timeMs) <= KEY_SNAP_MS }, baseX = x, baseY = y) }
    fun setEasing(timeMs: Long, easing: Easing) = copy(keys = keys.map { if (kotlin.math.abs(it.timeMs - timeMs) <= KEY_SNAP_MS) it.copy(easing = easing) else it })
    fun shifted(deltaMs: Long) = copy(keys = keys.map { it.copy(timeMs = it.timeMs + deltaMs) })

    private fun catmull(p0: Float, p1: Float, p2: Float, p3: Float, t: Float): Float {
        val t2 = t * t; val t3 = t2 * t
        return 0.5f * ((2 * p1) + (-p0 + p2) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t2 + (-p0 + 3 * p1 - 3 * p2 + p3) * t3)
    }
}

/** Two keyframes closer than this count as the same one (about one frame at 30 fps, plus finger slop). */
/** Keys closer than this (about 3 frames at 30 fps) to the playhead count as "at" the playhead. */
const val KEY_SNAP_MS = 100L

/** Smoothstep-style 0..1 helper for in/out animations. */
internal fun ease01(t: Float) = (0.5f - 0.5f * cos(PI.toFloat() * t.coerceIn(0f, 1f)))
