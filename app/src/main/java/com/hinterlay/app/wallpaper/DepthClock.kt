package com.hinterlay.app.wallpaper

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import com.hinterlay.app.editor.FontChoice
import com.hinterlay.app.render.Compositor
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar

/**
 * Depth-effect lock-screen clock wallpaper.
 *
 * A big clock is slipped *behind* the detected subject of a photo. Setting it always installs the
 * live wallpaper [DepthClockWallpaperService], which draws our own clock between the photo and the
 * subject cut-out ([DepthScene]) with a light tilt parallax, from planes baked by the same code the
 * editor previews with. There is no still-image version: a still can't tick. Everything stays on
 * the phone.
 */

// ---- Config ----------------------------------------------------------------------------------

/**
 * How the clock digits are decorated. One pick at a time (stored by name so new effects don't break
 * old saves). [PHOTO] fills the digits with the photo behind them — a see-through, depth-true look.
 */
enum class ClockEffect(val label: String) {
    NONE("None"),
    SHADOW("Shadow"),
    OUTLINE("Outline"),
    GLOW("Glow"),
    GRADIENT("Gradient"),
    PHOTO("Photo fill"),
}

/**
 * All the styling the depth clock needs, as a value saved to disk. Geometry is relative to the
 * image so the editor preview and the full-size wallpaper render identically. [fontName] stores a
 * [FontChoice] by name so new fonts don't break old saves.
 */
data class DepthClockConfig(
    val twentyFour: Boolean = false,
    /** Stack the hour above the minute (big iOS-style clock) instead of HH:MM on one line. */
    val vertical: Boolean = false,
    /** Show the colon between hour and minute (horizontal layout only). */
    val separator: Boolean = true,
    val showDate: Boolean = true,
    /** A [java.text.SimpleDateFormat] pattern for the date line. */
    val dateFormat: String = "EEE, MMM d",
    val fontName: String = FontChoice.ANTON.name,
    val color: Int = 0xFFFFFFFF.toInt(),
    /** Centre of the clock, 0..1 of image width / height. */
    val x: Float = 0.5f,
    val y: Float = 0.40f,
    /** Height of the time digits as a fraction of image width. */
    val sizeRel: Float = 0.30f,
    /** Date height as a fraction of image width. */
    val dateSizeRel: Float = 0.055f,
    /** Draw the clock behind the subject (the depth effect) rather than in front. */
    val behind: Boolean = true,
    /** Digit decoration ([ClockEffect] by name). */
    val effect: String = ClockEffect.NONE.name,
    /** Darken the back plane (the "wash"), 0 = none .. 1 = black, so the clock reads clearly. */
    val dim: Float = 0f,
    /** Saturation of the back plane, 0 = greyscale, 1 = untouched, up to 2 = punchy. */
    val saturation: Float = 1f,
    /** Darken the corners of the back plane, 0 = none .. 1 = strong. */
    val vignette: Float = 0f,
    /** Framing on the phone screen: centre of the visible window (0..1 of the image) and zoom (1 = just covers the screen). */
    val frameX: Float = 0.5f,
    val frameY: Float = 0.5f,
    val frameZoom: Float = DepthFrame.MIN_ZOOM,
    /** Show the clock on the home screen too (when the wallpaper is also the home screen's). Off = photo only at home. */
    val onHome: Boolean = false,
    /**
     * The phone screen's width / height. When set, the clock is laid out in the part of the photo the
     * screen shows ([box]), like a lock-screen clock, so it never runs off the phone. 0 = whole photo
     * (designs saved before framing existed).
     */
    val aspect: Float = 0f,
    /** Text between hour and minute when [separator] is on: ":" "." or "" (digits run together). */
    val sep: String = ":",
    /** Extra letter spacing of the big digits, in ems (-0.15 tight .. 0.4 airy). */
    val spacing: Float = 0f,
    /** Date line above the time (like a lock screen) instead of below. */
    val dateAbove: Boolean = false,
    /** Date in capitals. */
    val dateUpper: Boolean = false,
    // ---- 3D: applied to the whole clock block around its centre ----
    /** Tilt toward/away like a page (rotation about the horizontal axis), degrees -60..60. */
    val tiltX: Float = 0f,
    /** Turn left/right like a door (rotation about the vertical axis), degrees -60..60. */
    val tiltY: Float = 0f,
    /** Flat rotation, degrees -180..180. */
    val rotation: Float = 0f,
    /** Horizontal skew (italic lean), -1..1. */
    val skew: Float = 0f,
    /** Horizontal stretch, 0.5 (narrow) .. 2 (wide). */
    val stretch: Float = 1f,
    /** Extruded 3D thickness of the digits, 0 = flat .. 1 = deep. */
    val depth: Float = 0f,
) {
    /** True when any 3D setting is away from flat. */
    val has3d: Boolean get() = tiltX != 0f || tiltY != 0f || rotation != 0f || skew != 0f || stretch != 1f || depth > 0f

    val frame: DepthFrame get() = DepthFrame(frameX, frameY, frameZoom)

    /** The area the clock is placed in, in image pixels: the framed screen window, or the whole photo. */
    fun box(imgW: Int, imgH: Int): android.graphics.RectF =
        if (aspect > 0f) frame.window(imgW, imgH, aspect) else android.graphics.RectF(0f, 0f, imgW.toFloat(), imgH.toFloat())

    /**
     * The photo reframed on the phone screen: the visible window moved by ([dx], [dy]) image pixels
     * and zoomed by [k], kept inside the photo. The clock sits in that window, so it stays where it
     * is on the phone while the photo moves behind it.
     */
    fun framed(imgW: Int, imgH: Int, dx: Float, dy: Float, k: Float): DepthClockConfig {
        if (aspect <= 0f) return this
        val f = frame.moved(imgW, imgH, aspect, dx, dy, k)
        return copy(frameX = f.cx, frameY = f.cy, frameZoom = f.zoom)
    }

    /** This clock moved by ([dx], [dy]) image pixels and its size scaled by [zoom], kept inside its box. */
    fun moved(imgW: Int, imgH: Int, dx: Float, dy: Float, zoom: Float): DepthClockConfig {
        val b = box(imgW, imgH)
        return copy(
            x = (x + dx / b.width()).coerceIn(0.05f, 0.95f),
            y = (y + dy / b.height()).coerceIn(0.05f, 0.95f),
            sizeRel = (sizeRel * zoom).coerceIn(0.15f, 0.7f),
        )
    }

    val fontChoice: FontChoice
        get() = runCatching { FontChoice.valueOf(fontName) }.getOrDefault(FontChoice.ANTON)

    val clockEffect: ClockEffect
        get() = runCatching { ClockEffect.valueOf(effect) }.getOrDefault(ClockEffect.NONE)

    fun toJson(): String = JSONObject().apply {
        put("twentyFour", twentyFour)
        put("vertical", vertical)
        put("separator", separator)
        put("showDate", showDate)
        put("dateFormat", dateFormat)
        put("fontName", fontName)
        put("color", color)
        put("x", x.toDouble())
        put("y", y.toDouble())
        put("sizeRel", sizeRel.toDouble())
        put("dateSizeRel", dateSizeRel.toDouble())
        put("behind", behind)
        put("effect", effect)
        put("dim", dim.toDouble())
        put("saturation", saturation.toDouble())
        put("vignette", vignette.toDouble())
        put("frameX", frameX.toDouble())
        put("frameY", frameY.toDouble())
        put("frameZoom", frameZoom.toDouble())
        put("onHome", onHome)
        put("aspect", aspect.toDouble())
        put("sep", sep)
        put("spacing", spacing.toDouble())
        put("dateAbove", dateAbove)
        put("dateUpper", dateUpper)
        put("tiltX", tiltX.toDouble())
        put("tiltY", tiltY.toDouble())
        put("rotation", rotation.toDouble())
        put("skew", skew.toDouble())
        put("stretch", stretch.toDouble())
        put("depth", depth.toDouble())
    }.toString()

    companion object {
        fun fromJson(text: String): DepthClockConfig = runCatching {
            val o = JSONObject(text)
            val d = DepthClockConfig()
            DepthClockConfig(
                twentyFour = o.optBoolean("twentyFour", d.twentyFour),
                vertical = o.optBoolean("vertical", d.vertical),
                separator = o.optBoolean("separator", d.separator),
                showDate = o.optBoolean("showDate", d.showDate),
                dateFormat = o.optString("dateFormat", d.dateFormat),
                fontName = o.optString("fontName", d.fontName),
                color = o.optInt("color", d.color),
                x = o.optDouble("x", d.x.toDouble()).toFloat(),
                y = o.optDouble("y", d.y.toDouble()).toFloat(),
                sizeRel = o.optDouble("sizeRel", d.sizeRel.toDouble()).toFloat(),
                dateSizeRel = o.optDouble("dateSizeRel", d.dateSizeRel.toDouble()).toFloat(),
                behind = o.optBoolean("behind", d.behind),
                effect = o.optString("effect", d.effect),
                dim = o.optDouble("dim", d.dim.toDouble()).toFloat(),
                saturation = o.optDouble("saturation", d.saturation.toDouble()).toFloat(),
                vignette = o.optDouble("vignette", d.vignette.toDouble()).toFloat(),
                frameX = o.optDouble("frameX", d.frameX.toDouble()).toFloat(),
                frameY = o.optDouble("frameY", d.frameY.toDouble()).toFloat(),
                frameZoom = o.optDouble("frameZoom", d.frameZoom.toDouble()).toFloat(),
                onHome = o.optBoolean("onHome", d.onHome),
                aspect = o.optDouble("aspect", d.aspect.toDouble()).toFloat(),
                sep = o.optString("sep", d.sep),
                spacing = o.optDouble("spacing", d.spacing.toDouble()).toFloat(),
                dateAbove = o.optBoolean("dateAbove", d.dateAbove),
                dateUpper = o.optBoolean("dateUpper", d.dateUpper),
                tiltX = o.optDouble("tiltX", d.tiltX.toDouble()).toFloat(),
                tiltY = o.optDouble("tiltY", d.tiltY.toDouble()).toFloat(),
                rotation = o.optDouble("rotation", d.rotation.toDouble()).toFloat(),
                skew = o.optDouble("skew", d.skew.toDouble()).toFloat(),
                stretch = o.optDouble("stretch", d.stretch.toDouble()).toFloat(),
                depth = o.optDouble("depth", d.depth.toDouble()).toFloat(),
            )
        }.getOrDefault(DepthClockConfig())
    }
}

// ---- Storage ---------------------------------------------------------------------------------

/**
 * Holds the baked depth planes ([DepthPlanes], cut to the framed part of the photo at screen size)
 * and the config the live wallpaper reads. All local, in filesDir/depthclock.
 */
object DepthClockStore {
    private fun dir(context: Context) = File(context.filesDir, "depthclock").apply { mkdirs() }
    fun back(context: Context) = File(dir(context), "back.jpg")
    private fun mid(context: Context) = File(dir(context), "mid.png")
    private fun subject(context: Context) = File(dir(context), "subject.png")
    private fun top(context: Context) = File(dir(context), "top.png")
    /** Older versions kept the subject (plus front text) here, over a whole-photo back plane. */
    private fun legacyFront(context: Context) = File(dir(context), "front.png")
    private fun metaFile(context: Context) = File(dir(context), "meta.json")
    private fun configFile(context: Context) = File(dir(context), "config.json")

    /** True once a wallpaper has been prepared. */
    fun hasWallpaper(context: Context) = back(context).exists()

    /** Changes every time a new design is saved, so a running wallpaper knows to reload. */
    fun stamp(context: Context): Long = maxOf(metaFile(context).lastModified(), configFile(context).lastModified())

    /** Saves [planes] (already framed) and [config]. Written meta last, so a reader never sees half a set. */
    fun write(context: Context, planes: DepthPlanes, config: DepthClockConfig) {
        com.hinterlay.app.cloud.Track.event("depth_clock_set")
        fun png(f: File, b: Bitmap?) {
            if (b == null) { f.delete(); return }
            val tmp = File(f.path + ".tmp")
            FileOutputStream(tmp).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            tmp.renameTo(f)
        }
        val bt = File(back(context).path + ".tmp")
        FileOutputStream(bt).use { planes.back.compress(Bitmap.CompressFormat.JPEG, 94, it) }
        bt.renameTo(back(context))
        png(mid(context), planes.mid)
        png(subject(context), planes.subject)
        png(top(context), planes.top)
        legacyFront(context).delete()
        saveConfig(context, config)
        val r = planes.region
        metaFile(context).writeText(JSONObject().apply {
            put("imgW", planes.imgW); put("imgH", planes.imgH)
            put("l", r.left.toDouble()); put("t", r.top.toDouble()); put("r", r.right.toDouble()); put("b", r.bottom.toDouble())
            put("vignette", planes.adjustVignette.toDouble())
        }.toString())
    }

    fun saveConfig(context: Context, config: DepthClockConfig) {
        runCatching { configFile(context).writeText(config.toJson()) }
    }

    fun config(context: Context): DepthClockConfig {
        val f = configFile(context)
        return if (f.exists()) DepthClockConfig.fromJson(f.readText()) else DepthClockConfig()
    }

    /** Reads the saved planes back (null when nothing is set). Understands the older two-plane save. */
    fun load(context: Context): DepthPlanes? = runCatching {
        val back = BitmapFactory.decodeFile(back(context).path) ?: return null
        fun png(f: File) = if (f.exists()) BitmapFactory.decodeFile(f.path) else null
        val meta = metaFile(context)
        if (!meta.exists()) {
            // Saved by an older version: whole photo, subject + front text in one plane.
            return DepthPlanes(back.width, back.height, android.graphics.RectF(0f, 0f, back.width.toFloat(), back.height.toFloat()),
                back, null, png(legacyFront(context)), null, 0f)
        }
        val o = JSONObject(meta.readText())
        DepthPlanes(
            o.getInt("imgW"), o.getInt("imgH"),
            android.graphics.RectF(o.getDouble("l").toFloat(), o.getDouble("t").toFloat(), o.getDouble("r").toFloat(), o.getDouble("b").toFloat()),
            back, png(mid(context)), png(subject(context)), png(top(context)), o.optDouble("vignette", 0.0).toFloat(),
        )
    }.getOrNull()

    /** The system screen that previews our live wallpaper and lets the user set it. */
    fun setIntent(context: Context): Intent =
        Intent(android.app.WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(
            android.app.WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
            ComponentName(context, DepthClockWallpaperService::class.java),
        )
}

// ---- Time formatting -------------------------------------------------------------------------

/** The strings the clock shows: the hour, the minute, and the separator drawn between them. */
data class ClockParts(val hour: String, val minute: String, val separator: String)

object DepthClockFormat {

    /**
     * The hour text, minute text, and separator for the current time, honouring the 12/24-hour
     * and separator settings in [config].
     */
    fun timeParts(config: DepthClockConfig, cal: Calendar): ClockParts {
        val h24 = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val hour = if (config.twentyFour) {
            String.format(java.util.Locale.US, "%02d", h24)
        } else {
            // 12-hour: 0 and 12 both read as "12"; 13..23 wrap to 1..11. No leading zero, no AM/PM on the big digits.
            ((h24 % 12).let { if (it == 0) 12 else it }).toString()
        }
        return ClockParts(hour, String.format(java.util.Locale.US, "%02d", minute), config.sep)
    }

    /** The date line (empty when hidden or the pattern is invalid). */
    fun dateText(config: DepthClockConfig, cal: Calendar): String =
        if (!config.showDate) "" else runCatching {
            java.text.SimpleDateFormat(config.dateFormat, java.util.Locale.getDefault()).format(cal.time)
                .let { if (config.dateUpper) it.uppercase(java.util.Locale.getDefault()) else it }
        }.getOrDefault("")

    /** The time as one line, as the big digits show it (stacked clocks join with a space). */
    fun timeLine(config: DepthClockConfig, cal: Calendar): String {
        val p = timeParts(config, cal)
        return "${p.hour}${if (config.separator && !config.vertical) p.separator else " "}${p.minute}"
    }
}

// ---- Renderer --------------------------------------------------------------------------------

/**
 * Draws the clock in image-pixel space. The same routine is used by the editor preview and the
 * live wallpaper, so what you style is exactly what you get. The caller sets up the canvas
 * transform (scale / position / parallax); this just paints into image coordinates.
 */
object ClockRenderer {

    private class Line(val text: String, val paint: Paint, val big: Boolean)

    /** The laid-out clock block: lines with their paints (already shrunk to fit), centre and height. */
    private class Layout(val lines: List<Line>, val cx: Float, val top: Float, val height: Float, val width: Float, val size: Float)

    private fun layout(imgW: Int, imgH: Int, config: DepthClockConfig, cal: Calendar): Layout {
        val parts = DepthClockFormat.timeParts(config, cal)
        // Laid out in the screen's window of the photo (or the whole photo for old designs).
        val box = config.box(imgW, imgH)
        val bw = box.width()
        val bh = box.height()
        val size = (config.sizeRel * bw).coerceAtLeast(8f)
        val big = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Compositor.typeface(config.fontChoice, 900, false)
            textSize = size
            color = config.color
            textAlign = Paint.Align.CENTER
            letterSpacing = config.spacing.coerceIn(-0.2f, 0.6f)
        }
        val small = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Compositor.typeface(config.fontChoice, 700, false)
            textSize = (config.dateSizeRel * bw).coerceAtLeast(6f)
            color = config.color
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.08f
        }
        val lines = ArrayList<Line>()
        if (config.vertical) {
            lines.add(Line(parts.hour, big, true))
            lines.add(Line(parts.minute, big, true))
        } else {
            val sep = if (config.separator) parts.separator else " "
            lines.add(Line("${parts.hour}$sep${parts.minute}", big, true))
        }
        val date = DepthClockFormat.dateText(config, cal)
        if (date.isNotEmpty()) {
            if (config.dateAbove) lines.add(0, Line(date, small, false)) else lines.add(Line(date, small, false))
        }
        // Shrink to fit: the size setting is a target, but a wide line (e.g. "03:22") must never
        // overflow the frame. Scale every line by the same factor so proportions are kept, and
        // only ever shrink — never enlarge past the chosen size. Stretch widens the block, so it counts.
        val stretch = config.stretch.coerceIn(0.5f, 2f)
        var widest = lines.maxOf { it.paint.measureText(it.text) }.coerceAtLeast(1f) * stretch
        var totalH = lines.fold(0f) { acc, l -> val fm = l.paint.fontMetrics; acc + (fm.descent - fm.ascent) }
        val fit = kotlin.math.min(1f, kotlin.math.min(bw * 0.92f / widest, bh * 0.9f / totalH.coerceAtLeast(1f)))
        if (fit < 1f) {
            lines.forEach { it.paint.textSize = it.paint.textSize * fit }
            totalH *= fit; widest *= fit
        }
        val cx = box.left + config.x * bw
        val top = box.top + config.y * bh - totalH / 2f
        return Layout(lines, cx, top, totalH, widest, big.textSize)
    }

    private val camera = ThreadLocal.withInitial { android.graphics.Camera() }

    /**
     * The 3D transform of the clock block around its centre ([cx], [cy]): perspective tilt about
     * the horizontal and vertical axes, flat rotation, skew and horizontal stretch. Null when flat.
     * The perspective is worked out at a fixed reference size, so a big and a small clock tilt the
     * same way whatever the photo's resolution.
     */
    fun transform(config: DepthClockConfig, cx: Float, cy: Float, size: Float): android.graphics.Matrix? {
        val tiltX = config.tiltX.coerceIn(-70f, 70f)
        val tiltY = config.tiltY.coerceIn(-70f, 70f)
        val stretch = config.stretch.coerceIn(0.5f, 2f)
        val skew = config.skew.coerceIn(-1.5f, 1.5f)
        if (tiltX == 0f && tiltY == 0f && config.rotation == 0f && skew == 0f && stretch == 1f) return null
        val m = android.graphics.Matrix()
        // Flat parts first (applied to the text closest to its own shape): stretch, then lean.
        m.postScale(stretch, 1f)
        m.postSkew(-skew * 0.5f, 0f)
        m.postRotate(config.rotation)
        if (tiltX != 0f || tiltY != 0f) {
            val ref = 380f
            val k = (size / ref).coerceAtLeast(0.01f)
            val cam = android.graphics.Matrix()
            camera.get()!!.apply {
                save()
                rotateX(tiltX)
                rotateY(-tiltY)
                getMatrix(cam)
                restore()
            }
            m.postScale(1f / k, 1f / k)
            m.postConcat(cam)
            m.postScale(k, k)
        }
        m.preTranslate(-cx, -cy)
        m.postTranslate(cx, cy)
        return m
    }

    /**
     * Where the clock block (time and date) sits, in image pixels, with the same shrink-to-fit and
     * 3D transform as [draw]. Used to grab the clock with a finger.
     */
    fun bounds(imgW: Int, imgH: Int, config: DepthClockConfig, cal: Calendar): android.graphics.RectF {
        val l = layout(imgW, imgH, config, cal)
        val cy = l.top + l.height / 2f
        val r = android.graphics.RectF(l.cx - l.width / 2f, l.top, l.cx + l.width / 2f, l.top + l.height)
        // The stretch is already in the width; map the rest of the transform.
        transform(config.copy(stretch = 1f), l.cx, cy, l.size)?.mapRect(r)
        return r
    }

    /**
     * @param fillSource the back-plane photo, used only by [ClockEffect.PHOTO] to fill the digits
     *   with the image behind them. Everything else ignores it.
     */
    fun draw(
        canvas: Canvas, imgW: Int, imgH: Int, config: DepthClockConfig, cal: Calendar,
        fillSource: Bitmap? = null, fillMatrix: android.graphics.Matrix? = null,
    ) {
        val l = layout(imgW, imgH, config, cal)
        val lines = l.lines
        val cx = l.cx
        val blockTop = l.top
        val totalH = l.height
        val big = lines.first { it.big }.paint
        val small = lines.firstOrNull { !it.big }?.paint ?: Paint(big)
        val heights = lines.map { val fm = it.paint.fontMetrics; fm.descent - fm.ascent }

        val m = transform(config, cx, blockTop + totalH / 2f, l.size)
        // Photo fill samples the photo in image space: undo the clock's own transform for it.
        val fill = if (m != null && config.clockEffect == ClockEffect.PHOTO) {
            android.graphics.Matrix().also { inv ->
                if (m.invert(inv)) { fillMatrix?.let { inv.preConcat(it) } }
            }
        } else fillMatrix

        // Decorate the digit paints for the chosen effect (shadow/glow/gradient/photo). The big
        // digits take every effect; the date shares shadow/glow but keeps a solid fill so it stays
        // legible. Outline is drawn as a separate stroke pass below.
        applyEffect(config.clockEffect, big, small, cx, blockTop, totalH, config.color, fillSource, fill)
        val stroke: Paint? = if (config.clockEffect == ClockEffect.OUTLINE) {
            Paint(big).apply {
                style = Paint.Style.STROKE
                strokeWidth = big.textSize * 0.045f
                color = outlineColor(config.color)
                shader = null
                clearShadowLayer()
            }
        } else null
        // Extruded thickness: copies of the digits stepped down-right in a darker shade, drawn
        // under the face, so the numbers read as solid 3D blocks.
        val depth = config.depth.coerceIn(0f, 1f)
        val side: Paint? = if (depth > 0f) Paint(big).apply {
            shader = null
            clearShadowLayer()
            color = blend(config.color, 0xFF000000.toInt(), if (luminance(config.color) < 0.2f) 0f else 0.55f)
                .let { if (luminance(config.color) < 0.2f) blend(it, 0xFFFFFFFF.toInt(), 0.35f) else it }
        } else null

        val save = canvas.save()
        if (m != null) canvas.concat(m)
        var top = blockTop
        for (i in lines.indices) {
            val line = lines[i]
            val fm = line.paint.fontMetrics
            val baseline = top - fm.ascent
            if (side != null && line.big) {
                side.textSize = line.paint.textSize
                val reach = line.paint.textSize * 0.09f * depth
                val steps = (reach / 1.2f).toInt().coerceIn(1, 40)
                for (k in steps downTo 1) {
                    val t = reach * k / steps
                    canvas.drawText(line.text, cx + t * 0.55f, baseline + t, side)
                }
            }
            if (stroke != null && line.big) {
                stroke.textSize = line.paint.textSize
                canvas.drawText(line.text, cx, baseline, stroke)
            }
            canvas.drawText(line.text, cx, baseline, line.paint)
            top += heights[i]
        }
        canvas.restoreToCount(save)
    }

    /** Configure [big] (and, where it helps, [small]) in place for [effect]. */
    private fun applyEffect(
        effect: ClockEffect,
        big: Paint,
        small: Paint,
        cx: Float,
        blockTop: Float,
        blockH: Float,
        color: Int,
        fillSource: Bitmap?,
        fillMatrix: android.graphics.Matrix?,
    ) {
        when (effect) {
            ClockEffect.NONE, ClockEffect.OUTLINE -> Unit // solid fill (outline adds a stroke pass)
            ClockEffect.SHADOW -> {
                big.setShadowLayer(big.textSize * 0.06f, 0f, big.textSize * 0.045f, 0x80000000.toInt())
                small.setShadowLayer(small.textSize * 0.08f, 0f, small.textSize * 0.06f, 0x80000000.toInt())
            }
            ClockEffect.GLOW -> {
                big.setShadowLayer(big.textSize * 0.18f, 0f, 0f, glowColor(color))
                small.setShadowLayer(small.textSize * 0.18f, 0f, 0f, glowColor(color))
            }
            ClockEffect.PHOTO -> {
                // Digits become a window onto the photo behind them. The shader samples the back
                // plane in image coordinates, so it lines up with the scene under the clock.
                if (fillSource != null) {
                    big.shader = BitmapShader(fillSource, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                        .apply { fillMatrix?.let { setLocalMatrix(it) } }
                }
            }
            ClockEffect.GRADIENT -> {
                // Fade the big digits from a lighter tint at the top to a darker shade at the
                // bottom — a quiet "metallic" fall. Both stops are blended from the chosen colour
                // (toward white, toward black), so it stays on-brand and still reads whether the
                // clock is white, black, or an accent. The date keeps its solid fill.
                val top = blend(color, 0xFFFFFFFF.toInt(), 0.40f)
                val bottom = blend(color, 0xFF000000.toInt(), 0.30f)
                big.shader = LinearGradient(cx, blockTop, cx, blockTop + blockH, top, bottom, Shader.TileMode.CLAMP)
            }
        }
    }

    /** Linear blend of [a] toward [b] by [t] (0 = a, 1 = b), keeping a's alpha. */
    private fun blend(a: Int, b: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        fun mix(shift: Int): Int {
            val ca = (a ushr shift) and 0xFF
            val cb = (b ushr shift) and 0xFF
            return (ca + (cb - ca) * k).toInt().coerceIn(0, 255)
        }
        val alpha = (a ushr 24) and 0xFF
        return (alpha shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }

    private fun luminance(color: Int): Float {
        val r = ((color ushr 16) and 0xFF) / 255f
        val g = ((color ushr 8) and 0xFF) / 255f
        val b = (color and 0xFF) / 255f
        return 0.2126f * r + 0.7152f * g + 0.0722f * b
    }

    /** Glow colour: a near-black clock glows white, otherwise the digits glow in their own colour. */
    private fun glowColor(color: Int): Int {
        val base = if (luminance(color) < 0.25f) 0xFFFFFFFF.toInt() else color
        return (base and 0x00FFFFFF) or (0xCC shl 24)
    }

    /** Outline colour: dark around light digits, light around dark ones. */
    private fun outlineColor(color: Int): Int =
        if (luminance(color) > 0.5f) 0xCC000000.toInt() else 0xCCFFFFFF.toInt()
}

// ---- Background treatment --------------------------------------------------------------------

/**
 * The "wash" over the back plane: saturation + dim as one colour-matrix filter, and a vignette as
 * a radial overlay. Applied to the soft back plane only, so the sharp subject keeps its full colour
 * and stands out. Both the editor preview and the live wallpaper call these, so they match.
 */
object DepthFx {

    /** A colour filter for the back plane from [DepthClockConfig.saturation] + [DepthClockConfig.dim], or null when both are neutral. */
    fun backFilter(config: DepthClockConfig): ColorMatrixColorFilter? {
        val sat = config.saturation.coerceIn(0f, 2f)
        val dim = config.dim.coerceIn(0f, 1f)
        if (sat == 1f && dim <= 0f) return null
        val cm = ColorMatrix().apply { setSaturation(sat) }
        if (dim > 0f) {
            val k = 1f - dim
            cm.postConcat(ColorMatrix(floatArrayOf(
                k, 0f, 0f, 0f, 0f,
                0f, k, 0f, 0f, 0f,
                0f, 0f, k, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            )))
        }
        return ColorMatrixColorFilter(cm)
    }

    /** Darken the corners of the back plane, in image coordinates. No-op when vignette is off. */
    fun drawVignette(canvas: Canvas, imgW: Int, imgH: Int, config: DepthClockConfig) {
        val v = config.vignette.coerceIn(0f, 1f)
        if (v <= 0f) return
        val box = config.box(imgW, imgH)
        val cx = box.centerX()
        val cy = box.centerY()
        val radius = kotlin.math.hypot(box.width() / 2.0, box.height() / 2.0).toFloat()
        val edge = ((v * 210f).toInt().coerceIn(0, 255) shl 24) // black, rising alpha toward the edge
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, cy, radius,
                intArrayOf(0x00000000, 0x00000000, edge),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, imgW.toFloat(), imgH.toFloat(), p)
    }
}
