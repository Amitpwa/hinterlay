package com.hinterlay.app.editor

import android.content.Context

/** Most of a design's words the subject may cover before they stop being readable. */
internal const val MAX_HIDDEN = 0.42f

/**
 * Whether a newly opened photo offers finished designs straight away. Someone who closes them
 * [MAX_SKIPS] times in a row wants the plain editor, so they stop opening by themselves; the
 * "Do magic" button still opens them, and using a design there does not bring them back.
 */
object InstantDesigns {
    private const val MAX_SKIPS = 3
    private const val SKIPS = "skips_in_a_row"

    private fun prefs(c: Context) = c.getSharedPreferences("instant_designs", Context.MODE_PRIVATE)

    fun wanted(c: Context): Boolean = prefs(c).getInt(SKIPS, 0) < MAX_SKIPS

    fun onClosed(c: Context, used: Boolean) {
        val p = prefs(c)
        p.edit().putInt(SKIPS, if (used) 0 else p.getInt(SKIPS, 0) + 1).apply()
    }
}
