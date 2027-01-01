package com.hinterlay.app.studio

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Path
import android.graphics.RectF
import android.util.Base64
import androidx.graphics.path.PathIterator
import androidx.graphics.path.PathSegment
import androidx.graphics.path.iterator
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Writes a frame as an SVG file that opens in browsers, Figma, Illustrator and Inkscape.
 *
 * Every shape is written from the same outline the renderer draws ([StudioRender.path]), so booleans,
 * stars and rotated shapes match exactly. Text becomes outlines (it looks identical everywhere, but the
 * words are no longer editable as text). Gradients, pictures, outlines (inside / centre / outside),
 * shadows, blur and noise become real SVG. "Blur what's behind" has no SVG equivalent, so the blurred
 * background under that shape is embedded as a picture.
 */
object StudioSvg {

    /** [markWith]: a context to add the "Made with Hinterlay" mark (as a small embedded picture), or null for none. */
    fun write(frame: Frame, markWith: android.content.Context? = null): String {
        val ctx = Ctx(frame)
        val body = StringBuilder()
        frame.background?.let { bg ->
            val full = RectF(0f, 0f, frame.w.toFloat(), frame.h.toFloat())
            body.append("<rect width=\"${frame.w}\" height=\"${frame.h}\"${ctx.fillAttrs(bg, full)}/>\n")
        }
        frame.nodes.forEachIndexed { i, n -> ctx.node(n, body, frame.nodes.take(i)) }
        return buildString {
            append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
            append("<svg xmlns=\"http://www.w3.org/2000/svg\" xmlns:xlink=\"http://www.w3.org/1999/xlink\" ")
            append("width=\"${frame.w}\" height=\"${frame.h}\" viewBox=\"0 0 ${frame.w} ${frame.h}\">\n")
            append("<title>${esc(frame.name)}</title>\n")
            if (ctx.defs.isNotEmpty()) append("<defs>\n").append(ctx.defs).append("</defs>\n")
            append(body)
            markWith?.let { append(mark(it, frame)) }
            append("</svg>\n")
        }
    }

    fun save(frame: Frame, out: File, markWith: android.content.Context? = null) = out.writeText(write(frame, markWith))

    /** The photo exports' corner mark, drawn at the frame's size and cut down to just the pill. */
    private fun mark(c: android.content.Context, frame: Frame): String {
        val full = com.hinterlay.app.render.ExportMark.apply(c, Bitmap.createBitmap(frame.w, frame.h, Bitmap.Config.ARGB_8888))
        val w = full.width; val h = full.height
        val px = IntArray(w * h).also { full.getPixels(it, 0, w, 0, 0, w, h) }
        var l = w; var t = h; var r = -1; var b = -1
        for (y in 0 until h) for (x in 0 until w) if ((px[y * w + x] ushr 24) > 0) {
            if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > b) b = y
        }
        if (r < l) return ""
        val pill = Bitmap.createBitmap(full, l, t, r - l + 1, b - t + 1)
        return "<image x=\"$l\" y=\"$t\" width=\"${pill.width}\" height=\"${pill.height}\" xlink:href=\"data:image/png;base64,${png(pill)}\"/>\n"
    }

    private class Ctx(val frame: Frame) {
        val defs = StringBuilder()
        private var next = 0
        fun id(prefix: String) = "$prefix${++next}"

        /** One node. [below] = the top-level items drawn before it (for "blur what's behind"). */
        fun node(n: Node, out: StringBuilder, below: List<Node>) {
            if (!n.visible) return
            if (n.kind == NodeKind.Group) {
                out.append("<g${opacity(n.opacity)}${label(n)}>\n")
                n.children.forEachIndexed { i, c -> node(c, out, below + n.children.take(i)) }
                out.append("</g>\n")
                return
            }
            val shape = StudioRender.path(n)
            val d = pathData(shape)
            if (d.isEmpty()) return
            val rule = if (shape.fillType == Path.FillType.EVEN_ODD || shape.fillType == Path.FillType.INVERSE_EVEN_ODD) " fill-rule=\"evenodd\" clip-rule=\"evenodd\"" else ""
            val fx = n.effects.filter { it.visible }
            val box = if (n.kind == NodeKind.Text || n.kind == NodeKind.Boolean) StudioRender.bounds(n) else RectF(n.x, n.y, n.x + n.w, n.y + n.h)

            // Shadow / glow: a blurred copy of the outline, under the shape.
            fx.filter { it.kind == EffectKind.Shadow }.forEach { e ->
                val f = id("shadow")
                defs.append("<filter id=\"$f\" x=\"-50%\" y=\"-50%\" width=\"200%\" height=\"200%\"><feGaussianBlur stdDeviation=\"${num(sigma(e.radius))}\"/></filter>\n")
                val paint = if (n.kind == NodeKind.Line) " fill=\"none\" stroke=\"${hex(e.color)}\" stroke-opacity=\"${num(alpha(e.color) * n.opacity)}\" stroke-width=\"${num(n.stroke?.width ?: 4f)}\" stroke-linecap=\"round\""
                else " fill=\"${hex(e.color)}\" fill-opacity=\"${num(alpha(e.color) * n.opacity)}\""
                out.append("<path d=\"$d\"$rule$paint transform=\"translate(${num(e.dx)} ${num(e.dy)})\" filter=\"url(#$f)\"/>\n")
            }

            // Blur what's behind: SVG can't read what is under a shape, so the blurred background is baked in.
            fx.firstOrNull { it.kind == EffectKind.BackgroundBlur }?.let { e -> backdrop(shape, d, rule, e.radius, below, out) }

            // The shape itself, in one group carrying opacity, layer blur and noise.
            val filters = mutableListOf<String>()
            fx.firstOrNull { it.kind == EffectKind.Blur && it.radius > 0.5f }?.let { e ->
                val f = id("blur")
                defs.append("<filter id=\"$f\" x=\"-50%\" y=\"-50%\" width=\"200%\" height=\"200%\"><feGaussianBlur stdDeviation=\"${num(e.radius / 2f)}\"/></filter>\n")
                filters += f
            }
            out.append("<g${opacity(n.opacity)}${label(n)}${if (filters.isNotEmpty()) " filter=\"url(#${filters.first()})\"" else ""}>\n")
            if (n.kind != NodeKind.Line) n.fills.filter { it.visible }.forEach { f ->
                out.append("<path d=\"$d\"$rule${fillAttrs(f, box)}/>\n")
            }
            fx.firstOrNull { it.kind == EffectKind.Noise && it.amount > 0f }?.takeIf { n.kind != NodeKind.Line }?.let { e ->
                // Grey grain, kept inside the shape, mixed like the renderer's overlay.
                val f = id("noise")
                defs.append("<filter id=\"$f\" x=\"0\" y=\"0\" width=\"100%\" height=\"100%\"><feTurbulence type=\"fractalNoise\" baseFrequency=\"0.9\" numOctaves=\"2\" seed=\"7\"/><feColorMatrix type=\"saturate\" values=\"0\"/></filter>\n")
                val c = id("clip")
                defs.append("<clipPath id=\"$c\"><path d=\"$d\"$rule/></clipPath>\n")
                val b = StudioRender.bounds(n)
                out.append("<rect x=\"${num(b.left)}\" y=\"${num(b.top)}\" width=\"${num(b.width())}\" height=\"${num(b.height())}\" filter=\"url(#$f)\" clip-path=\"url(#$c)\" opacity=\"${num(e.amount)}\" style=\"mix-blend-mode:overlay\"/>\n")
            }
            n.stroke?.takeIf { it.visible && it.width > 0f }?.let { s -> stroke(n, s, d, rule, out) }
            out.append("</g>\n")
        }

        private fun stroke(n: Node, s: Stroke, d: String, rule: String, out: StringBuilder) {
            val base = " fill=\"none\" stroke=\"${hex(s.color)}\"${alphaAttr("stroke-opacity", s.color)}" +
                " stroke-linecap=\"${if (s.round) "round" else "butt"}\" stroke-linejoin=\"${if (s.round) "round" else "miter"}\"" +
                if (s.dash > 0f) " stroke-dasharray=\"${num(s.dash)} ${num(s.dash * 0.8f)}\"" else ""
            val closed = n.kind != NodeKind.Line
            when {
                !closed || s.align == StrokeAlign.Center -> out.append("<path d=\"$d\"$base stroke-width=\"${num(s.width)}\"/>\n")
                s.align == StrokeAlign.Inside -> {
                    // Twice as wide, cut to the inside of the shape: the inner half remains.
                    val c = id("in")
                    defs.append("<clipPath id=\"$c\"><path d=\"$d\"$rule/></clipPath>\n")
                    out.append("<path d=\"$d\"$base stroke-width=\"${num(s.width * 2)}\" clip-path=\"url(#$c)\"/>\n")
                }
                else -> {
                    // Twice as wide, with the shape itself masked away: the outer half remains.
                    val m = id("out")
                    defs.append("<mask id=\"$m\" maskUnits=\"userSpaceOnUse\" x=\"-10000\" y=\"-10000\" width=\"20000\" height=\"20000\"><rect x=\"-10000\" y=\"-10000\" width=\"20000\" height=\"20000\" fill=\"#fff\"/><path d=\"$d\"$rule fill=\"#000\"/></mask>\n")
                    out.append("<path d=\"$d\"$base stroke-width=\"${num(s.width * 2)}\" mask=\"url(#$m)\"/>\n")
                }
            }
        }

        /** Renders what is under the shape, blurs it like the board does, and embeds it clipped to the shape. */
        private fun backdrop(shape: Path, d: String, rule: String, radius: Float, below: List<Node>, out: StringBuilder) {
            val b = RectF().also { shape.computeBounds(it, true) }
            val under = StudioRender.renderFrame(frame.copy(nodes = below), 1f)
            val pad = radius * 2
            val l = (b.left - pad).toInt().coerceIn(0, under.width - 1); val t = (b.top - pad).toInt().coerceIn(0, under.height - 1)
            val r = (b.right + pad).toInt().coerceIn(l + 1, under.width); val bt = (b.bottom + pad).toInt().coerceIn(t + 1, under.height)
            val piece = StudioRender.blurBitmap(Bitmap.createBitmap(under, l, t, r - l, bt - t), radius)
            val c = id("glass")
            defs.append("<clipPath id=\"$c\"><path d=\"$d\"$rule/></clipPath>\n")
            out.append("<image x=\"$l\" y=\"$t\" width=\"${r - l}\" height=\"${bt - t}\" clip-path=\"url(#$c)\" xlink:href=\"data:image/png;base64,${png(piece)}\"/>\n")
        }

        /** fill="..." plus any gradient or picture it needs, laid across [box] like the renderer does. */
        fun fillAttrs(f: Fill, box: RectF): String = when (f.kind) {
            FillKind.Solid -> " fill=\"${hex(f.color)}\" fill-opacity=\"${num(alpha(f.color) * f.opacity)}\""
            FillKind.Linear -> {
                val rad = Math.toRadians(f.angle.toDouble())
                val dx = (cos(rad) * box.width() / 2).toFloat(); val dy = (sin(rad) * box.height() / 2).toFloat()
                val g = id("lin")
                defs.append("<linearGradient id=\"$g\" gradientUnits=\"userSpaceOnUse\" x1=\"${num(box.centerX() - dx)}\" y1=\"${num(box.centerY() - dy)}\" x2=\"${num(box.centerX() + dx)}\" y2=\"${num(box.centerY() + dy)}\">")
                defs.append(stops(f)).append("</linearGradient>\n")
                " fill=\"url(#$g)\" fill-opacity=\"${num(f.opacity)}\""
            }
            FillKind.Radial -> {
                val g = id("rad")
                defs.append("<radialGradient id=\"$g\" gradientUnits=\"userSpaceOnUse\" cx=\"${num(box.centerX())}\" cy=\"${num(box.centerY())}\" r=\"${num(max(1f, max(box.width(), box.height()) / 2f))}\">")
                defs.append(stops(f)).append("</radialGradient>\n")
                " fill=\"url(#$g)\" fill-opacity=\"${num(f.opacity)}\""
            }
            FillKind.Image -> {
                val bytes = f.image?.let { runCatching { File(it).readBytes() }.getOrNull() }
                if (bytes == null) " fill=\"#BDBDBD\"" else {
                    val mime = if (bytes.size > 3 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()) "image/jpeg" else "image/png"
                    val p = id("pic")
                    // The picture covers the box, centred (same as the renderer's centre-crop).
                    defs.append("<pattern id=\"$p\" patternUnits=\"userSpaceOnUse\" x=\"${num(box.left)}\" y=\"${num(box.top)}\" width=\"${num(box.width())}\" height=\"${num(box.height())}\">")
                    defs.append("<image width=\"${num(box.width())}\" height=\"${num(box.height())}\" preserveAspectRatio=\"xMidYMid slice\" xlink:href=\"data:$mime;base64,${Base64.encodeToString(bytes, Base64.NO_WRAP)}\"/></pattern>\n")
                    " fill=\"url(#$p)\" fill-opacity=\"${num(f.opacity)}\""
                }
            }
        }

        private fun stops(f: Fill) =
            "<stop offset=\"0\" stop-color=\"${hex(f.color)}\"${alphaAttr("stop-opacity", f.color)}/><stop offset=\"1\" stop-color=\"${hex(f.color2)}\"${alphaAttr("stop-opacity", f.color2)}/>"

        private fun label(n: Node) = " id=\"n${n.id}_${n.name.ifBlank { n.kind.name }.filter { it.isLetterOrDigit() }.take(24)}\""
    }

    /** SVG path data for an Android path: moves, lines, quadratic and cubic curves (conics become quadratics). */
    fun pathData(p: Path): String {
        val sb = StringBuilder()
        for (seg: PathSegment in p.iterator(PathIterator.ConicEvaluation.AsQuadratics, 0.25f)) {
            val pts = seg.points
            when (seg.type) {
                PathSegment.Type.Move -> sb.append('M').pt(pts[0])
                PathSegment.Type.Line -> sb.append('L').pt(pts[1])
                PathSegment.Type.Quadratic -> sb.append('Q').pt(pts[1]).append(' ').pt(pts[2])
                PathSegment.Type.Cubic -> sb.append('C').pt(pts[1]).append(' ').pt(pts[2]).append(' ').pt(pts[3])
                PathSegment.Type.Close -> sb.append('Z')
                PathSegment.Type.Done -> break
                else -> {} // conics are already turned into quadratics
            }
        }
        return sb.toString()
    }

    private fun StringBuilder.pt(p: android.graphics.PointF) = append(num(p.x)).append(' ').append(num(p.y))

    /** Skia's blur radius to a Gaussian standard deviation. */
    private fun sigma(radius: Float) = radius * 0.57735f + 0.5f

    private fun alpha(c: Int) = Color.alpha(c) / 255f
    private fun alphaAttr(name: String, c: Int) = if (Color.alpha(c) == 255) "" else " $name=\"${num(alpha(c))}\""
    private fun opacity(o: Float) = if (o >= 1f) "" else " opacity=\"${num(o)}\""
    private fun hex(c: Int) = String.format(Locale.US, "#%06X", c and 0xFFFFFF)

    /** Two decimals at most, no trailing zeros, always a dot (never a comma in other languages). */
    private fun num(v: Float): String {
        val s = String.format(Locale.US, "%.2f", v).trimEnd('0').trimEnd('.')
        return if (s == "-0") "0" else s
    }

    private fun png(b: Bitmap): String = ByteArrayOutputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it); Base64.encodeToString(it.toByteArray(), Base64.NO_WRAP) }

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}
