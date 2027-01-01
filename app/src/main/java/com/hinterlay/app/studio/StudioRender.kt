package com.hinterlay.app.studio

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.BlendMode
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Region
import android.graphics.Shader
import android.util.LruCache
import com.hinterlay.app.render.Compositor
import com.hinterlay.app.render.PhotoFx
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The one Studio renderer: the board, thumbnails, exports and (later) video frames all draw through
 * [renderFrame], so what the user sees is what they get. Frames are drawn into a software bitmap, because
 * background blur needs to read what is already drawn beneath a shape.
 */
object StudioRender {

    /** Draws [frame] at [scale] (1 = the frame's own pixels). [transparent] leaves out the background. */
    fun renderFrame(frame: Frame, scale: Float, transparent: Boolean = false): Bitmap {
        val w = (frame.w * scale).roundToInt().coerceAtLeast(1)
        val h = (frame.h * scale).roundToInt().coerceAtLeast(1)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.scale(scale, scale)
        if (!transparent) frame.background?.let { bg ->
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val full = Path().apply { addRect(0f, 0f, frame.w.toFloat(), frame.h.toFloat(), Path.Direction.CW) }
            paintFill(p, bg, RectF(0f, 0f, frame.w.toFloat(), frame.h.toFloat()))
            c.drawPath(full, p)
        }
        frame.nodes.forEach { drawNode(c, out, scale, it) }
        return out
    }

    // ---- Geometry --------------------------------------------------------------------------------------

    /** The node's outline in frame coordinates, rotation included. Lines are their stroke outline. */
    fun path(n: Node): Path {
        val p = Path()
        when (n.kind) {
            NodeKind.Rect -> {
                val r = n.radii.map { it.coerceIn(0f, min(n.w, n.h) / 2f) }
                p.addRoundRect(RectF(n.x, n.y, n.x + n.w, n.y + n.h),
                    floatArrayOf(r[0], r[0], r[1], r[1], r[2], r[2], r[3], r[3]), Path.Direction.CW)
            }
            NodeKind.Ellipse -> p.addOval(RectF(n.x, n.y, n.x + n.w, n.y + n.h), Path.Direction.CW)
            NodeKind.Line -> {
                p.moveTo(n.x, n.cy); p.lineTo(n.x + n.w, n.cy)
                if (n.arrowEnd) {
                    val s = max(12f, (n.stroke?.width ?: 4f) * 3f)
                    p.moveTo(n.x + n.w - s, n.cy - s * 0.7f); p.lineTo(n.x + n.w, n.cy); p.lineTo(n.x + n.w - s, n.cy + s * 0.7f)
                }
            }
            NodeKind.Polygon, NodeKind.Star -> {
                val pts = if (n.kind == NodeKind.Star) n.sides.coerceIn(3, 24) * 2 else n.sides.coerceIn(3, 24)
                for (i in 0 until pts) {
                    val a = -PI / 2 + i * 2 * PI / pts
                    val k = if (n.kind == NodeKind.Star && i % 2 == 1) n.inner.coerceIn(0.05f, 1f) else 1f
                    val px = n.cx + (cos(a) * n.w / 2f * k).toFloat()
                    val py = n.cy + (sin(a) * n.h / 2f * k).toFloat()
                    if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
                }
                p.close()
            }
            NodeKind.Text -> textPath(n, p)
            NodeKind.Group -> n.children.filter { it.visible }.forEach { p.addPath(path(it)) }
            NodeKind.Boolean -> {
                val parts = n.children.filter { it.visible }
                if (parts.isNotEmpty()) {
                    p.set(solid(parts.first()))
                    val op = when (n.op) {
                        BoolOp.Union -> Path.Op.UNION
                        BoolOp.Subtract -> Path.Op.DIFFERENCE
                        BoolOp.Intersect -> Path.Op.INTERSECT
                        BoolOp.Exclude -> Path.Op.XOR
                    }
                    parts.drop(1).forEach { p.op(solid(it), op) }
                }
            }
        }
        if (n.rotation != 0f && n.kind != NodeKind.Group && n.kind != NodeKind.Boolean) {
            p.transform(Matrix().apply { setRotate(n.rotation, n.cx, n.cy) })
        }
        return p
    }

    /** A shape as an area (a line becomes its stroke's outline), so booleans work on every kind. */
    private fun solid(n: Node): Path {
        if (n.kind != NodeKind.Line) return path(n)
        val out = Path()
        val sp = Paint().apply { style = Paint.Style.STROKE; strokeWidth = n.stroke?.width ?: 4f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        sp.getFillPath(path(n), out)
        return out
    }

    private fun textPaint(n: Node) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Compositor.typeface(n.font, n.weight, false)
        textSize = n.fontSize
        letterSpacing = n.spacing
    }

    /** Text as outlines (so fills, gradients, strokes and booleans treat it like any shape), laid out in its box. */
    private fun textPath(n: Node, into: Path) {
        val tp = textPaint(n)
        val lines = n.text.ifEmpty { " " }.split('\n')
        val lh = n.fontSize * n.lineHeight
        val fm = tp.fontMetrics
        val blockH = lh * (lines.size - 1) + (fm.descent - fm.ascent)
        var baseline = n.cy - blockH / 2f - fm.ascent
        val one = Path()
        lines.forEach { line ->
            val lw = tp.measureText(line)
            val x = when (n.align) {
                TextAlign.Left -> n.x
                TextAlign.Center -> n.cx - lw / 2f
                TextAlign.Right -> n.x + n.w - lw
            }
            one.reset()
            tp.getTextPath(line, 0, line.length, x, baseline, one)
            into.addPath(one)
            baseline += lh
        }
    }

    /** The size a text box needs for its words (width of the longest line, height of all lines). */
    fun measureText(n: Node): Pair<Float, Float> {
        val tp = textPaint(n)
        val lines = n.text.ifEmpty { " " }.split('\n')
        val fm = tp.fontMetrics
        val w = lines.maxOf { tp.measureText(it) }
        return w + n.fontSize * 0.1f to n.fontSize * n.lineHeight * (lines.size - 1) + (fm.descent - fm.ascent)
    }

    fun bounds(n: Node): RectF = RectF().also { path(n).computeBounds(it, true) }.let { b ->
        if (b.isEmpty && n.kind != NodeKind.Line) RectF(n.x, n.y, n.x + n.w, n.y + n.h) else b
    }

    /** True when the point (frame px) is on the node: inside its shape, or within [slop] of a thin one. */
    fun hit(n: Node, x: Float, y: Float, slop: Float): Boolean {
        val b = bounds(n)
        if (!RectF(b).apply { inset(-slop, -slop) }.contains(x, y)) return false
        if (n.kind == NodeKind.Line || n.kind == NodeKind.Text || b.width() < slop * 3 || b.height() < slop * 3) return true
        val clip = Region(b.left.toInt() - 2, b.top.toInt() - 2, b.right.toInt() + 2, b.bottom.toInt() + 2)
        val r = Region().apply { setPath(path(n), clip) }
        // A shape with no fill is grabbed by its edge; inside still counts near the edge.
        return r.contains(x.toInt(), y.toInt()) || Region().apply {
            setPath(Path().apply { addCircle(x, y, slop, Path.Direction.CW) }, clip)
            op(r, Region.Op.INTERSECT)
        }.isEmpty.not()
    }

    // ---- Painting --------------------------------------------------------------------------------------

    private fun drawNode(c: Canvas, target: Bitmap, scale: Float, n: Node) {
        if (!n.visible) return
        if (n.kind == NodeKind.Group) {
            val layer = if (n.opacity < 1f) c.saveLayerAlpha(null, (n.opacity * 255).roundToInt()) else c.save()
            n.children.forEach { drawNode(c, target, scale, it) }
            c.restoreToCount(layer)
            return
        }
        val shape = path(n)
        val box = RectF(n.x, n.y, n.x + n.w, n.y + n.h)
        val fx = n.effects.filter { it.visible }

        // Shadows first, under the shape.
        fx.filter { it.kind == EffectKind.Shadow }.forEach { e ->
            val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = e.color
                if (e.radius > 0.5f) maskFilter = BlurMaskFilter(e.radius, BlurMaskFilter.Blur.NORMAL)
                alpha = (android.graphics.Color.alpha(e.color) * n.opacity).roundToInt()
            }
            c.save(); c.translate(e.dx, e.dy)
            if (n.kind == NodeKind.Line) { sp.style = Paint.Style.STROKE; sp.strokeWidth = n.stroke?.width ?: 4f; sp.strokeCap = Paint.Cap.ROUND }
            c.drawPath(shape, sp)
            c.restore()
        }

        // Background blur: blur what is already drawn under the shape, inside the shape (glass).
        fx.firstOrNull { it.kind == EffectKind.BackgroundBlur }?.let { e -> backgroundBlur(c, target, scale, shape, e.radius) }

        val layerBlur = fx.firstOrNull { it.kind == EffectKind.Blur }
        val noise = fx.firstOrNull { it.kind == EffectKind.Noise }
        val body: (Canvas) -> Unit = { cv -> paintBody(cv, n, shape, box, noise) }

        if (layerBlur != null && layerBlur.radius > 0.5f) {
            drawBlurred(c, target, scale, layerBlur.radius, n.opacity, body)
        } else if (n.opacity < 1f) {
            val l = c.saveLayerAlpha(null, (n.opacity * 255).roundToInt()); body(c); c.restoreToCount(l)
        } else body(c)
    }

    private fun paintBody(c: Canvas, n: Node, shape: Path, box: RectF, noise: Effect?) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        if (n.kind != NodeKind.Line) n.fills.filter { it.visible }.forEach { f ->
            p.reset(); p.isAntiAlias = true; p.isFilterBitmap = true
            paintFill(p, f, RectF(bounds(n)).takeIf { n.kind == NodeKind.Text || n.kind == NodeKind.Boolean } ?: box)
            c.drawPath(shape, p)
        }
        if (noise != null && noise.amount > 0f && n.kind != NodeKind.Line) {
            c.save(); c.clipPath(shape)
            c.drawPaint(Paint().apply { shader = BitmapShader(noiseTile(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT); alpha = (noise.amount * 255).roundToInt().coerceIn(0, 255); blendMode = BlendMode.OVERLAY })
            c.restore()
        }
        n.stroke?.takeIf { it.visible && it.width > 0f }?.let { s -> drawStroke(c, n, shape, s) }
    }

    private fun drawStroke(c: Canvas, n: Node, shape: Path, s: Stroke) {
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = s.color
            strokeCap = if (s.round) Paint.Cap.ROUND else Paint.Cap.BUTT
            strokeJoin = if (s.round) Paint.Join.ROUND else Paint.Join.MITER
            if (s.dash > 0f) pathEffect = DashPathEffect(floatArrayOf(s.dash, s.dash * 0.8f), 0f)
        }
        val closed = n.kind != NodeKind.Line
        when {
            !closed || s.align == StrokeAlign.Center -> { sp.strokeWidth = s.width; c.drawPath(shape, sp) }
            s.align == StrokeAlign.Inside -> { c.save(); c.clipPath(shape); sp.strokeWidth = s.width * 2; c.drawPath(shape, sp); c.restore() }
            else -> { c.save(); c.clipOutPath(shape); sp.strokeWidth = s.width * 2; c.drawPath(shape, sp); c.restore() }
        }
    }

    /** Sets [p] up to paint [f] across [box] (gradients run across the box; images cover it). */
    fun paintFill(p: Paint, f: Fill, box: RectF) {
        p.style = Paint.Style.FILL
        val a = f.opacity.coerceIn(0f, 1f)
        when (f.kind) {
            FillKind.Solid -> { p.color = f.color; p.alpha = (android.graphics.Color.alpha(f.color) * a).roundToInt() }
            FillKind.Linear -> {
                val rad = Math.toRadians(f.angle.toDouble())
                val dx = (cos(rad) * box.width() / 2).toFloat(); val dy = (sin(rad) * box.height() / 2).toFloat()
                p.shader = LinearGradient(box.centerX() - dx, box.centerY() - dy, box.centerX() + dx, box.centerY() + dy, f.color, f.color2, Shader.TileMode.CLAMP)
                p.alpha = (255 * a).roundToInt()
            }
            FillKind.Radial -> {
                p.shader = RadialGradient(box.centerX(), box.centerY(), max(1f, max(box.width(), box.height()) / 2f), f.color, f.color2, Shader.TileMode.CLAMP)
                p.alpha = (255 * a).roundToInt()
            }
            FillKind.Image -> {
                val bmp = f.image?.let(::image)
                if (bmp == null) { p.color = 0xFFBDBDBD.toInt(); return }
                val k = max(box.width() / bmp.width, box.height() / bmp.height) // cover the box, centred
                val m = Matrix().apply {
                    setScale(k, k)
                    postTranslate(box.left + (box.width() - bmp.width * k) / 2f, box.top + (box.height() - bmp.height * k) / 2f)
                }
                p.shader = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(m) }
                p.alpha = (255 * a).roundToInt()
            }
        }
    }

    // ---- Blur helpers ------------------------------------------------------------------------------------

    /** Blurs the pixels under [shape] (already drawn) and puts them back inside the shape. */
    private fun backgroundBlur(c: Canvas, target: Bitmap, scale: Float, shape: Path, radius: Float) {
        val b = RectF().also { shape.computeBounds(it, true) }
        val pad = radius * 2
        val px = Rect(((b.left - pad) * scale).toInt(), ((b.top - pad) * scale).toInt(), ((b.right + pad) * scale).toInt(), ((b.bottom + pad) * scale).toInt())
        if (!px.intersect(0, 0, target.width, target.height) || px.width() < 2 || px.height() < 2) return
        val piece = Bitmap.createBitmap(target, px.left, px.top, px.width(), px.height())
        val blurred = blurBitmap(piece, radius * scale)
        c.save(); c.clipPath(shape)
        c.drawBitmap(blurred, null, RectF(px.left / scale, px.top / scale, px.right / scale, px.bottom / scale), Paint(Paint.FILTER_BITMAP_FLAG))
        c.restore()
    }

    /** Draws [body] into its own layer, blurs that layer and puts it on [c] with [opacity]. */
    private fun drawBlurred(c: Canvas, target: Bitmap, scale: Float, radius: Float, opacity: Float, body: (Canvas) -> Unit) {
        val layer = Bitmap.createBitmap(target.width, target.height, Bitmap.Config.ARGB_8888)
        val lc = Canvas(layer); lc.scale(scale, scale)
        body(lc)
        val blurred = blurBitmap(layer, radius * scale)
        c.save(); c.scale(1f / scale, 1f / scale)
        c.drawBitmap(blurred, null, Rect(0, 0, target.width, target.height), Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = (opacity * 255).roundToInt() })
        c.restore()
    }

    /** A soft blur of [src] by [radius] px: shrink, box-blur, stretch back (fast even for big radii). */
    fun blurBitmap(src: Bitmap, radius: Float): Bitmap {
        if (radius < 1f) return src
        val down = (radius / 6f).coerceIn(1f, 8f)
        val sw = (src.width / down).roundToInt().coerceAtLeast(1); val sh = (src.height / down).roundToInt().coerceAtLeast(1)
        val small = Bitmap.createScaledBitmap(src, sw, sh, true)
        val px = IntArray(sw * sh); small.getPixels(px, 0, sw, 0, 0, sw, sh)
        val r = (radius / down / 2f).roundToInt().coerceAtLeast(1)
        val out = PhotoFx.blur(px, sw, sh, r)
        small.setPixels(out, 0, sw, 0, 0, sw, sh)
        return Bitmap.createScaledBitmap(small, src.width, src.height, true)
    }

    private var noise: Bitmap? = null

    /** A 256 px tile of grey grain; overlaid on a shape it gives the "noise" texture. */
    private fun noiseTile(): Bitmap = noise ?: Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888).also { b ->
        val rnd = java.util.Random(7)
        val px = IntArray(256 * 256) { val v = rnd.nextInt(256); (0xFF shl 24) or (v shl 16) or (v shl 8) or v }
        b.setPixels(px, 0, 256, 0, 0, 256, 256)
        noise = b
    }

    // ---- Images -------------------------------------------------------------------------------------------

    private val images = object : LruCache<String, Bitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    /** A picture used as a fill, decoded once (long side up to 2048 px). */
    fun image(path: String): Bitmap? = images.get(path) ?: runCatching {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, o)
        var s = 1
        while (max(o.outWidth, o.outHeight) / s > 2048) s *= 2
        BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = s })
    }.getOrNull()?.also { images.put(path, it) }
}
