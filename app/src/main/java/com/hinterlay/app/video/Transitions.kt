package com.hinterlay.app.video

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Draws a transition from [from] (the previous clip's last frame) to [to] (the incoming clip's current
 * frame) at progress [p] 0..1. Both bitmaps are already the size of the canvas.
 */
object TransitionPainter {
    // One Paint per thread: the transition icons draw on the UI thread while the preview renders elsewhere.
    private val paints = ThreadLocal.withInitial { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }

    fun draw(canvas: Canvas, from: Bitmap, to: Bitmap, type: Transition, pIn: Float) {
        val paint = paints.get()!!
        val w = canvas.width.toFloat(); val h = canvas.height.toFloat()
        val p = pIn.coerceIn(0f, 1f)
        val e = Easing.EASE_IN_OUT.apply(p)
        paint.alpha = 255; paint.colorFilter = null
        fun bmp(b: Bitmap, a: Int = 255) { paint.alpha = a; canvas.drawBitmap(b, 0f, 0f, paint); paint.alpha = 255 }
        when (type) {
            Transition.NONE -> bmp(to)
            Transition.DISSOLVE -> { bmp(from); bmp(to, (e * 255).toInt()) }
            Transition.FADE_BLACK, Transition.FADE_WHITE -> {
                val c = if (type == Transition.FADE_BLACK) Color.BLACK else Color.WHITE
                if (p < 0.5f) { bmp(from); canvas.drawColor(Color.argb((p * 2 * 255).toInt(), Color.red(c), Color.green(c), Color.blue(c))) }
                else { bmp(to); canvas.drawColor(Color.argb(((1 - p) * 2 * 255).toInt(), Color.red(c), Color.green(c), Color.blue(c))) }
            }
            Transition.SLIDE_LEFT -> { bmp(from); canvas.save(); canvas.translate(w * (1 - e), 0f); bmp(to); canvas.restore() }
            Transition.SLIDE_RIGHT -> { bmp(from); canvas.save(); canvas.translate(-w * (1 - e), 0f); bmp(to); canvas.restore() }
            Transition.SLIDE_UP -> { bmp(from); canvas.save(); canvas.translate(0f, h * (1 - e)); bmp(to); canvas.restore() }
            Transition.PUSH -> {
                canvas.save(); canvas.translate(-w * e, 0f); bmp(from); canvas.restore()
                canvas.save(); canvas.translate(w * (1 - e), 0f); bmp(to); canvas.restore()
            }
            Transition.ZOOM_IN -> {
                canvas.save(); val s = 1f + e * 0.6f; canvas.scale(s, s, w / 2, h / 2); bmp(from, ((1 - e) * 255).toInt()); canvas.restore()
                canvas.save(); val s2 = 0.85f + 0.15f * e; canvas.scale(s2, s2, w / 2, h / 2); bmp(to, (e * 255).toInt()); canvas.restore()
            }
            Transition.ZOOM_OUT -> {
                canvas.save(); val s = 1f - e * 0.3f; canvas.scale(s, s, w / 2, h / 2); bmp(from, ((1 - e) * 255).toInt()); canvas.restore()
                canvas.save(); val s2 = 1.4f - 0.4f * e; canvas.scale(s2, s2, w / 2, h / 2); bmp(to, (e * 255).toInt()); canvas.restore()
            }
            Transition.SPIN -> {
                canvas.drawColor(Color.BLACK)
                if (p < 0.5f) { canvas.save(); val q = p * 2; canvas.rotate(q * 90f, w / 2, h / 2); canvas.scale(1 - q * 0.5f, 1 - q * 0.5f, w / 2, h / 2); bmp(from); canvas.restore() }
                else { canvas.save(); val q = (1 - p) * 2; canvas.rotate(-q * 90f, w / 2, h / 2); canvas.scale(1 - q * 0.5f, 1 - q * 0.5f, w / 2, h / 2); bmp(to); canvas.restore() }
            }
            Transition.WIPE -> {
                bmp(from); canvas.save(); canvas.clipRect(0f, 0f, w * e, h); bmp(to); canvas.restore()
                paint.color = Color.argb(140, 255, 255, 255); canvas.drawRect(w * e - 3, 0f, w * e + 3, h, paint)
            }
            Transition.IRIS -> {
                bmp(from); val r = hypot(w, h) / 2 * e
                canvas.save(); canvas.clipPath(Path().apply { addCircle(w / 2, h / 2, r, Path.Direction.CW) }); bmp(to); canvas.restore()
            }
            Transition.BLINDS -> {
                bmp(from); val n = 8; val band = w / n
                canvas.save()
                val path = Path(); for (i in 0 until n) path.addRect(RectF(i * band, 0f, i * band + band * e, h), Path.Direction.CW)
                canvas.clipPath(path); bmp(to); canvas.restore()
            }
            Transition.GLITCH -> {
                val src = if (p < 0.5f) from else to
                bmp(src)
                val bands = 14; val bh = (h / bands).toInt().coerceAtLeast(1)
                val strength = 1f - kotlin.math.abs(p - 0.5f) * 2f
                for (i in 0 until bands) {
                    val shift = (sin(i * 12.9898f + p * 40f) * w * 0.12f * strength).toInt()
                    val top = i * bh
                    val srcR = Rect(0, (top * src.height / h).toInt(), src.width, ((top + bh) * src.height / h).toInt())
                    canvas.drawBitmap(src, srcR, RectF(shift.toFloat(), top.toFloat(), w + shift, (top + bh).toFloat()), paint)
                }
                paint.color = Color.argb((strength * 60).toInt(), 255, 0, 80); canvas.drawRect(0f, 0f, w, h, paint)
            }
        }
        paint.alpha = 255
    }
}
