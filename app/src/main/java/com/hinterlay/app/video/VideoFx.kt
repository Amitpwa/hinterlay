package com.hinterlay.app.video

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Effects over a stretch of the video, on their own lane. Subject effects use the subject cut-out (the same one
 * that puts text behind people): they change only the background, or light the person's edge. The others work
 * on the whole finished frame, texts included.
 */
enum class FxKind(val label: String, val subject: Boolean) {
    COLOR_POP("Colour pop", true),
    BG_BLUR("Blur behind", true),
    GLOW("Subject glow", true),
    SHAKE("Shake", false),
    ZOOM_PULSE("Zoom pulse", false),
    FLASH("Flash", false),
    VHS("VHS", false),
    GLITCH("Glitch", false),
    GRAIN("Film grain", false),
}

data class VideoFx(
    val id: Long,
    val kind: FxKind,
    val startMs: Long,
    val endMs: Long,
    /** 0..1, how strong. */
    val strength: Float = 0.7f,
) {
    val durationMs get() = endMs - startMs
    fun isActive(t: Long) = t in startMs until endMs
}

/** Draws the effects. One per renderer (keeps its scratch bitmaps); not thread-safe. */
class FxPainter(private val width: Int, private val height: Int) {
    private val filter = Paint(Paint.FILTER_BITMAP_FLAG)
    private var small: Bitmap? = null
    private var glowSmall: Bitmap? = null
    private var grain: Bitmap? = null

    // ---- Subject effects -------------------------------------------------------------------------------------

    /**
     * The background with [pop] (0..1: colour taken out) and [blur] (0..1) applied, drawn from [picture] into [out].
     * The person is drawn back on top afterwards by the caller, so only the background shows the change.
     */
    fun background(out: Canvas, picture: Bitmap, pop: Float, blur: Float) {
        val p = Paint(Paint.FILTER_BITMAP_FLAG)
        if (pop > 0f) p.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(1f - pop.coerceIn(0f, 1f)) })
        if (blur <= 0f) { out.drawBitmap(picture, 0f, 0f, p); return }
        // Cheap strong blur: down to a small picture (bilinear), blurred again there, back up smoothly.
        val k = (6 + blur.coerceIn(0f, 1f) * 18).toInt()
        val sw = max(8, width / k); val sh = max(8, height / k)
        val s = small?.takeIf { it.width == sw && it.height == sh } ?: Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888).also { small?.recycle(); small = it }
        val sc = Canvas(s)
        sc.drawBitmap(picture, null, Rect(0, 0, sw, sh), filter)
        sc.drawBitmap(s, null, RectF(-1f, -1f, sw + 1f, sh + 1f), filter) // a second soft pass
        out.drawBitmap(s, null, Rect(0, 0, width, height), p)
    }

    /**
     * A soft light around the person's edge, from the cut-out [mask] (alpha, drawn over [rect]). Drawn before the
     * person goes back on top, so only the outside shows; it breathes slowly. [t] = ms since the effect started.
     */
    fun glow(out: Canvas, mask: Bitmap, rect: RectF, strength: Float, t: Long) {
        val sw = max(8, width / 4); val sh = max(8, height / 4)
        val g = glowSmall?.takeIf { it.width == sw && it.height == sh } ?: Bitmap.createBitmap(sw, sh, Bitmap.Config.ALPHA_8).also { glowSmall?.recycle(); glowSmall = it }
        g.eraseColor(Color.TRANSPARENT)
        val gc = Canvas(g)
        val r = RectF(rect.left / 4, rect.top / 4, rect.right / 4, rect.bottom / 4)
        val breathe = 0.75f + 0.25f * sin(t / 700.0 * PI).toFloat()
        val p = Paint(Paint.FILTER_BITMAP_FLAG).apply { maskFilter = BlurMaskFilter(max(2f, sw * 0.02f * (0.6f + strength)), BlurMaskFilter.Blur.NORMAL) }
        gc.drawBitmap(mask, null, r, p)
        val tint = Paint(Paint.FILTER_BITMAP_FLAG).apply { color = Color.WHITE; alpha = (255 * min(1f, strength * 1.3f) * breathe).toInt() }
        // Twice, a little larger the second time, so the light reaches out from the edge.
        out.drawBitmap(g, null, RectF(0f, 0f, width.toFloat(), height.toFloat()), tint)
        val grow = width * 0.012f * strength
        out.drawBitmap(g, null, RectF(-grow, -grow, width + grow, height + grow), tint.apply { alpha /= 2 })
    }

    // ---- Whole-frame effects -----------------------------------------------------------------------------------

    /** [src] (the finished frame) onto [out] with the frame effects [fx] (each with its time since it began). */
    fun frame(out: Canvas, src: Bitmap, fx: List<Pair<VideoFx, Long>>, timeMs: Long) {
        val m = Matrix()
        var split = 0f
        var glitch: VideoFx? = null
        fx.forEach { (f, t) ->
            val s = f.strength.coerceIn(0f, 1f)
            when (f.kind) {
                FxKind.SHAKE -> {
                    // Two mixed wobbles, so it doesn't look like a regular swing.
                    val a = width * 0.03f * s
                    val dx = (sin(t / 47.0) * 0.6 + sin(t / 23.0) * 0.4).toFloat() * a
                    val dy = (sin(t / 53.0) * 0.6 + sin(t / 29.0 + 1) * 0.4).toFloat() * a
                    m.postRotate((sin(t / 61.0) * 1.5 * s).toFloat(), width / 2f, height / 2f)
                    m.postScale(1f + 0.06f * s, 1f + 0.06f * s, width / 2f, height / 2f) // no black edges
                    m.postTranslate(dx, dy)
                }
                FxKind.ZOOM_PULSE -> {
                    // A beat every 600 ms: quick push in, slower ease back.
                    val ph = (t % 600) / 600f
                    val k = if (ph < 0.2f) ph / 0.2f else 1f - (ph - 0.2f) / 0.8f
                    val z = 1f + 0.12f * s * k * k
                    m.postScale(z, z, width / 2f, height / 2f)
                }
                FxKind.VHS -> split = max(split, width * 0.006f * (0.5f + s))
                FxKind.GLITCH -> { glitch = f; if ((timeMs / 90) % 3 != 0L) split = max(split, width * 0.012f * s) }
                else -> {}
            }
        }
        out.drawColor(Color.BLACK)
        if (split > 0f) {
            // Colour fringes: red, green and blue drawn a little apart and added back together.
            val add = PorterDuffXfermode(PorterDuff.Mode.ADD)
            listOf(-split to channel(0), 0f to channel(1), split to channel(2)).forEach { (dx, cm) ->
                val mm = Matrix(m).apply { postTranslate(dx, 0f) }
                out.drawBitmap(src, mm, Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = cm; xfermode = add })
            }
        } else out.drawBitmap(src, m, filter)

        glitch?.let { g -> glitchSlices(out, src, m, g.strength, timeMs) }
        fx.forEach { (f, t) ->
            val s = f.strength.coerceIn(0f, 1f)
            when (f.kind) {
                FxKind.FLASH -> {
                    // A white burst at the start that fades over up to 0.6 s.
                    val len = min(600L, f.durationMs).coerceAtLeast(1)
                    val a = (1f - t / len.toFloat()).coerceIn(0f, 1f)
                    if (a > 0f) out.drawColor(Color.argb((255 * s * a * a).toInt(), 255, 255, 255))
                }
                FxKind.VHS -> vhs(out, s, timeMs)
                FxKind.GRAIN -> grain(out, s, timeMs)
                else -> {}
            }
        }
    }

    private fun channel(i: Int) = ColorMatrixColorFilter(ColorMatrix(FloatArray(20).also { it[i * 5 + i] = 1f; it[18] = 1f }))

    /** Bands of the picture pushed sideways, in short bursts. */
    private fun glitchSlices(out: Canvas, src: Bitmap, m: Matrix, s: Float, timeMs: Long) {
        val step = timeMs / 90
        if (step % 3 == 0L) return // still moments between bursts
        val rnd = java.util.Random(step * 7919)
        repeat(2 + (s * 5).toInt()) {
            val y = rnd.nextFloat() * height
            val h = height * (0.01f + rnd.nextFloat() * 0.06f)
            val dx = (rnd.nextFloat() - 0.5f) * width * 0.15f * s
            out.save()
            out.clipRect(0f, y, width.toFloat(), y + h)
            out.drawBitmap(src, Matrix(m).apply { postTranslate(dx, 0f) }, filter)
            out.restore()
        }
    }

    /** Scan lines, a slow rolling band and a little colour wash, like a tape. */
    private fun vhs(out: Canvas, s: Float, timeMs: Long) {
        val line = Paint().apply { color = Color.argb((50 * (0.4f + s)).toInt(), 0, 0, 0) }
        val gap = max(3, height / 240)
        var y = 0
        while (y < height) { out.drawRect(0f, y.toFloat(), width.toFloat(), (y + gap / 2f), line); y += gap }
        val band = ((timeMs / 12) % (height + height / 6)).toFloat() - height / 12f
        out.drawRect(0f, band, width.toFloat(), band + height / 14f, Paint().apply { color = Color.argb((40 * s).toInt(), 255, 255, 255) })
        out.drawColor(Color.argb((22 * s).toInt(), 0, 50, 60), PorterDuff.Mode.SRC_OVER)
    }

    /** Moving film grain and a faint flicker. */
    private fun grain(out: Canvas, s: Float, timeMs: Long) {
        val g = grain ?: Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888).also { b ->
            val rnd = java.util.Random(42)
            val px = IntArray(192 * 192) { val v = rnd.nextInt(256); Color.argb(abs(v - 128) * 2 / 3, v, v, v) }
            b.setPixels(px, 0, 192, 0, 0, 192, 192); grain = b
        }
        val rnd = java.util.Random(timeMs / 40)
        val shader = android.graphics.BitmapShader(g, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).apply {
            setLocalMatrix(Matrix().apply { setScale(max(1f, width / 540f), max(1f, width / 540f)); postTranslate(rnd.nextFloat() * 192, rnd.nextFloat() * 192) })
        }
        out.drawRect(0f, 0f, width.toFloat(), height.toFloat(), Paint().apply { this.shader = shader; alpha = (255 * s * 0.8f).toInt() })
        if (rnd.nextFloat() < 0.3f) out.drawColor(Color.argb((14 * s).toInt(), 0, 0, 0))
    }

    /**
     * A still of [kind] on [frame] at tile size (for the picker). [mask] = the subject cut-out for the subject
     * effects (none: shown on the whole picture). Moments are picked so each effect is clearly visible.
     */
    fun sample(frame: Bitmap, mask: Bitmap?, kind: FxKind, strength: Float = 0.8f): Bitmap {
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        // Centre-cropped to the tile's shape (a tall frame in a wide tile is not squashed); the cut-out follows.
        val crop = cropRect(frame.width, frame.height)
        val pic = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { Canvas(it).drawBitmap(frame, crop, Rect(0, 0, width, height), filter) }
        val m = mask?.let { mk ->
            val sx = mk.width / frame.width.toFloat(); val sy = mk.height / frame.height.toFloat()
            val r = Rect((crop.left * sx).toInt(), (crop.top * sy).toInt(), (crop.right * sx).toInt(), (crop.bottom * sy).toInt())
            Bitmap.createBitmap(width, height, Bitmap.Config.ALPHA_8).also { Canvas(it).drawBitmap(mk, r, Rect(0, 0, width, height), filter) }
        }
        val c = Canvas(out)
        val f = VideoFx(0, kind, 0, 2000, strength)
        val full = RectF(0f, 0f, width.toFloat(), height.toFloat())
        if (kind.subject) {
            val mask = m
            fun person() { if (mask != null) {
                val s = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888); val sc = Canvas(s)
                sc.drawBitmap(mask, null, full, Paint(Paint.FILTER_BITMAP_FLAG))
                sc.drawBitmap(pic, 0f, 0f, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN) })
                c.drawBitmap(s, 0f, 0f, null); s.recycle()
            } }
            when (kind) {
                FxKind.COLOR_POP -> { background(c, pic, if (mask != null) 1f else 0.85f, 0f); person() }
                FxKind.BG_BLUR -> { background(c, pic, 0f, if (mask != null) 0.8f else 0.4f); person() }
                else -> { c.drawBitmap(pic, 0f, 0f, null); c.drawColor(Color.argb(70, 0, 0, 0)); if (mask != null) glow(c, mask, full, 1f, 0); person() }
            }
        } else {
            val t = when (kind) { FxKind.FLASH -> 160L; FxKind.SHAKE -> 900L; FxKind.ZOOM_PULSE -> 120L; else -> 400L }
            frame(c, pic, listOf(f to t), 100L)
        }
        pic.recycle(); m?.recycle()
        return out
    }

    private fun cropRect(w: Int, h: Int): Rect {
        val want = width / height.toFloat()
        return if (w / h.toFloat() > want) { val cw = (h * want).toInt(); Rect((w - cw) / 2, 0, (w + cw) / 2, h) }
        else { val ch = (w / want).toInt(); Rect(0, (h - ch) / 2, w, (h + ch) / 2) }
    }

    fun release() { small?.recycle(); glowSmall?.recycle(); grain?.recycle(); small = null; glowSmall = null; grain = null }
}
