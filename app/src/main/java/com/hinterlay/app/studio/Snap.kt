package com.hinterlay.app.studio

import android.graphics.RectF

/**
 * Smart guides: while something is dragged, its left / centre / right (and top / middle / bottom) lines are
 * pulled onto nearby lines of the frame and of the other items, so things line up without a mouse.
 */
object Snap {

    /** How far to shift the dragged box, and the guide lines to draw (frame px). */
    data class Result(val dx: Float, val dy: Float, val guidesX: List<Float>, val guidesY: List<Float>)

    fun snap(moving: RectF, others: List<RectF>, frameW: Float, frameH: Float, threshold: Float): Result {
        // Lines something can line up with: the frame's edges and middle, and every other item's edges and middle.
        val linesX = listOf(0f, frameW / 2f, frameW) + others.flatMap { listOf(it.left, it.centerX(), it.right) }
        val linesY = listOf(0f, frameH / 2f, frameH) + others.flatMap { listOf(it.top, it.centerY(), it.bottom) }
        val ax = nearest(listOf(moving.left, moving.centerX(), moving.right), linesX, threshold)
        val ay = nearest(listOf(moving.top, moving.centerY(), moving.bottom), linesY, threshold)
        val dx = ax ?: 0f
        val dy = ay ?: 0f
        // Draw every line the snapped box now touches (after the shift), not just the one that won.
        val guidesX = if (ax == null) emptyList() else linesX.filter { l -> listOf(moving.left, moving.centerX(), moving.right).any { kotlin.math.abs(it + dx - l) < 0.5f } }.distinct()
        val guidesY = if (ay == null) emptyList() else linesY.filter { l -> listOf(moving.top, moving.centerY(), moving.bottom).any { kotlin.math.abs(it + dy - l) < 0.5f } }.distinct()
        return Result(dx, dy, guidesX, guidesY)
    }

    /**
     * Which shift snaps the box: [mine] are the dragged box's three lines on one axis (edge, centre, edge),
     * [lines] every line it could land on. Returns the shift to apply (line minus mine), or null for "no snap"
     * when nothing is within [threshold].
     */
    private fun nearest(mine: List<Float>, lines: List<Float>, threshold: Float): Float? {
        // TODO(human): pick the best snap. See the Learn by Doing note: this is where "which line wins" is decided.
        return null
    }
}
