package com.hinterlay.app.video

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.net.Uri
import com.hinterlay.app.editor.FontChoice
import com.hinterlay.app.editor.FontWeightChoice
import com.hinterlay.app.editor.TextLayer
import com.hinterlay.app.render.Compositor
import com.hinterlay.app.render.SubjectDetector
import java.util.Calendar
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Story looks: 1 to 6 photos become a finished 9:16 story in one tap, inside the video editor. Nothing here is a
 * new kind of thing: the look is a still background clip plus ordinary picture and text items on the timeline,
 * so the user moves, resizes, retypes, animates and deletes them exactly like anything else they add.
 *
 * The trick the looks are built around: each framed photo is drawn with the person's cut-out again on top of the
 * frame's upper edge, so heads and hands break out of the circle or polaroid ("pop out"). The photo and its
 * pop-out are one picture, so they can never slide apart when the user moves it.
 */
enum class StoryLook(val label: String) { US("Us"), TRIP("Trip"), MOOD("Mood"), RECAP("Recap") }

/** A picked photo, upright, and its subject cut-out (same size, transparent elsewhere) or null when none was found. */
class StoryPhoto(val photo: Bitmap, val cut: Bitmap?)

/** A piece placed on the story: centre ([x], [y]) and width as parts of the frame, turned by [rotation] degrees. */
class StoryPiece(val picture: Bitmap, val x: Float, val y: Float, val width: Float, val rotation: Float, val delayMs: Long, val label: String)

/** Words on the story: a real text item, so the user retypes them like any text. */
class StoryWord(val style: TextLayer, val delayMs: Long)

class StoryPlan(val look: StoryLook, val background: Bitmap, val pieces: List<StoryPiece>, val words: List<StoryWord>)

object StoryLooks {

    const val W = 1080
    const val H = 1920
    /** A story slide lasts this long; the pieces come in one by one over its first 1.5 s. */
    const val LENGTH_MS = 6000L
    const val MAX_PHOTOS = 6

    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val INK = 0xFF111111.toInt()

    enum class Shape { CIRCLE, ROUNDED, ARCH, POLAROID }

    // ---- Photos -----------------------------------------------------------------------------------------

    /** Reads the photos (long side up to 1280 px) and finds the subject in each, on the phone. */
    suspend fun load(context: Context, uris: List<Uri>): List<StoryPhoto> {
        val detector = SubjectDetector()
        try {
            return uris.take(MAX_PHOTOS).mapNotNull { uri ->
                val bmp = VideoProbe.photo(context, uri, 1280) ?: return@mapNotNull null
                val cut = runCatching { detector.extract(bmp) {} }.getOrNull()
                StoryPhoto(bmp, cut)
            }
        } finally { detector.close() }
    }

    // ---- The looks --------------------------------------------------------------------------------------

    /** Lays out [look] for [photos]. [song] = words for the music card (blank = no card). */
    fun plan(look: StoryLook, photos: List<StoryPhoto>, song: String, now: Calendar = Calendar.getInstance()): StoryPlan {
        val month = now.getDisplayName(Calendar.MONTH, Calendar.LONG, Locale.getDefault()) ?: ""
        val day = now.getDisplayName(Calendar.DAY_OF_WEEK, Calendar.LONG, Locale.getDefault()) ?: ""
        val pieces = mutableListOf<StoryPiece>()
        val words = mutableListOf<StoryWord>()
        var delay = 0L
        fun piece(p: StoryPhoto, shape: Shape, x: Float, y: Float, w: Float, rot: Float, ring: Int = WHITE, i: Int) {
            pieces += StoryPiece(framed(p, shape, ring), x, y, w, rot, delay, "Photo ${i + 1}"); delay += 220
        }
        fun word(text: String, font: FontChoice, color: Int, size: Float, x: Float, y: Float, rot: Float = 0f, weight: FontWeightChoice = FontWeightChoice.BOLD, spacing: Float = 0f) {
            words += StoryWord(TextLayer(id = 0, text = text, font = font, weight = weight, color = color, sizeRel = size, x = x, y = y,
                rotation = rot, letterSpacing = spacing, behindSubject = false), delay); delay += 180
        }
        val bg: Bitmap
        when (look) {
            StoryLook.US -> {
                bg = paper(0xFFF4EDE4.toInt(), 0xFFE9DDD0.toInt())
                val ps = photos.take(3)
                val slots = when (ps.size) {
                    1 -> listOf(floatArrayOf(0.5f, 0.47f, 0.80f, 0f))
                    2 -> listOf(floatArrayOf(0.34f, 0.35f, 0.60f, -5f), floatArrayOf(0.66f, 0.64f, 0.60f, 5f))
                    else -> listOf(floatArrayOf(0.31f, 0.27f, 0.48f, -5f), floatArrayOf(0.69f, 0.47f, 0.48f, 5f), floatArrayOf(0.33f, 0.675f, 0.46f, -3f))
                }
                word("us", FontChoice.GREAT_VIBES, INK, 0.30f, 0.74f, 0.11f, -8f, FontWeightChoice.REGULAR)
                ps.forEachIndexed { i, p -> val s = slots[i]; piece(p, Shape.CIRCLE, s[0], s[1], s[2], s[3], i = i) }
                if (song.isNotBlank()) { pieces += StoryPiece(musicCard(song, photos.first(), light = true), 0.5f, 0.895f, 0.84f, 0f, delay, "Song"); delay += 220 }
            }
            StoryLook.TRIP -> {
                bg = paper(0xFFDDE7EE.toInt(), 0xFFC9D8E3.toInt())
                val ps = photos.take(4)
                val slots = when (ps.size) {
                    1 -> listOf(floatArrayOf(0.5f, 0.46f, 0.78f, -3f))
                    2 -> listOf(floatArrayOf(0.38f, 0.33f, 0.62f, -6f), floatArrayOf(0.62f, 0.64f, 0.62f, 5f))
                    3 -> listOf(floatArrayOf(0.32f, 0.28f, 0.52f, -7f), floatArrayOf(0.69f, 0.47f, 0.52f, 6f), floatArrayOf(0.35f, 0.68f, 0.52f, -4f))
                    else -> listOf(floatArrayOf(0.29f, 0.27f, 0.47f, -7f), floatArrayOf(0.71f, 0.33f, 0.47f, 6f), floatArrayOf(0.30f, 0.62f, 0.47f, 4f), floatArrayOf(0.70f, 0.68f, 0.47f, -5f))
                }
                ps.forEachIndexed { i, p -> val s = slots[i]; piece(p, Shape.POLAROID, s[0], s[1], s[2], s[3], i = i) }
                word("${month.lowercase()} days", FontChoice.CAVEAT, INK, 0.15f, 0.5f, 0.885f, -3f)
                if (song.isNotBlank()) { pieces += StoryPiece(musicCard(song, photos.first(), light = true), 0.5f, 0.08f, 0.78f, 0f, delay, "Song"); delay += 220 }
            }
            StoryLook.MOOD -> {
                bg = blurred(photos.first().photo)
                piece(photos.first(), Shape.ARCH, 0.5f, 0.45f, 0.74f, 0f, i = 0)
                photos.drop(1).take(2).forEachIndexed { i, p ->
                    piece(p, Shape.CIRCLE, if (i == 0) 0.2f else 0.8f, 0.70f, 0.30f, if (i == 0) -6f else 6f, i = i + 1)
                }
                pieces += StoryPiece(toggle("${day.uppercase()} MOOD"), 0.5f, 0.085f, 0.62f, 0f, delay, "Switch"); delay += 220
                if (song.isNotBlank()) { pieces += StoryPiece(musicCard(song, photos.first(), light = false), 0.5f, 0.895f, 0.84f, 0f, delay, "Song"); delay += 220 }
                else word(String.format(Locale.getDefault(), "%1\$td · %1\$tm · %1\$tY", now), FontChoice.SPACE_GROTESK, WHITE, 0.05f, 0.5f, 0.9f, spacing = 0.2f)
            }
            StoryLook.RECAP -> {
                bg = paper(0xFF141414.toInt(), 0xFF222222.toInt())
                word(month, FontChoice.INSTRUMENT_SERIF, WHITE, 0.2f, 0.5f, 0.085f, weight = FontWeightChoice.REGULAR)
                word("RECAP", FontChoice.SPACE_GROTESK, 0xB3FFFFFF.toInt(), 0.05f, 0.5f, 0.155f, spacing = 0.5f)
                val ps = photos.take(6)
                val cols = if (ps.size <= 2) 1 else 2
                val rows = (ps.size + cols - 1) / cols
                val cellW = if (cols == 1) 0.62f else 0.44f
                val top = 0.22f; val bottom = if (song.isNotBlank()) 0.82f else 0.94f
                val rowH = (bottom - top) / rows
                ps.forEachIndexed { i, p ->
                    val c = i % cols; val r = i / cols
                    val x = if (cols == 1) 0.5f else if (c == 0) 0.28f else 0.72f
                    val w = min(cellW, rowH * H / W * 0.72f) // keep each box inside its row
                    piece(p, Shape.ROUNDED, x, top + rowH * (r + 0.5f), w, if (i % 2 == 0) -2f else 2f, i = i)
                }
                if (song.isNotBlank()) { pieces += StoryPiece(musicCard(song, photos.first(), light = false), 0.5f, 0.905f, 0.84f, 0f, delay, "Song"); delay += 220 }
            }
        }
        return StoryPlan(look, bg, pieces, words)
    }

    /** The finished story as one still (every piece in), [w] px wide: the look's tile in the picker. */
    fun preview(plan: StoryPlan, w: Int): Bitmap {
        val h = (w * H.toFloat() / W).roundToInt()
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        c.drawBitmap(plan.background, null, RectF(0f, 0f, w.toFloat(), h.toFloat()), paint)
        // Pieces and words go through the same layout as the video renderer (centre + width), in the timeline's order.
        for (p in plan.pieces) {
            val pw = p.width * w; val ph = pw * p.picture.height / p.picture.width
            c.save(); c.rotate(p.rotation, p.x * w, p.y * h)
            c.drawBitmap(p.picture, null, RectF(p.x * w - pw / 2, p.y * h - ph / 2, p.x * w + pw / 2, p.y * h + ph / 2), paint)
            c.restore()
        }
        for (wd in plan.words) Compositor.drawLayer(c, wd.style, w, h)
        return out
    }

    // ---- Pieces -----------------------------------------------------------------------------------------

    /**
     * A photo in [shape] with a white edge and a soft shadow, the subject breaking out over the top edge. The photo
     * is zoomed and placed so the person fills the frame and their head rises above it; with no subject found it is
     * simply centred (no pop-out).
     */
    fun framed(p: StoryPhoto, shape: Shape, ring: Int = WHITE, s: Int = 720): Bitmap {
        val pad = s * 0.06f
        val head = if (p.cut != null) s * 0.34f else pad
        val boxH = if (shape == Shape.ARCH) s * 1.3f else s.toFloat()
        val polaroid = shape == Shape.POLAROID
        val m = if (polaroid) s * 0.055f else 0f
        val paper = RectF(pad, head, pad + s, head + (if (polaroid) s * 1.2f else boxH))
        val box = if (polaroid) RectF(paper.left + m, paper.top + m, paper.right - m, paper.top + m + (s - 2 * m)) else RectF(paper)
        val cw = (s + pad * 2).roundToInt()
        val ch = (paper.bottom + pad).roundToInt()
        val out = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        val outline = when (shape) {
            Shape.CIRCLE -> Path().apply { addOval(box, Path.Direction.CW) }
            Shape.ROUNDED -> Path().apply { addRoundRect(box, s * 0.07f, s * 0.07f, Path.Direction.CW) }
            Shape.ARCH -> Path().apply {
                moveTo(box.left, box.bottom); lineTo(box.left, box.top + box.width() / 2)
                arcTo(RectF(box.left, box.top, box.right, box.top + box.width()), 180f, 180f)
                lineTo(box.right, box.bottom); close()
            }
            Shape.POLAROID -> Path().apply { addRect(box, Path.Direction.CW) }
        }
        val card = if (polaroid) Path().apply { addRoundRect(paper, s * 0.012f, s * 0.012f, Path.Direction.CW) } else outline

        // A soft shadow, never a hard one.
        c.save(); c.translate(0f, s * 0.018f)
        c.drawPath(card, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33000000; maskFilter = BlurMaskFilter(s * 0.035f, BlurMaskFilter.Blur.NORMAL) })
        c.restore()
        if (polaroid) c.drawPath(card, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFBFAF7.toInt() })

        val place = placement(p, box, head)
        c.save(); c.clipPath(outline); c.drawBitmap(p.photo, place, paint); c.restore()
        if (!polaroid) c.drawPath(outline, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = ring; strokeWidth = s * 0.028f })

        // Pop out: the subject again, over the frame's upper part and above it.
        p.cut?.let { cut ->
            val line = box.top + box.height() * (if (shape == Shape.ARCH) 0.35f else 0.45f)
            c.save(); c.clipRect(0f, 0f, cw.toFloat(), line); c.drawBitmap(cut, place, paint); c.restore()
        }
        if (polaroid) { // a strip of tape over the top edge
            c.save(); c.rotate(-4f, paper.centerX(), paper.top)
            c.drawRect(paper.centerX() - s * 0.16f, paper.top - s * 0.04f, paper.centerX() + s * 0.16f, paper.top + s * 0.05f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xB3EDE3CC.toInt() })
            c.restore()
        }
        // Drop the empty space above the head when the subject doesn't reach that high.
        val top = subjectTop(p, place)?.let { (it - pad).coerceIn(0f, head - pad) } ?: 0f
        return if (top < 4f) out else Bitmap.createBitmap(out, 0, top.roundToInt(), cw, ch - top.roundToInt()).also { out.recycle() }
    }

    /** Where the photo goes: covering [box], zoomed so the subject fills it, head raised into the [head] room above. */
    private fun placement(p: StoryPhoto, box: RectF, head: Float): Matrix {
        val pw = p.photo.width.toFloat(); val ph = p.photo.height.toFloat()
        val cover = max(box.width() / pw, box.height() / ph)
        val sb = p.cut?.let(::alphaBounds)
        var k = cover
        var tx: Float; var ty: Float
        if (sb == null) {
            tx = box.centerX() - pw * k / 2; ty = box.centerY() - ph * k / 2
        } else {
            k = max(cover, min(box.width() * 0.9f / sb.width(), cover * 2.2f))
            tx = box.centerX() - sb.centerX() * k
            ty = (box.top - head * 0.8f) - sb.top * k
        }
        // The photo must still cover the frame.
        // (min/max: when the photo fits the frame exactly, rounding can make the range a hair backwards.)
        fun clamp(v: Float, a: Float, b: Float) = v.coerceIn(min(a, b), max(a, b))
        tx = clamp(tx, box.right - pw * k, box.left); ty = clamp(ty, box.bottom - ph * k, box.top)
        return Matrix().apply { setScale(k, k); postTranslate(tx, ty) }
    }

    private fun subjectTop(p: StoryPhoto, m: Matrix): Float? {
        val b = p.cut?.let(::alphaBounds) ?: return null
        val pts = floatArrayOf(b.centerX(), b.top); m.mapPoints(pts); return pts[1]
    }

    /** Box around the visible pixels of a cut-out (sampled, fast). */
    private fun alphaBounds(b: Bitmap): RectF? {
        val step = max(1, max(b.width, b.height) / 200)
        var l = b.width; var t = b.height; var r = -1; var bo = -1
        val row = IntArray(b.width)
        var y = 0
        while (y < b.height) {
            b.getPixels(row, 0, b.width, 0, y, b.width, 1)
            var x = 0
            while (x < b.width) { if (row[x] ushr 24 > 128) { if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > bo) bo = y }; x += step }
            y += step
        }
        return if (r < 0) null else RectF(l.toFloat(), t.toFloat(), (r + step).toFloat(), (bo + step).toFloat())
    }

    /** A music card drawn by us: a small cover from the user's photo, the words they typed, a progress bar. No logos. */
    fun musicCard(song: String, p: StoryPhoto, light: Boolean): Bitmap {
        val w = 900; val h = 250
        val out = Bitmap.createBitmap(w, h + 30, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val face = if (light) 0xF7FFFFFF.toInt() else 0xE6161616.toInt()
        val ink = if (light) INK else WHITE
        val card = RectF(10f, 6f, w - 10f, h.toFloat())
        c.save(); c.translate(0f, 10f)
        c.drawRoundRect(card, 44f, 44f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x2A000000; maskFilter = BlurMaskFilter(18f, BlurMaskFilter.Blur.NORMAL) })
        c.restore()
        c.drawRoundRect(card, 44f, 44f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = face })
        // Cover: the first photo, centre-cropped into a rounded square.
        val cov = RectF(40f, 36f, 218f, 214f)
        val src = p.photo; val side = min(src.width, src.height)
        c.save(); c.clipPath(Path().apply { addRoundRect(cov, 24f, 24f, Path.Direction.CW) })
        c.drawBitmap(src, android.graphics.Rect((src.width - side) / 2, (src.height - side) / 2, (src.width + side) / 2, (src.height + side) / 2), cov, Paint(Paint.FILTER_BITMAP_FLAG))
        c.restore()
        val lines = song.trim().split("\n", " - ", " – ", " · ", limit = 2).map { it.trim() }
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; textSize = 48f; typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD) }
        c.drawText(ellipsize(lines[0], tp, 600f), 252f, 96f, tp)
        if (lines.size > 1) {
            tp.typeface = android.graphics.Typeface.DEFAULT; tp.textSize = 36f; tp.color = (ink and 0x00FFFFFF) or 0x99000000.toInt()
            c.drawText(ellipsize(lines[1], tp, 600f), 252f, 144f, tp)
        }
        val bar = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 8f; strokeCap = Paint.Cap.ROUND; color = (ink and 0x00FFFFFF) or 0x33000000 }
        c.drawLine(252f, 190f, 760f, 190f, bar)
        bar.color = ink; c.drawLine(252f, 190f, 430f, 190f, bar)
        c.drawCircle(430f, 190f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink })
        // Pause sign on the right.
        val ip = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink }
        c.drawRoundRect(RectF(812f, 96f, 828f, 150f), 6f, 6f, ip); c.drawRoundRect(RectF(842f, 96f, 858f, 150f), 6f, 6f, ip)
        return out
    }

    private fun ellipsize(s: String, p: Paint, max: Float): String {
        if (p.measureText(s) <= max) return s
        var t = s; while (t.isNotEmpty() && p.measureText("$t…") > max) t = t.dropLast(1); return "$t…"
    }

    /** "SUNDAY MOOD" and a switch turned on, on a white pill. */
    fun toggle(label: String): Bitmap {
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK; textSize = 52f; letterSpacing = 0.12f
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD) }
        val tw = tp.measureText(label)
        val w = (tw + 60f + 150f + 50f).roundToInt(); val h = 140
        val out = Bitmap.createBitmap(w + 20, h + 30, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val pill = RectF(10f, 6f, w + 10f, h.toFloat())
        c.save(); c.translate(0f, 10f); c.drawRoundRect(pill, 70f, 70f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x2A000000; maskFilter = BlurMaskFilter(16f, BlurMaskFilter.Blur.NORMAL) }); c.restore()
        c.drawRoundRect(pill, 70f, 70f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xF7FFFFFF.toInt() })
        c.drawText(label, 60f, pill.centerY() + 18f, tp)
        val sw = RectF(pill.right - 50f - 130f, pill.centerY() - 36f, pill.right - 50f, pill.centerY() + 36f)
        c.drawRoundRect(sw, 36f, 36f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK })
        c.drawCircle(sw.right - 36f, sw.centerY(), 28f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = WHITE })
        return out
    }

    // ---- Backgrounds ------------------------------------------------------------------------------------

    private fun paper(top: Int, bottom: Int): Bitmap {
        val b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        Canvas(b).drawPaint(Paint().apply { shader = android.graphics.LinearGradient(0f, 0f, 0f, H.toFloat(), top, bottom, android.graphics.Shader.TileMode.CLAMP) })
        return b
    }

    /** The photo filling the story, heavily softened and darkened so the pieces stand out on it. */
    private fun blurred(photo: Bitmap): Bitmap {
        val small = Bitmap.createBitmap(W / 12, H / 12, Bitmap.Config.ARGB_8888)
        val k = max(small.width.toFloat() / photo.width, small.height.toFloat() / photo.height)
        Canvas(small).drawBitmap(photo, Matrix().apply { setScale(k, k); postTranslate((small.width - photo.width * k) / 2, (small.height - photo.height * k) / 2) }, Paint(Paint.FILTER_BITMAP_FLAG))
        val out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        // Scaling a tiny picture up with filtering is a cheap, smooth blur; twice for softer edges.
        val mid = Bitmap.createScaledBitmap(small, W / 4, H / 4, true)
        c.drawBitmap(mid, null, RectF(0f, 0f, W.toFloat(), H.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
        c.drawColor(0x59000000)
        small.recycle(); mid.recycle()
        return out
    }
}
