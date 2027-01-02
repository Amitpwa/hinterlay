package com.hinterlay.app.render

import com.hinterlay.app.editor.behindParts
import com.hinterlay.app.editor.frontParts
import android.content.Context
import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.hinterlay.app.editor.ExportFormat
import com.hinterlay.app.editor.FontChoice
import com.hinterlay.app.editor.TextAlignChoice
import com.hinterlay.app.editor.TextLayer
import com.hinterlay.app.editor.TextMaterial
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Single renderer used by both the live preview and the export, so what you see is
 * exactly what gets saved. Draw order:
 *   background photo -> text marked "behind subject" -> subject cut-out -> text in front.
 */
object Compositor {

    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val typefaces = HashMap<Triple<String, Int, Boolean>, Typeface>()

    private var assets: AssetManager? = null

    /** Must be called once (Application/Activity) so bundled Google Fonts can load. */
    fun init(context: Context) {
        if (assets == null) assets = context.applicationContext.assets
    }

    fun typeface(font: FontChoice, weight: Int, italic: Boolean): Typeface = synchronized(typefaces) {
        val asset = font.asset
        if (asset != null) {
            return@synchronized typefaces.getOrPut(Triple(asset, 0, false)) {
                runCatching { Typeface.createFromAsset(assets, "fonts/$asset") }.getOrDefault(Typeface.DEFAULT_BOLD)
            }
        }
        typefaces.getOrPut(Triple(font.family, weight, italic)) {
            Typeface.create(Typeface.create(font.family, Typeface.NORMAL), weight, italic)
        }
    }

    class Measured(
        val fill: StaticLayout,
        val stroke: StaticLayout?,
        val width: Float,
        val height: Float,
        /** Bubble passes drawn back-to-front before [fill]. */
        val bubble: List<StaticLayout> = emptyList(),
        /** Specular highlight drawn on top of [fill] (bubble only). */
        val gloss: StaticLayout? = null,
    )

    private fun mix(a: Int, b: Int, t: Float): Int = Color.argb(
        (Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * t).roundToInt(),
        (Color.red(a) + (Color.red(b) - Color.red(a)) * t).roundToInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * t).roundToInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).roundToInt(),
    )

    /**
     * The layer's letter shapes and its box. For a ring ([TextLayer.isRing]) the box is the ring's own outline
     * (its width and the height its tilt opens), so selection, hit tests and handles fit what is drawn.
     */
    fun measure(layer: TextLayer, imageWidth: Int): Measured? {
        val m = measureFlat(layer, imageWidth) ?: return null
        if (!layer.isRing) return m
        val g = ringGeometry(layer, m, imageWidth)
        val fm = m.fill.paint.fontMetrics
        val w = 2f * g.radius + g.advances.max()
        val h = (fm.descent - fm.ascent) * 1.15f + 2f * layer.wrapTilt * g.radius
        return Measured(m.fill, m.stroke, w, h, m.bubble, m.gloss)
    }

    /** One ring's letters ([glyphs], each with its [advances] width), their total length and the ring's radius. */
    private class Ring(val glyphs: List<String>, val advances: FloatArray, val centres: FloatArray, val middle: Float, val radius: Float)

    /**
     * Lays the words round a circle [TextLayer.wrapWidth] wide. Words shorter than the circle repeat (WORD · WORD · ...)
     * as many whole times as fit, then the copies spread out evenly so the ring closes without a gap; words longer than
     * the circle make the ring bigger instead of squeezing the letters together.
     */
    private fun ringGeometry(layer: TextLayer, m: Measured, imageWidth: Int): Ring {
        val words = layer.textCase.apply(layer.text).replace('\n', ' ').trim()
        val p = m.fill.paint
        val sep = " · "
        val one = p.measureText(words + sep).coerceAtLeast(1f)
        val circle = max(2f * Math.PI.toFloat() * layer.wrapWidth * imageWidth / 2f, one)
        val copies = (circle / one).toInt().coerceIn(1, 24)
        val line = (words + sep).repeat(copies)
        val glyphs = buildList {
            var i = 0
            while (i < line.length) { val n = Character.charCount(line.codePointAt(i)); add(line.substring(i, i + n)); i += n }
        }
        val adv = FloatArray(glyphs.size) { p.measureText(glyphs[it]) }
        val stretch = circle / (one * copies) // the leftover length shared out, so the copies close the ring evenly
        val centres = FloatArray(glyphs.size)
        var s = 0f
        for (i in adv.indices) { centres[i] = (s + adv[i] / 2f) * stretch; s += adv[i] }
        val first = p.measureText(words) * stretch // the first copy faces the viewer at turn 0
        return Ring(glyphs, adv, centres, first / 2f, circle / (2f * Math.PI.toFloat()))
    }

    /**
     * Draws a ring of letters round a vertical axis, seen slightly from above ([TextLayer.wrapTilt]). Each letter sits at
     * its angle on the circle: across = sin, depth = cos. Its width is squeezed by the depth, so letters thin out at the
     * sides and turn mirror-wise on the far half, and near letters are a little bigger and lower, far ones smaller and
     * paler. [TextLayer.wrapSide] keeps one half only, so the far half can go behind the subject.
     */
    private fun drawRing(canvas: Canvas, layer: TextLayer, m: Measured, imageWidth: Int) {
        val g = ringGeometry(layer, m, imageWidth)
        if (g.glyphs.isEmpty()) return
        val fill = m.fill.paint
        val fm = fill.fontMetrics
        val v = -(fm.ascent + fm.descent) / 2f
        // A gradient fill was set up for the layout (0..height); here each letter spans its own baseline box.
        val ringFill = if (layer.gradient != null && fill.shader != null) TextPaint(fill).apply {
            shader = LinearGradient(0f, v + fm.ascent * 0.8f, 0f, v + fm.descent, layer.color, layer.gradient, Shader.TileMode.CLAMP)
        } else fill
        val paints = m.bubble.map { it.paint } + listOfNotNull(m.stroke?.paint, ringFill, m.gloss?.paint)
        val base = paints.map { it.alpha }
        val circle = 2f * Math.PI.toFloat() * g.radius
        val turn = Math.toRadians((layer.wrap ?: 0f).toDouble()).toFloat()
        val order = g.glyphs.indices.map { i ->
            val a = turn + (g.centres[i] - g.middle) / circle * 2f * Math.PI.toFloat()
            Triple(i, sin(a.toDouble()).toFloat(), cos(a.toDouble()).toFloat())
        }.filter { (_, _, z) -> when (layer.wrapSide) { -1 -> z < 0f; 1 -> z >= 0f; else -> true } }
            .sortedBy { it.third } // far letters first
        for ((i, x, z) in order) {
            if (g.glyphs[i].isBlank()) continue
            val k = 1f + 0.14f * z
            val fade = if (z < 0f) 0.62f + 0.38f * (1f + z) else 1f
            canvas.save()
            canvas.translate(x * g.radius, layer.wrapTilt * g.radius * z)
            canvas.scale(z * k, k)
            paints.forEachIndexed { pi, p ->
                p.alpha = (base[pi] * fade).roundToInt()
                canvas.drawText(g.glyphs[i], -g.advances[i] / 2f, v, p)
            }
            canvas.restore()
        }
        paints.forEachIndexed { pi, p -> p.alpha = base[pi] }
    }

    private fun measureFlat(layer: TextLayer, imageWidth: Int): Measured? {
        // A picture layer: its box is simply the picture's size, so selection, hit tests and corners work as for text.
        if (layer.image != null) {
            val w = max(1f, layer.sizeRel * imageWidth)
            return Measured(emptyLayout, null, w, w * layer.imageAspect)
        }
        if (layer.text.isBlank()) return null
        // A 3D material is shaded from the plain letter shapes, so colour, outline, shadow and bubble are left out here.
        val isMat = layer.material != TextMaterial.NONE
        val shown = layer.textCase.apply(layer.text)
        val size = max(1f, layer.sizeRel * imageWidth)
        val alpha = (255 * layer.opacity).roundToInt().coerceIn(0, 255)
        val strength = layer.shadowStrength.coerceIn(0f, 1f)
        val shadowRadius = size * 0.08f * (0.5f + strength)
        val shadowDy = size * 0.04f * (0.5f + strength)
        val shadowColor = Color.argb(
            (255 * strength * layer.opacity).roundToInt().coerceIn(0, 255),
            Color.red(layer.shadowColor), Color.green(layer.shadowColor), Color.blue(layer.shadowColor),
        )

        val fill = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = typeface(layer.font, layer.weight.weight, layer.italic)
            textSize = size
            letterSpacing = layer.letterSpacing
            color = if (isMat) Color.WHITE else layer.color
            this.alpha = if (isMat) 255 else (Color.alpha(layer.color) * layer.opacity).roundToInt().coerceIn(0, 255)
        }
        val stroke = if (layer.strokeWidth > 0f && !isMat) {
            TextPaint(fill).apply {
                style = Paint.Style.STROKE
                strokeWidth = layer.strokeWidth * size
                strokeJoin = Paint.Join.ROUND
                color = layer.strokeColor
                this.alpha = alpha
                if (layer.shadow) setShadowLayer(shadowRadius, 0f, shadowDy, shadowColor)
            }
        } else null
        if (layer.shadow && stroke == null && !isMat) fill.setShadowLayer(shadowRadius, 0f, shadowDy, shadowColor)

        val strokePad = stroke?.strokeWidth ?: 0f
        val widest = shown.split('\n').maxOf { Layout.getDesiredWidth(it, fill) }
        val width = (ceil(widest + strokePad).toInt() + 2).coerceAtLeast(1)
        val alignment = when (layer.align) {
            TextAlignChoice.START -> Layout.Alignment.ALIGN_NORMAL
            TextAlignChoice.CENTER -> Layout.Alignment.ALIGN_CENTER
            TextAlignChoice.END -> Layout.Alignment.ALIGN_OPPOSITE
        }
        fun build(p: TextPaint) = StaticLayout.Builder.obtain(shown, 0, shown.length, p, width)
            .setAlignment(alignment)
            .setIncludePad(false)
            .build()

        val fillLayout = build(fill)
        if (layer.gradient != null && !isMat && !layer.bubble) {
            // The layout keeps this paint, so the shader set now is used when it draws (top of the letters -> bottom).
            fill.shader = LinearGradient(0f, 0f, 0f, fillLayout.height.toFloat(), layer.color, layer.gradient, Shader.TileMode.CLAMP)
        }
        if (!layer.bubble || isMat) {
            return Measured(fillLayout, stroke?.let { build(it) }, width.toFloat(), fillLayout.height.toFloat())
        }

        // Bubble: dark rim -> body colour -> glossy light face -> white specular on top.
        val h = fillLayout.height.toFloat()
        fun rim(widthEm: Float, color: Int) = TextPaint(fill).apply {
            style = Paint.Style.STROKE
            strokeWidth = widthEm * size
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            this.color = color
            this.alpha = alpha
            clearShadowLayer()
        }
        val outer = rim(0.2f, mix(layer.color, Color.BLACK, 0.3f)).apply {
            if (layer.shadow) setShadowLayer(shadowRadius * 1.5f, 0f, shadowDy * 1.5f, shadowColor)
        }
        val body = rim(0.1f, layer.color)
        val face = TextPaint(fill).apply {
            clearShadowLayer()
            this.alpha = alpha
            shader = LinearGradient(
                0f, 0f, 0f, h,
                mix(layer.color, Color.WHITE, 0.85f), mix(layer.color, Color.WHITE, 0.3f),
                Shader.TileMode.CLAMP,
            )
        }
        val gloss = TextPaint(face).apply {
            shader = LinearGradient(
                0f, h * 0.05f, 0f, h * 0.5f, Color.argb(210, 255, 255, 255), Color.argb(0, 255, 255, 255),
                Shader.TileMode.CLAMP,
            )
        }
        val pad = outer.strokeWidth
        val bw = (ceil(widest + pad).toInt() + 2).coerceAtLeast(1)
        fun buildW(p: TextPaint) = StaticLayout.Builder.obtain(shown, 0, shown.length, p, bw)
            .setAlignment(alignment).setIncludePad(false).build()
        return Measured(
            fill = buildW(face), stroke = null, width = bw.toFloat(), height = h,
            bubble = listOf(buildW(outer), buildW(body)), gloss = buildW(gloss),
        )
    }

    // ---- Perspective -----------------------------------------------------------------

    /**
     * The four corners (TL, TR, BR, BL) of the text box in layer-local space (origin = box
     * centre, before rotation), including the user's perspective offsets. Offsets are stored
     * in box widths/heights so the warp keeps its shape when the text or size changes.
     */
    fun localCorners(layer: TextLayer, boxW: Float, boxH: Float): FloatArray {
        val base = floatArrayOf(-boxW / 2, -boxH / 2, boxW / 2, -boxH / 2, boxW / 2, boxH / 2, -boxW / 2, boxH / 2)
        val p = layer.perspective ?: return base
        return FloatArray(8) { i -> base[i] + p[i] * (if (i % 2 == 0) boxW else boxH) }
    }

    /** Middles of the 4 edges (top, right, bottom, left) in image pixels: the stretch bars. */
    fun imageEdgeMiddles(layer: TextLayer, imageWidth: Int, imageHeight: Int): FloatArray? {
        val c = imageCorners(layer, imageWidth, imageHeight) ?: return null
        return FloatArray(8) { i -> val e = i / 2; val k = i % 2; (c[e * 2 + k] + c[(e + 1) % 4 * 2 + k]) / 2f }
    }

    /** Corners in image pixels (rotation and position applied). Used for handles and hit-testing. */
    fun imageCorners(layer: TextLayer, imageWidth: Int, imageHeight: Int): FloatArray? {
        val m = measure(layer, imageWidth) ?: return null
        val local = localCorners(layer, m.width, m.height)
        val rad = Math.toRadians(layer.rotation.toDouble())
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        return FloatArray(8) { i ->
            val x = local[i - i % 2]
            val y = local[i - i % 2 + 1]
            if (i % 2 == 0) layer.x * imageWidth + x * c - y * s else layer.y * imageHeight + x * s + y * c
        }
    }

    // ---- Curve ------------------------------------------------------------------------

    /** The curve's 4 points (P0, P1, P2, P3) in layer-local pixels, or null for straight text. */
    fun curveLocal(layer: TextLayer, m: Measured): FloatArray? {
        val c = layer.curve ?: return null
        if (c.size != 8) return null
        return FloatArray(8) { c[it] * m.width }
    }

    private fun curvePath(q: FloatArray) = android.graphics.Path().apply {
        moveTo(q[0], q[1]); cubicTo(q[2], q[3], q[4], q[5], q[6], q[7])
    }

    /** The curve's 4 points in image pixels (position and rotation applied): the dots the user drags. */
    fun curveImagePoints(layer: TextLayer, imageWidth: Int, imageHeight: Int): FloatArray? {
        val m = measure(layer, imageWidth) ?: return null
        val q = curveLocal(layer, m) ?: return null
        val rad = Math.toRadians(layer.rotation.toDouble())
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        return FloatArray(8) { i ->
            val x = q[i - i % 2]
            val y = q[i - i % 2 + 1]
            if (i % 2 == 0) layer.x * imageWidth + x * c - y * s else layer.y * imageHeight + x * s + y * c
        }
    }

    /**
     * Draws the text along its curve, one line, centred on the curve and vertically centred on it. Each look (bubble rims,
     * outline, fill, gloss) is drawn with the same paint the straight layout uses, so a curved layer keeps its style.
     */
    private fun drawOnCurve(canvas: Canvas, layer: TextLayer, m: Measured, q: FloatArray) {
        val line = layer.textCase.apply(layer.text).replace('\n', ' ')
        val path = curvePath(q)
        val length = android.graphics.PathMeasure(path, false).length
        val fillPaint = m.fill.paint
        val fm = fillPaint.fontMetrics
        val v = -(fm.ascent + fm.descent) / 2f
        val h = (length - fillPaint.measureText(line)) / 2f
        // A gradient fill was set up for the straight layout (0..height); on a curve it spans the curve's own height.
        val fillOnCurve = if (layer.gradient != null && fillPaint.shader != null) TextPaint(fillPaint).apply {
            val top = minOf(q[1], q[3], q[5], q[7]) + fm.ascent * 0.8f
            val bottom = maxOf(q[1], q[3], q[5], q[7]) + fm.descent
            shader = LinearGradient(0f, top, 0f, bottom, layer.color, layer.gradient, Shader.TileMode.CLAMP)
        } else fillPaint
        val paints = m.bubble.map { it.paint } + listOfNotNull(m.stroke?.paint, fillOnCurve, m.gloss?.paint)
        for (p in paints) canvas.drawTextOnPath(line, path, h, v, p)
    }

    private val warpCache = object : LinkedHashMap<Pair<TextLayer, Int>, Pair<Bitmap, Float>>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<TextLayer, Int>, Pair<Bitmap, Float>>?) = size > 6
    }

    /**
     * Phone tilt for the editor preview, about -1..1 on each axis. Materials turn their studio by this much, so reflections
     * slide as you tilt the phone. Exports never use it (always 0), so a saved photo matches the light slider.
     */
    // Per thread: only the preview thread sets it, so an export running on another thread always renders with no tilt.
    private val liveTilt = ThreadLocal.withInitial { floatArrayOf(0f, 0f) }

    fun setLiveTilt(x: Float, y: Float) { liveTilt.get()!!.let { it[0] = x; it[1] = y } }

    /** The 3D look of a material layer as a bitmap (with its soft shadow when the layer has one), plus its padding. */
    private fun materialBitmap(layer: TextLayer, m: Measured, imageWidth: Int): Pair<Bitmap, Float> {
        val pad = max(8f, layer.sizeRel * imageWidth * 0.3f)
        val bw = ceil(m.width + 2 * pad).toInt().coerceAtLeast(1)
        val bh = ceil(m.height + 2 * pad).toInt().coerceAtLeast(1)
        // Only things that change the letter shapes or the material belong in the key, not the light.
        val key = Triple(layer.copy(id = 0, x = 0f, y = 0f, rotation = 0f, perspective = null, behindSubject = true, visible = true,
            eraseMask = null, maskVersion = 0, materialLight = 0f, opacity = 1f, color = 0, shadow = false), imageWidth, bw)
        val sizePx = layer.sizeRel * imageWidth
        val field = TextMaterials.field(key, layer.material, sizePx) {
            val mask = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
            val c = Canvas(mask)
            c.translate(pad, pad)
            m.fill.draw(c)
            val px = IntArray(bw * bh)
            mask.getPixels(px, 0, bw, 0, 0, bw, bh)
            mask.recycle()
            Triple(ByteArray(bw * bh) { (px[it] ushr 24).toByte() }, bw, bh)
        }
        val tilt = liveTilt.get()!!
        val shaded = TextMaterials.shade(field, layer.material, (layer.materialLight - 0.5f) * 2f + tilt[0], tilt[1], layer.opacity)
        if (!layer.shadow) return shaded to pad
        // Soft shadow under and to the right, in the layer's shadow colour and strength, then the lit letters on top.
        val out = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val oc = Canvas(out)
        val strength = layer.shadowStrength.coerceIn(0f, 1f)
        val shadow = TextMaterials.shadowMask(field, sizePx * 0.05f * (0.6f + strength))
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((255 * strength * layer.opacity * 0.9f).roundToInt().coerceIn(0, 255),
                Color.red(layer.shadowColor), Color.green(layer.shadowColor), Color.blue(layer.shadowColor))
        }
        oc.drawBitmap(shadow, sizePx * 0.015f, sizePx * 0.045f, sp)
        oc.drawBitmap(shaded, 0f, 0f, bitmapPaint)
        return out to pad
    }

    /** Renders the flat text into a bitmap (so it can be projected). Returns the bitmap and its padding. */
    private fun flatBitmap(layer: TextLayer, m: Measured, imageWidth: Int): Pair<Bitmap, Float> = synchronized(warpCache) {
        val key = layer.copy(id = 0, x = 0f, y = 0f, rotation = 0f, perspective = null, behindSubject = true, visible = true, eraseMask = null, maskVersion = 0) to imageWidth
        warpCache.getOrPut(key) {
            val pad = max(8f, layer.sizeRel * imageWidth * 0.3f)
            val bmp = Bitmap.createBitmap(
                ceil(m.width + 2 * pad).toInt().coerceAtLeast(1), ceil(m.height + 2 * pad).toInt().coerceAtLeast(1),
                Bitmap.Config.ARGB_8888,
            )
            val c = Canvas(bmp)
            c.translate(pad, pad)
            m.bubble.forEach { it.draw(c) }
            m.stroke?.draw(c)
            m.fill.draw(c)
            m.gloss?.draw(c)
            bmp to pad
        }
    }

    private val maskPaint = Paint().apply {
        xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT)
    }

    private val blendPaint = Paint()

    fun drawLayer(canvas: Canvas, layer: TextLayer, imageWidth: Int, imageHeight: Int) {
        if (!layer.visible) return
        if (layer.blend != com.hinterlay.app.video.TextBlend.NORMAL) {
            // Drawn into its own layer, which then mixes with what's under it in the blend mode.
            val p = synchronized(blendPaint) { Paint(blendPaint).apply { blendMode = layer.blend.mode } }
            val saved = canvas.saveLayer(null, p)
            drawLayerUnblended(canvas, layer, imageWidth, imageHeight)
            canvas.restoreToCount(saved)
            return
        }
        drawLayerUnblended(canvas, layer, imageWidth, imageHeight)
    }

    private fun drawLayerUnblended(canvas: Canvas, layer: TextLayer, imageWidth: Int, imageHeight: Int) {
        val mask = layer.eraseMask
        if (mask == null) {
            drawLayerContent(canvas, layer, imageWidth, imageHeight)
            return
        }
        // Draw the text into its own layer, punch the erased areas out of it, then composite.
        val saved = canvas.saveLayer(null, null)
        drawLayerContent(canvas, layer, imageWidth, imageHeight)
        canvas.drawBitmap(mask, null, Rect(0, 0, imageWidth, imageHeight), maskPaint)
        canvas.restoreToCount(saved)
    }

    private fun drawLayerContent(canvas: Canvas, layer: TextLayer, imageWidth: Int, imageHeight: Int) {
        if (layer.image != null) return drawPicture(canvas, layer, imageWidth, imageHeight)
        val m = measure(layer, imageWidth) ?: return
        canvas.save()
        canvas.translate(layer.x * imageWidth, layer.y * imageHeight)
        canvas.rotate(layer.rotation)
        val curve = if (layer.material == TextMaterial.NONE && !layer.isRing) curveLocal(layer, m) else null
        if (layer.isRing) {
            drawRing(canvas, layer, m, imageWidth)
        } else if (curve != null) {
            drawOnCurve(canvas, layer, m, curve)
        } else if (layer.perspective != null || layer.material != TextMaterial.NONE) {
            val (bmp, pad) = if (layer.material != TextMaterial.NONE) materialBitmap(layer, m, imageWidth) else flatBitmap(layer, m, imageWidth)
            val dst = localCorners(layer, m.width, m.height)
            val src = floatArrayOf(pad, pad, pad + m.width, pad, pad + m.width, pad + m.height, pad, pad + m.height)
            val matrix = android.graphics.Matrix()
            if (matrix.setPolyToPoly(src, 0, dst, 0, 4)) {
                canvas.drawBitmap(bmp, matrix, bitmapPaint)
            }
        } else {
            canvas.translate(-m.width / 2f, -m.height / 2f)
            m.bubble.forEach { it.draw(canvas) }
            m.stroke?.draw(canvas)
            m.fill.draw(canvas)
            m.gloss?.draw(canvas)
        }
        canvas.restore()
    }

    private val emptyLayout: StaticLayout by lazy { StaticLayout.Builder.obtain("", 0, 0, TextPaint(), 1).build() }
    private val pictures = object : LinkedHashMap<String, Bitmap>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>) = size > 8
    }

    /** A picture layer's bitmap (decoded once, kept for the 8 most recent pictures). */
    fun picture(path: String): Bitmap? = synchronized(pictures) {
        pictures[path] ?: android.graphics.BitmapFactory.decodeFile(path)?.also { pictures[path] = it }
    }

    private val picturePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    /** Draws a picture layer: its box at the layer's place and turn, warped to its perspective corners if any. */
    private fun drawPicture(canvas: Canvas, layer: TextLayer, imageWidth: Int, imageHeight: Int) {
        val bmp = picture(layer.image ?: return) ?: return
        val w = max(1f, layer.sizeRel * imageWidth); val h = w * layer.imageAspect
        picturePaint.alpha = (255 * layer.opacity).roundToInt().coerceIn(0, 255)
        canvas.save()
        canvas.translate(layer.x * imageWidth, layer.y * imageHeight)
        canvas.rotate(layer.rotation)
        if (layer.perspective == null) {
            canvas.drawBitmap(bmp, null, RectF(-w / 2, -h / 2, w / 2, h / 2), picturePaint)
        } else {
            val src = floatArrayOf(0f, 0f, bmp.width.toFloat(), 0f, bmp.width.toFloat(), bmp.height.toFloat(), 0f, bmp.height.toFloat())
            val matrix = android.graphics.Matrix()
            if (matrix.setPolyToPoly(src, 0, localCorners(layer, w, h), 0, 4)) canvas.drawBitmap(bmp, matrix, picturePaint)
        }
        canvas.restore()
    }

    /**
     * User edits to the subject. [mask] marks erased areas (alpha = removed from the subject, in a
     * low-resolution image-space bitmap); [plate] is the soft clean background shown instead.
     */
    class SubjectEdit(val mask: Bitmap?, val plate: Bitmap?, val smooth: Bitmap? = null)

    private val dstOutPaint = Paint().apply {
        xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT)
        isFilterBitmap = true
    }
    private val dstInPaint = Paint().apply {
        xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN)
        isFilterBitmap = true
    }

    /** Draws the subject cut-out minus any erased areas. */
    private fun drawSubject(canvas: Canvas, foreground: Bitmap, edit: SubjectEdit?, w: Int, h: Int, paint: Paint = bitmapPaint) {
        val mask = edit?.mask
        if (mask == null) {
            canvas.drawBitmap(foreground, null, Rect(0, 0, w, h), paint)
            return
        }
        val saved = canvas.saveLayer(null, null)
        canvas.drawBitmap(foreground, null, Rect(0, 0, w, h), paint)
        canvas.drawBitmap(mask, null, Rect(0, 0, w, h), dstOutPaint)
        canvas.restoreToCount(saved)
    }

    /** Renders the full composition at the background's native resolution. */
    fun render(
        canvas: Canvas, background: Bitmap, foreground: Bitmap?, layers: List<TextLayer>,
        edit: SubjectEdit? = null, adjust: PhotoAdjust? = null,
        clock: com.hinterlay.app.wallpaper.DepthClockConfig? = null,
        clockCal: java.util.Calendar? = null,
    ) {
        val w = background.width
        val h = background.height
        val photoPaint = adjust?.paint(bitmapPaint) ?: bitmapPaint
        // Depth clock: the photo background (not the subject or text) gets the clock's wash
        // (saturation + dim) and vignette, in the same order as the live wallpaper (DepthScene).
        val washFilter = clock?.let { com.hinterlay.app.wallpaper.DepthFx.backFilter(it) }
        val wash = if (washFilter != null) canvas.saveLayer(null, Paint().apply { colorFilter = washFilter }) else -1
        canvas.drawBitmap(background, 0f, 0f, photoPaint)
        fun endWash() {
            if (wash >= 0) canvas.restoreToCount(wash)
            if (clock != null) com.hinterlay.app.wallpaper.DepthFx.drawVignette(canvas, w, h, clock)
        }
        fun drawClock() = clock?.let {
            com.hinterlay.app.wallpaper.ClockRenderer.draw(canvas, w, h, it, clockCal ?: java.util.Calendar.getInstance(), background)
        }
        if (foreground == null) {
            drawSmooth(canvas, edit, adjust, w, h)
            endWash()
            adjust?.drawVignette(canvas, w, h)
            layers.forEach { drawLayer(canvas, it, w, h) }
            drawClock()
            return
        }
        // Erased parts of the subject are covered by the soft clean background, so they truly disappear.
        val mask = edit?.mask
        val plate = edit?.plate
        if (mask != null && plate != null) {
            val saved = canvas.saveLayer(null, null)
            canvas.drawBitmap(plate, null, Rect(0, 0, w, h), photoPaint)
            canvas.drawBitmap(mask, null, Rect(0, 0, w, h), dstInPaint)
            canvas.restoreToCount(saved)
        }
        endWash()
        layers.behindParts().forEach { drawLayer(canvas, it, w, h) }
        if (clock != null && clock.behind) drawClock()
        drawSubject(canvas, foreground, edit, w, h, photoPaint)
        drawSmooth(canvas, edit, adjust, w, h)
        adjust?.drawVignette(canvas, w, h)
        layers.frontParts().forEach { drawLayer(canvas, it, w, h) }
        if (clock != null && !clock.behind) drawClock()
    }

    private val smoothPaint = Paint(Paint.FILTER_BITMAP_FLAG)

    /** Skin smoothing over the photo, as [render] draws it (used to bake the depth-clock planes). */
    fun drawSmoothLayer(canvas: Canvas, edit: SubjectEdit?, adjust: PhotoAdjust?, w: Int, h: Int) = drawSmooth(canvas, edit, adjust, w, h)

    /** Skin smoothing: the pre-blurred skin layer drawn over the photo at the user's strength. */
    private fun drawSmooth(canvas: Canvas, edit: SubjectEdit?, adjust: PhotoAdjust?, w: Int, h: Int) {
        val layer = edit?.smooth ?: return
        val k = adjust?.smooth ?: return
        if (k <= 0.01f) return
        smoothPaint.alpha = (k * 0.9f * 255f).toInt().coerceIn(0, 255)
        canvas.drawBitmap(layer, null, Rect(0, 0, w, h), smoothPaint)
    }

    /** The subject cut-out with erased areas applied, as a new bitmap. */
    fun bakeSubject(foreground: Bitmap, edit: SubjectEdit?): Bitmap {
        val out = Bitmap.createBitmap(foreground.width, foreground.height, Bitmap.Config.ARGB_8888)
        drawSubject(Canvas(out), foreground, edit, foreground.width, foreground.height)
        return out
    }

    /**
     * Splits the composition into two depth planes for the tilt wallpaper.
     *  - back: the photo, softly blurred, with the subject's area replaced by a heavy blur of the
     *    background around it (so the subject never shows twice), plus any text behind the subject;
     *  - front: the sharp subject cut-out plus text in front, on a transparent layer.
     * Without a subject everything is one plane and front is null.
     */
    fun renderPlanes(
        background: Bitmap, foreground: Bitmap?, layers: List<TextLayer>,
        edit: SubjectEdit? = null, plate: Bitmap? = null,
    ): Pair<Bitmap, Bitmap?> {
        val w = background.width
        val h = background.height
        val back = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val bc = Canvas(back)
        if (foreground == null) {
            bc.drawBitmap(background, 0f, 0f, bitmapPaint)
            layers.forEach { drawLayer(bc, it, w, h) }
            return back to null
        }

        val subject = bakeSubject(foreground, edit)

        // Mild depth-of-field on the whole background: shrink then enlarge with filtering.
        val soft = Bitmap.createScaledBitmap(background, max(1, w / 4), max(1, h / 4), true)
        bc.drawBitmap(soft, null, Rect(0, 0, w, h), bitmapPaint)
        soft.recycle()

        // Hard blur only where the subject stands (slightly grown so no sharp edge peeks out).
        val clean = plate ?: SubjectPlate.build(background, subject)
        val grow = Paint().apply { maskFilter = android.graphics.BlurMaskFilter(max(2f, w * 0.012f), android.graphics.BlurMaskFilter.Blur.SOLID) }
        val region = subject.extractAlpha(grow, IntArray(2))
        val saved = bc.saveLayer(null, null)
        bc.drawBitmap(clean, null, Rect(0, 0, w, h), bitmapPaint)
        bc.drawBitmap(region, 0f, 0f, dstInPaint)
        bc.restoreToCount(saved)
        region.recycle()

        layers.behindParts().forEach { drawLayer(bc, it, w, h) }

        val front = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val fc = Canvas(front)
        fc.drawBitmap(subject, 0f, 0f, bitmapPaint)
        layers.frontParts().forEach { drawLayer(fc, it, w, h) }
        subject.recycle()
        return back to front
    }

    fun drawSelection(canvas: Canvas, layer: TextLayer, imageWidth: Int, imageHeight: Int, color: Int, strokePx: Float) {
        val m = measure(layer, imageWidth) ?: return
        val pad = imageWidth * 0.012f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokePx
            this.color = color
            pathEffect = DashPathEffect(floatArrayOf(strokePx * 5, strokePx * 3), 0f)
        }
        canvas.save()
        canvas.translate(layer.x * imageWidth, layer.y * imageHeight)
        canvas.rotate(layer.rotation)
        val curve = curveLocal(layer, m)
        if (curve != null) {
            // The curve itself, the two handle arms, solid dots on the ends and hollow dots on the bend handles.
            canvas.drawPath(curvePath(curve), paint)
            val arm = Paint(paint).apply { pathEffect = null; alpha = 160 }
            canvas.drawLine(curve[0], curve[1], curve[2], curve[3], arm)
            canvas.drawLine(curve[6], curve[7], curve[4], curve[5], arm)
            val r = strokePx * 7f
            val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; this.color = Color.WHITE }
            val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; this.color = color }
            val hollow = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = strokePx * 2.5f; this.color = color }
            for (i in 0 until 4) {
                canvas.drawCircle(curve[i * 2], curve[i * 2 + 1], r * 1.25f, ring)
                if (i == 0 || i == 3) canvas.drawCircle(curve[i * 2], curve[i * 2 + 1], r, dot)
                else canvas.drawCircle(curve[i * 2], curve[i * 2 + 1], r * 0.8f, hollow)
            }
        } else if (layer.perspective == null) {
            canvas.drawRect(RectF(-m.width / 2 - pad, -m.height / 2 - pad, m.width / 2 + pad, m.height / 2 + pad), paint)
        } else {
            val q = localCorners(layer, m.width, m.height)
            val path = android.graphics.Path().apply {
                moveTo(q[0], q[1]); lineTo(q[2], q[3]); lineTo(q[4], q[5]); lineTo(q[6], q[7]); close()
            }
            canvas.drawPath(path, paint)
            // Corner handles: filled dot with a contrasting ring so they read on any photo.
            val r = strokePx * 7f
            val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; this.color = Color.WHITE }
            val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; this.color = color }
            for (i in 0 until 4) {
                canvas.drawCircle(q[i * 2], q[i * 2 + 1], r * 1.25f, ring)
                canvas.drawCircle(q[i * 2], q[i * 2 + 1], r, dot)
            }
            // Side bars (stretch one way): a short pill on the middle of each edge, lying along the edge.
            val barRing = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeWidth = r * 1.5f; this.color = Color.WHITE }
            val bar = Paint(barRing).apply { strokeWidth = r * 0.9f; this.color = color }
            for (e in 0 until 4) {
                val ax = q[e * 2]; val ay = q[e * 2 + 1]
                val bx = q[(e + 1) % 4 * 2]; val by = q[(e + 1) % 4 * 2 + 1]
                val mx = (ax + bx) / 2f; val my = (ay + by) / 2f
                val len = kotlin.math.hypot(bx - ax, by - ay).coerceAtLeast(1f)
                val ux = (bx - ax) / len * r * 1.6f; val uy = (by - ay) / len * r * 1.6f
                canvas.drawLine(mx - ux, my - uy, mx + ux, my + uy, barRing)
                canvas.drawLine(mx - ux, my - uy, mx + ux, my + uy, bar)
            }
        }
        canvas.restore()
    }

    /** Point-in-polygon for the (possibly concave if dragged oddly) 4-corner box. */
    private fun insideQuad(q: FloatArray, px: Float, py: Float): Boolean {
        var inside = false
        var j = 3
        for (i in 0 until 4) {
            val xi = q[i * 2]; val yi = q[i * 2 + 1]
            val xj = q[j * 2]; val yj = q[j * 2 + 1]
            if ((yi > py) != (yj > py) && px < (xj - xi) * (py - yi) / (yj - yi) + xi) inside = !inside
            j = i
        }
        return inside
    }

    /** Returns the top-most layer under (px, py) in image pixels, or null. */
    fun hitTest(layers: List<TextLayer>, imageWidth: Int, imageHeight: Int, px: Float, py: Float): Long? {
        val frontToBack = layers.filterNot { it.behindSubject }.asReversed() + layers.filter { it.behindSubject }.asReversed()
        val pad = imageWidth * 0.03f
        for (layer in frontToBack) {
            if (!layer.visible) continue
            val m = measure(layer, imageWidth) ?: continue
            val dx = px - layer.x * imageWidth
            val dy = py - layer.y * imageHeight
            val rad = Math.toRadians(-layer.rotation.toDouble())
            val lx = (dx * cos(rad) - dy * sin(rad)).toFloat()
            val ly = (dx * sin(rad) + dy * cos(rad)).toFloat()
            val curve = curveLocal(layer, m)
            if (curve != null) {
                // Near any point along the curve, within half a line of text.
                val pm = android.graphics.PathMeasure(curvePath(curve), false)
                val pos = FloatArray(2)
                val reach = m.height / 2 + pad
                val hit = (0..24).any { k ->
                    pm.getPosTan(pm.length * k / 24f, pos, null)
                    hypot(pos[0] - lx, pos[1] - ly) <= reach
                }
                if (hit) return layer.id
            } else if (layer.perspective != null) {
                if (insideQuad(localCorners(layer, m.width, m.height), lx, ly)) return layer.id
            } else if (abs(lx) <= m.width / 2 + pad && abs(ly) <= m.height / 2 + pad) return layer.id
        }
        return null
    }

    fun composite(background: Bitmap, foreground: Bitmap?, layers: List<TextLayer>, edit: SubjectEdit? = null, adjust: PhotoAdjust? = null): Bitmap {
        val out = Bitmap.createBitmap(background.width, background.height, Bitmap.Config.ARGB_8888)
        render(Canvas(out), background, foreground, layers, edit, adjust)
        return out
    }

    /**
     * Fits the composite into a social format. Empty space is filled with a blurred,
     * darkened copy of the image instead of black bars.
     */
    fun frame(composite: Bitmap, format: ExportFormat): Bitmap {
        if (format == ExportFormat.ORIGINAL) return composite
        val outH = format.longSide
        val outW = (outH.toFloat() * format.ratioW / format.ratioH).roundToInt()
        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)

        // Cheap, dependency-free blur: shrink hard, then scale back up with filtering.
        val small = Bitmap.createScaledBitmap(
            composite, max(1, composite.width / 32), max(1, composite.height / 32), true,
        )
        val cover = max(outW.toFloat() / composite.width, outH.toFloat() / composite.height)
        val cw = composite.width * cover
        val ch = composite.height * cover
        canvas.drawBitmap(small, null, RectF((outW - cw) / 2, (outH - ch) / 2, (outW + cw) / 2, (outH + ch) / 2), bitmapPaint)
        canvas.drawColor(Color.argb(70, 0, 0, 0))
        small.recycle()

        val fit = min(outW.toFloat() / composite.width, outH.toFloat() / composite.height)
        val fw = composite.width * fit
        val fh = composite.height * fit
        canvas.drawBitmap(composite, null, RectF((outW - fw) / 2, (outH - fh) / 2, (outW + fw) / 2, (outH + fh) / 2), bitmapPaint)
        return out
    }
}
