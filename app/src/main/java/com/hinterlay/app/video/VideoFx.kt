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
import android.graphics.RadialGradient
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
enum class FxGroup(val label: String) { SUBJECT("Subject"), CAMERA("Camera"), LIGHT("Light"), RETRO("Retro"), OVERLAY("Overlays"), FRAME("Frame") }

/** Saved by name: only add new kinds, never rename. */
enum class FxKind(val label: String, val group: FxGroup) {
    COLOR_POP("Colour pop", FxGroup.SUBJECT),
    BG_BLUR("Blur behind", FxGroup.SUBJECT),
    GLOW("Subject glow", FxGroup.SUBJECT),
    SPOTLIGHT("Spotlight", FxGroup.SUBJECT),
    OUTLINE("Outline", FxGroup.SUBJECT),
    SHAKE("Shake", FxGroup.CAMERA),
    ZOOM_PULSE("Zoom pulse", FxGroup.CAMERA),
    PUSH_IN("Slow push-in", FxGroup.CAMERA),
    FLASH("Flash", FxGroup.LIGHT),
    LIGHT_LEAK("Light leak", FxGroup.LIGHT),
    BOKEH("Bokeh", FxGroup.LIGHT),
    VHS("VHS", FxGroup.RETRO),
    GLITCH("Glitch", FxGroup.RETRO),
    GRAIN("Film grain", FxGroup.RETRO),
    OLD_FILM("Old film", FxGroup.RETRO),
    PIXELATE("Pixelate", FxGroup.RETRO),
    SNOW("Snow", FxGroup.OVERLAY),
    RAIN("Rain", FxGroup.OVERLAY),
    CONFETTI("Confetti", FxGroup.OVERLAY),
    SPARKLES("Sparkles", FxGroup.OVERLAY),
    HEARTS("Hearts", FxGroup.OVERLAY),
    MIRROR("Mirror", FxGroup.FRAME),
    KALEIDO("Kaleidoscope", FxGroup.FRAME);

    /** Uses the subject cut-out (only the background changes, or the person's edge is drawn). */
    val subject get() = group == FxGroup.SUBJECT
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
    private var outlineSmall: Bitmap? = null
    private var pre: Bitmap? = null
    private var pixSmall: Bitmap? = null

    // ---- Subject effects -------------------------------------------------------------------------------------

    /**
     * The background with [pop] (0..1: colour taken out) and [blur] (0..1) applied, drawn from [picture] into [out].
     * The person is drawn back on top afterwards by the caller, so only the background shows the change.
     */
    fun background(out: Canvas, picture: Bitmap, pop: Float, blur: Float, dark: Float = 0f) {
        val p = Paint(Paint.FILTER_BITMAP_FLAG)
        if (pop > 0f || dark > 0f) p.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply {
            setSaturation(1f - pop.coerceIn(0f, 1f))
            // Spotlight: the background dimmed (and a little cooler) so the person stands out.
            val k = 1f - 0.8f * dark.coerceIn(0f, 1f)
            postConcat(ColorMatrix().apply { setScale(k, k, k * 1.04f, 1f) })
        })
        if (blur <= 0f) { out.drawBitmap(picture, 0f, 0f, p); spotEdge(out, dark); return }
        // Cheap strong blur: down to a small picture (bilinear), blurred again there, back up smoothly.
        val k = (6 + blur.coerceIn(0f, 1f) * 18).toInt()
        val sw = max(8, width / k); val sh = max(8, height / k)
        val s = small?.takeIf { it.width == sw && it.height == sh } ?: Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888).also { small?.recycle(); small = it }
        val sc = Canvas(s)
        sc.drawBitmap(picture, null, Rect(0, 0, sw, sh), filter)
        sc.drawBitmap(s, null, RectF(-1f, -1f, sw + 1f, sh + 1f), filter) // a second soft pass
        out.drawBitmap(s, null, Rect(0, 0, width, height), p)
        spotEdge(out, dark)
    }

    /** A soft dark edge with the spotlight, so the light seems to fall on the middle. */
    private fun spotEdge(out: Canvas, dark: Float) {
        if (dark <= 0f) return
        val r = max(width, height) * 0.75f
        val g = RadialGradient(width / 2f, height * 0.45f, r, intArrayOf(Color.TRANSPARENT, Color.argb((200 * dark).toInt(), 0, 0, 0)), floatArrayOf(0.45f, 1f), Shader.TileMode.CLAMP)
        out.drawRect(0f, 0f, width.toFloat(), height.toFloat(), Paint().apply { shader = g })
    }

    /**
     * A clean sticker-like white line around the person, from the cut-out [mask] over [rect]: the mask drawn
     * a few pixels out in every direction, in white, before the person goes back on top.
     */
    fun outline(out: Canvas, mask: Bitmap, rect: RectF, strength: Float) {
        val sw = max(8, width / 2); val sh = max(8, height / 2)
        val g = outlineSmall?.takeIf { it.width == sw && it.height == sh } ?: Bitmap.createBitmap(sw, sh, Bitmap.Config.ALPHA_8).also { outlineSmall?.recycle(); outlineSmall = it }
        g.eraseColor(Color.TRANSPARENT)
        val gc = Canvas(g)
        val r = RectF(rect.left / 2, rect.top / 2, rect.right / 2, rect.bottom / 2)
        val w = max(1.5f, sw * 0.006f * (0.5f + strength * 1.5f))
        val p = Paint(Paint.FILTER_BITMAP_FLAG)
        for (i in 0 until 12) {
            val a = i * PI / 6
            gc.drawBitmap(mask, null, RectF(r).apply { offset((kotlin.math.cos(a) * w).toFloat(), (sin(a) * w).toFloat()) }, p)
        }
        out.drawBitmap(g, null, RectF(0f, 0f, width.toFloat(), height.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG).apply { color = Color.WHITE })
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
    fun frame(out: Canvas, src0: Bitmap, fx: List<Pair<VideoFx, Long>>, timeMs: Long) {
        val src = reshape(src0, fx, timeMs)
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
                FxKind.PUSH_IN -> {
                    // A slow, eased move in over the whole effect.
                    val k = (t / f.durationMs.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                    val e = k * k * (3 - 2 * k)
                    val z = 1f + 0.2f * s * e
                    m.postScale(z, z, width / 2f, height * 0.45f)
                }
                FxKind.OLD_FILM -> {
                    // The film jumps a little in the gate now and then.
                    val step = timeMs / 80
                    if (step % 7 == 0L) m.postTranslate(0f, height * 0.006f * s)
                    m.postScale(1.02f, 1.02f, width / 2f, height / 2f)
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
                FxKind.OLD_FILM -> oldFilm(out, s, timeMs)
                FxKind.LIGHT_LEAK -> lightLeak(out, s, t)
                FxKind.BOKEH -> bokeh(out, s, t)
                FxKind.SNOW -> snow(out, s, t)
                FxKind.RAIN -> rain(out, s, t)
                FxKind.CONFETTI -> confetti(out, s, t)
                FxKind.SPARKLES -> sparkles(out, s, t)
                FxKind.HEARTS -> hearts(out, s, t)
                else -> {}
            }
        }
    }

    /**
     * Effects that change the picture itself before it is moved: sepia for old film, pixelate, mirror and
     * kaleidoscope. Returns [src] untouched when none is on.
     */
    private fun reshape(src: Bitmap, fx: List<Pair<VideoFx, Long>>, timeMs: Long): Bitmap {
        val kinds = fx.filter { it.first.kind in RESHAPE }
        if (kinds.isEmpty()) return src
        var cur = src
        val b = pre?.takeIf { it.width == width && it.height == height } ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { pre?.recycle(); pre = it }
        val tmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            kinds.forEach { (f, _) ->
                val s = f.strength.coerceIn(0f, 1f)
                val dst = if (cur === b) tmp else b
                val c = Canvas(dst)
                c.drawColor(Color.BLACK, PorterDuff.Mode.SRC)
                when (f.kind) {
                    FxKind.OLD_FILM -> {
                        val sepia = ColorMatrix().apply { setSaturation(0f) }
                        sepia.postConcat(ColorMatrix(floatArrayOf(1.08f, 0f, 0f, 0f, 12f, 0f, 0.98f, 0f, 0f, 4f, 0f, 0f, 0.82f, 0f, -8f, 0f, 0f, 0f, 1f, 0f)))
                        // Strength mixes the sepia over the original.
                        c.drawBitmap(cur, 0f, 0f, filter)
                        c.drawBitmap(cur, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(sepia); alpha = (255 * (0.55f + 0.45f * s)).toInt() })
                    }
                    FxKind.PIXELATE -> {
                        val cell = (4 + s * 28) * (width / 720f).coerceAtLeast(0.5f)
                        val pw = max(4, (width / cell).toInt()); val ph = max(4, (height / cell).toInt())
                        val sm = pixSmall?.takeIf { it.width == pw && it.height == ph } ?: Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888).also { pixSmall?.recycle(); pixSmall = it }
                        Canvas(sm).drawBitmap(cur, null, Rect(0, 0, pw, ph), filter)
                        c.drawBitmap(sm, null, Rect(0, 0, width, height), Paint()) // no filtering: hard squares
                    }
                    FxKind.MIRROR -> {
                        // Left half as filmed, right half its reflection; one pixel of overlap so no seam shows
                        // when the width is odd.
                        val half = (width + 1) / 2
                        val dst = RectF(0f, 0f, width / 2f + 1f, height.toFloat())
                        c.drawBitmap(cur, Rect(0, 0, half + 1, height), dst, filter)
                        c.save(); c.scale(-1f, 1f, width / 2f, 0f)
                        c.drawBitmap(cur, Rect(0, 0, half + 1, height), dst, filter)
                        c.restore()
                    }
                    FxKind.KALEIDO -> {
                        // The middle of the picture, turning slowly, reflected into four corners.
                        val hw = width / 2f; val hh = height / 2f
                        val q = Bitmap.createBitmap((width + 1) / 2 + 1, (height + 1) / 2 + 1, Bitmap.Config.ARGB_8888)
                        Canvas(q).apply {
                            rotate((timeMs / 1000f) * 12f * s, hw / 2, hh / 2)
                            drawBitmap(cur, Rect((width * 0.15f).toInt(), (height * 0.15f).toInt(), (width * 0.85f).toInt(), (height * 0.85f).toInt()), RectF(-hw * 0.08f, -hh * 0.08f, hw * 1.08f, hh * 1.08f), filter)
                        }
                        listOf(1f to 1f, -1f to 1f, 1f to -1f, -1f to -1f).forEach { (sx, sy) ->
                            c.save(); c.scale(sx, sy, hw, hh); c.drawBitmap(q, null, RectF(0f, 0f, hw + 1f, hh + 1f), filter); c.restore()
                        }
                        q.recycle()
                    }
                    else -> c.drawBitmap(cur, 0f, 0f, null)
                }
                cur = dst
            }
            if (cur === tmp) Canvas(b).drawBitmap(tmp, 0f, 0f, null)
            return b
        } finally { tmp.recycle() }
    }

    // ---- Light and overlays: pure functions of time, so the preview and the export draw the same thing. -----

    /** Warm light washing in from the edges, drifting slowly. */
    private fun lightLeak(out: Canvas, s: Float, t: Long) {
        val p = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN) }
        val r = max(width, height) * 0.7f
        val a1 = (sin(t / 1300.0) * 0.5 + 0.5).toFloat()
        val a2 = (sin(t / 1700.0 + 2) * 0.5 + 0.5).toFloat()
        p.shader = RadialGradient(width * (-0.1f + 0.4f * a1), height * (0.15f + 0.3f * a2), r,
            intArrayOf(Color.argb((190 * s).toInt(), 255, 120, 40), Color.argb((80 * s).toInt(), 255, 60, 30), Color.TRANSPARENT), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        out.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p)
        p.shader = RadialGradient(width * (1.1f - 0.3f * a2), height * (0.9f - 0.3f * a1), r * 0.8f,
            intArrayOf(Color.argb((150 * s).toInt(), 255, 200, 110), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
        out.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p)
    }

    /** Soft out-of-focus lights floating up. */
    private fun bokeh(out: Canvas, s: Float, t: Long) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN) }
        val n = (8 + s * 16).toInt()
        val unit = min(width, height)
        for (i in 0 until n) {
            val rnd = java.util.Random(i * 104729L + 7)
            val r = unit * (0.03f + rnd.nextFloat() * 0.07f)
            val speed = 0.01f + rnd.nextFloat() * 0.03f // of the height per second
            val x = rnd.nextFloat() * width + sin(t / 2000.0 + i).toFloat() * unit * 0.03f
            val y = wrap(rnd.nextFloat() * height - t / 1000f * speed * height, -r, height + r)
            val warm = rnd.nextBoolean()
            val col = if (warm) Color.rgb(255, 214, 160) else Color.rgb(220, 235, 255)
            val a = ((0.25f + 0.35f * rnd.nextFloat()) * s * (0.7f + 0.3f * sin(t / 600.0 + i * 1.7).toFloat()) * 255).toInt().coerceIn(0, 255)
            p.shader = RadialGradient(x, y, r, intArrayOf(Color.argb(a, Color.red(col), Color.green(col), Color.blue(col)), Color.argb(a * 3 / 4, Color.red(col), Color.green(col), Color.blue(col)), Color.TRANSPARENT), floatArrayOf(0f, 0.8f, 1f), Shader.TileMode.CLAMP)
            out.drawCircle(x, y, r, p)
        }
    }

    private fun snow(out: Canvas, s: Float, t: Long) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val n = (40 + s * 140).toInt()
        val unit = min(width, height)
        for (i in 0 until n) {
            val rnd = java.util.Random(i * 7919L + 3)
            val depth = 0.3f + rnd.nextFloat() * 0.7f // near flakes are bigger, faster
            val r = unit * 0.004f * (0.6f + depth * 1.6f)
            val y = wrap(rnd.nextFloat() * height + t / 1000f * height * 0.12f * depth, -r, height + r)
            val x = wrap(rnd.nextFloat() * width + sin(t / 900.0 * depth + i).toFloat() * unit * 0.02f, -r, width + r)
            p.alpha = (255 * (0.45f + 0.55f * depth)).toInt()
            out.drawCircle(x, y, r, p)
        }
    }

    private fun rain(out: Canvas, s: Float, t: Long) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; strokeWidth = max(1f, width / 540f); strokeCap = Paint.Cap.ROUND }
        out.drawColor(Color.argb((40 * s).toInt(), 10, 20, 30)) // a little gloom
        val n = (60 + s * 160).toInt()
        val len = height * 0.05f
        for (i in 0 until n) {
            val rnd = java.util.Random(i * 6151L + 11)
            val depth = 0.4f + rnd.nextFloat() * 0.6f
            val y = wrap(rnd.nextFloat() * height + t / 1000f * height * 1.6f * depth, -len, height + len)
            val x = wrap(rnd.nextFloat() * width + y * 0.12f, 0f, width.toFloat())
            p.alpha = (110 * depth * (0.5f + s * 0.5f)).toInt()
            out.drawLine(x, y, x - len * 0.12f * depth, y - len * depth, p)
        }
    }

    private fun confetti(out: Canvas, s: Float, t: Long) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val n = (30 + s * 90).toInt()
        val unit = min(width, height)
        for (i in 0 until n) {
            val rnd = java.util.Random(i * 4441L + 5)
            val w = unit * (0.012f + rnd.nextFloat() * 0.012f)
            val y = wrap(rnd.nextFloat() * height + t / 1000f * height * (0.15f + rnd.nextFloat() * 0.15f), -w * 2, height + w * 2)
            val x = rnd.nextFloat() * width + sin(t / 500.0 + i).toFloat() * unit * 0.03f
            val spin = t / 1000f * (200f + rnd.nextFloat() * 400f) + rnd.nextFloat() * 360f
            p.color = CONFETTI[i % CONFETTI.size]
            out.save(); out.translate(x, y); out.rotate(spin)
            out.scale(1f, kotlin.math.abs(kotlin.math.cos(spin / 57.3f)).coerceAtLeast(0.15f)) // turning over
            out.drawRect(-w / 2, -w / 4, w / 2, w / 4, p)
            out.restore()
        }
    }

    /** Little four-point stars that twinkle in and out across the frame. */
    private fun sparkles(out: Canvas, s: Float, t: Long) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val n = (10 + s * 26).toInt()
        val unit = min(width, height)
        for (i in 0 until n) {
            val life = 1400L
            val off = (i * 977L) % life
            val cycle = (t + off) / life
            val ph = ((t + off) % life) / life.toFloat()
            val rnd = java.util.Random(i * 31L + cycle * 1013L)
            val x = rnd.nextFloat() * width; val y = rnd.nextFloat() * height
            val k = sin(ph * PI).toFloat()
            val r = unit * (0.012f + rnd.nextFloat() * 0.02f) * k
            if (r < 0.5f) continue
            p.alpha = (255 * k).toInt()
            star(out, x, y, r, p)
        }
    }

    private fun star(c: Canvas, x: Float, y: Float, r: Float, p: Paint) {
        val path = android.graphics.Path()
        val n = r * 0.18f
        path.moveTo(x, y - r); path.quadTo(x + n, y - n, x + r, y); path.quadTo(x + n, y + n, x, y + r)
        path.quadTo(x - n, y + n, x - r, y); path.quadTo(x - n, y - n, x, y - r); path.close()
        c.drawPath(path, p)
        c.drawCircle(x, y, r * 0.22f, p.apply { alpha = alpha / 2 })
    }

    /** Hearts drifting up from the bottom, swaying, fading near the top. */
    private fun hearts(out: Canvas, s: Float, t: Long) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val n = (6 + s * 18).toInt()
        val unit = min(width, height)
        for (i in 0 until n) {
            val rnd = java.util.Random(i * 2287L + 9)
            val size = unit * (0.03f + rnd.nextFloat() * 0.04f)
            val speed = 0.12f + rnd.nextFloat() * 0.12f
            val y = wrap(height + size - (rnd.nextFloat() * height + t / 1000f * height * speed), -size, height + size)
            val x = rnd.nextFloat() * width + sin(t / 700.0 + i * 1.3).toFloat() * unit * 0.04f
            p.color = HEARTS[i % HEARTS.size]
            p.alpha = (230 * (y / height).coerceIn(0f, 1f).let { it * (2f - it) }).toInt()
            out.save(); out.translate(x, y); out.rotate(sin(t / 600.0 + i).toFloat() * 12f)
            out.drawPath(heart(size), p)
            out.restore()
        }
    }

    private val heartCache = HashMap<Int, android.graphics.Path>()
    private fun heart(size: Float) = heartCache.getOrPut(size.toInt()) {
        android.graphics.Path().apply {
            val w = size; val h = size
            moveTo(0f, h * 0.35f)
            cubicTo(-w * 0.1f, h * 0.2f, -w * 0.5f, h * 0.05f, -w * 0.5f, -h * 0.15f)
            cubicTo(-w * 0.5f, -h * 0.4f, -w * 0.15f, -h * 0.5f, 0f, -h * 0.25f)
            cubicTo(w * 0.15f, -h * 0.5f, w * 0.5f, -h * 0.4f, w * 0.5f, -h * 0.15f)
            cubicTo(w * 0.5f, h * 0.05f, w * 0.1f, h * 0.2f, 0f, h * 0.35f)
            close()
        }
    }

    /** Old film: a dark edge, fine scratches that come and go, dust and a soft flicker (sepia comes from [reshape]). */
    private fun oldFilm(out: Canvas, s: Float, timeMs: Long) {
        val r = max(width, height) * 0.72f
        out.drawRect(0f, 0f, width.toFloat(), height.toFloat(), Paint().apply {
            shader = RadialGradient(width / 2f, height / 2f, r, intArrayOf(Color.TRANSPARENT, Color.argb((170 * s).toInt(), 20, 10, 0)), floatArrayOf(0.5f, 1f), Shader.TileMode.CLAMP)
        })
        val step = timeMs / 80
        val rnd = java.util.Random(step * 3571)
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb((120 * s).toInt(), 240, 230, 210); strokeWidth = max(1f, width / 720f) }
        repeat(rnd.nextInt(3)) {
            val x = rnd.nextFloat() * width
            out.drawLine(x, 0f, x + (rnd.nextFloat() - 0.5f) * width * 0.02f, height.toFloat(), line)
        }
        val dust = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb((150 * s).toInt(), 30, 20, 10) }
        repeat(rnd.nextInt(5)) { out.drawCircle(rnd.nextFloat() * width, rnd.nextFloat() * height, max(1f, width / 500f) * (1 + rnd.nextFloat() * 2), dust) }
        grain(out, s * 0.6f, timeMs)
        out.drawColor(Color.argb((rnd.nextFloat() * 26 * s).toInt(), 0, 0, 0))
    }

    private fun wrap(v: Float, lo: Float, hi: Float): Float { val span = hi - lo; return lo + (((v - lo) % span) + span) % span }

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
                FxKind.SPOTLIGHT -> { background(c, pic, 0f, 0f, if (mask != null) 0.9f else 0.5f); person() }
                FxKind.OUTLINE -> { c.drawBitmap(pic, 0f, 0f, null); if (mask != null) outline(c, mask, full, 1f); person() }
                else -> { c.drawBitmap(pic, 0f, 0f, null); c.drawColor(Color.argb(70, 0, 0, 0)); if (mask != null) glow(c, mask, full, 1f, 0); person() }
            }
        } else {
            val t = when (kind) { FxKind.FLASH -> 160L; FxKind.SHAKE -> 900L; FxKind.ZOOM_PULSE -> 120L; FxKind.PUSH_IN -> 2000L; FxKind.SPARKLES -> 700L; else -> 1200L }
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

    fun release() {
        listOf(small, glowSmall, grain, outlineSmall, pre, pixSmall).forEach { it?.recycle() }
        small = null; glowSmall = null; grain = null; outlineSmall = null; pre = null; pixSmall = null
    }

    private companion object {
        val RESHAPE = setOf(FxKind.OLD_FILM, FxKind.PIXELATE, FxKind.MIRROR, FxKind.KALEIDO)
        val CONFETTI = intArrayOf(0xFFFFFFFF.toInt(), 0xFFFFD54F.toInt(), 0xFFFF7A7A.toInt(), 0xFF7AD7FF.toInt(), 0xFF8BE38B.toInt(), 0xFFFFA65C.toInt())
        val HEARTS = intArrayOf(0xFFFF4D6D.toInt(), 0xFFFF8FA3.toInt(), 0xFFFFFFFF.toInt())
    }
}
