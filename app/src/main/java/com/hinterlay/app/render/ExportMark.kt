package com.hinterlay.app.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface

/**
 * The small "Made with Hinterlay" mark in the bottom-right corner of exported photos, so every
 * shared picture tells people where it was made. On by default; people can turn it off in the
 * export sheet or in More. Lifetime supporters start with it off.
 *
 * Quiet by design: a translucent pill with a soft edge, about 2.4% of the image width tall, no
 * hard shadow.
 */
object ExportMark {
    private const val PREFS = "export_mark"
    private const val KEY = "enabled"

    fun isOn(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY, !com.hinterlay.app.data.AdFree.lifetime.value)

    fun setOn(context: Context, on: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, on).apply()
        com.hinterlay.app.cloud.Track.event(if (on) "export_mark_on" else "export_mark_off")
    }

    /** Draws the mark onto [bitmap] (made mutable if needed) and returns the bitmap to save. */
    fun apply(context: Context, bitmap: Bitmap): Bitmap {
        val out = if (bitmap.isMutable) bitmap else bitmap.copy(Bitmap.Config.ARGB_8888, true).also { bitmap.recycle() }
        val c = Canvas(out)
        val w = out.width.toFloat()
        val h = out.height.toFloat()
        val unit = minOf(w, h)
        val textSize = unit * 0.026f
        val margin = unit * 0.03f

        val bold = runCatching { Typeface.createFromAsset(context.assets, "fonts/bebas_neue.ttf") }.getOrDefault(Typeface.DEFAULT_BOLD)
        val small = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            this.textSize = textSize * 0.62f
            color = Color.argb(215, 255, 255, 255)
            letterSpacing = 0.04f
        }
        val brand = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = bold
            this.textSize = textSize * 1.08f
            color = Color.WHITE
            letterSpacing = 0.12f
        }
        val made = "Made with "
        val name = "HINTERLAY"
        val gap = textSize * 0.15f
        val textW = small.measureText(made) + gap + brand.measureText(name)
        val padX = textSize * 0.75f
        val padY = textSize * 0.45f
        val pillH = textSize * 1.2f + padY * 2
        val pillW = textW + padX * 2
        val rect = RectF(w - margin - pillW, h - margin - pillH, w - margin, h - margin)

        // Soft translucent pill with a faint light rim, readable on any photo.
        c.drawRoundRect(rect, pillH / 2, pillH / 2, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(110, 0, 0, 0) })
        c.drawRoundRect(rect, pillH / 2, pillH / 2, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = unit * 0.0012f; color = Color.argb(70, 255, 255, 255)
        })
        val baseline = rect.centerY() - (brand.descent() + brand.ascent()) / 2
        var x = rect.left + padX
        c.drawText(made, x, baseline, small)
        x += small.measureText(made) + gap
        c.drawText(name, x, baseline, brand)
        return out
    }
}
