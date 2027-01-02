package com.hinterlay.app.wallpaper

import com.hinterlay.app.editor.behindParts
import com.hinterlay.app.editor.frontParts
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.hinterlay.app.editor.TextLayer
import com.hinterlay.app.render.Compositor
import com.hinterlay.app.render.PhotoAdjust
import com.hinterlay.app.render.SubjectPlate
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Where the photo sits on the phone screen: the centre of the visible window (0..1 of the image)
 * and a zoom where 1 = the window just covers the screen. The window always keeps [ROOM] of spare
 * photo on every side, so the parallax can move the planes without ever showing an edge.
 */
data class DepthFrame(val cx: Float = 0.5f, val cy: Float = 0.5f, val zoom: Float = MIN_ZOOM) {

    /** The visible part of an [imgW] x [imgH] photo on a screen of [aspect] (width / height), in image pixels. */
    fun window(imgW: Int, imgH: Int, aspect: Float): RectF {
        val (baseW, baseH) = if (imgW / imgH.toFloat() > aspect) imgH * aspect to imgH.toFloat() else imgW.toFloat() to imgW / aspect
        val z = zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        val w = baseW / z
        val h = baseH / z
        val left = (cx * imgW - w / 2f).coerceIn(ROOM * w, max(ROOM * w, imgW - w - ROOM * w))
        val top = (cy * imgH - h / 2f).coerceIn(ROOM * h, max(ROOM * h, imgH - h - ROOM * h))
        return RectF(left, top, left + w, top + h)
    }

    /** [window] grown by the parallax room: the only part of the photo the wallpaper ever needs. */
    fun bakeRegion(imgW: Int, imgH: Int, aspect: Float): RectF {
        val r = window(imgW, imgH, aspect)
        val mx = r.width() * ROOM
        val my = r.height() * ROOM
        return RectF(max(0f, r.left - mx), max(0f, r.top - my), min(imgW.toFloat(), r.right + mx), min(imgH.toFloat(), r.bottom + my))
    }

    /** The same framing, moved by [dx], [dy] image pixels and zoomed by [k], kept inside the photo. */
    fun moved(imgW: Int, imgH: Int, aspect: Float, dx: Float, dy: Float, k: Float): DepthFrame {
        val z = (zoom * k).coerceIn(MIN_ZOOM, MAX_ZOOM)
        val w = window(imgW, imgH, aspect)
        val next = DepthFrame((w.centerX() + dx) / imgW, (w.centerY() + dy) / imgH, z)
        val c = next.window(imgW, imgH, aspect) // clamp the centre to where the window can really go
        return next.copy(cx = c.centerX() / imgW, cy = c.centerY() / imgH)
    }

    companion object {
        /** Spare photo kept around the window on each side, as a share of the window. */
        const val ROOM = 0.03f
        /** Smallest zoom that still leaves [ROOM] on both sides of the tighter axis. */
        const val MIN_ZOOM = 1f + 2f * ROOM
        const val MAX_ZOOM = 4f
    }
}

/** The phone's full screen size in pixels (what a wallpaper fills), as portrait (width, height). */
fun phoneScreenSize(context: Context): Pair<Int, Int> {
    val wm = context.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager
    val (w, h) = if (android.os.Build.VERSION.SDK_INT >= 30) {
        wm.maximumWindowMetrics.bounds.let { it.width() to it.height() }
    } else {
        val m = android.util.DisplayMetrics()
        @Suppress("DEPRECATION") wm.defaultDisplay.getRealMetrics(m)
        m.widthPixels to m.heightPixels
    }
    return min(w, h) to max(w, h)
}

/**
 * The depth clock as separate planes, cut to [region] of an [imgW] x [imgH] photo (image pixels):
 *  - [back]: the edited photo, with the subject's area filled with a soft clean background so the
 *    subject never shows twice when the planes slide apart;
 *  - [mid]: text and pictures placed behind the subject (null when none);
 *  - [subject]: the subject cut-out with smoothing (null when no subject was found);
 *  - [top]: text and pictures in front of the subject (null when none).
 * The clock itself is never baked: it's drawn live between [mid] and [subject].
 */
class DepthPlanes(
    val imgW: Int, val imgH: Int, val region: RectF,
    val back: Bitmap, val mid: Bitmap?, val subject: Bitmap?, val top: Bitmap?,
    /** The photo look's vignette (0..1), drawn live over the subject like the editor does. */
    val adjustVignette: Float,
) {
    fun recycle() { back.recycle(); mid?.recycle(); subject?.recycle(); top?.recycle() }
}

/**
 * One scene renderer for the depth clock, used by both the framing preview in the app and the live
 * wallpaper, so what the user frames is exactly what the lock screen shows. Mirrors the drawing
 * order of [Compositor.render] in clock mode, so the editor preview matches as well.
 */
object DepthScene {

    /** Parallax per plane, as a share of [AMP]: the background drifts one way, the subject the other. */
    private const val BACK = -0.45f
    private const val CLOCK = 0.2f
    private const val FRONT = 0.75f

    /** Largest plane movement, as a share of the screen width (kept under [DepthFrame.ROOM]). */
    private const val AMP = 0.026f

    private val dstIn = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }

    /**
     * Bakes [region] of the edited photo into planes, scaled by [scale] (<= 1). [photo] / [cutout]
     * are the photo and subject with the photo tools applied; the rest is the editor's state.
     */
    fun bake(
        photo: Bitmap, cutout: Bitmap?, layers: List<TextLayer>, edit: Compositor.SubjectEdit?,
        adjust: PhotoAdjust, plate: Bitmap?, region: RectF, scale: Float,
    ): DepthPlanes {
        val w = photo.width
        val h = photo.height
        val ow = max(2, (region.width() * scale).roundToInt())
        val oh = max(2, (region.height() * scale).roundToInt())
        fun plane(): Pair<Bitmap, Canvas> {
            val b = Bitmap.createBitmap(ow, oh, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            c.scale(ow / region.width(), oh / region.height())
            c.translate(-region.left, -region.top)
            return b to c
        }
        val base = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val colour = adjust.paint(base) ?: base
        val visible = layers.filter { it.visible }
        // A blended layer mixes with what's under it, so it's baked into the plane it sits on.
        fun plainOrNull(list: List<TextLayer>): Bitmap? = list.takeIf { it.isNotEmpty() }?.let { l ->
            plane().also { (_, c) -> l.forEach { Compositor.drawLayer(c, it, w, h) } }.first
        }
        val plain = { l: TextLayer -> l.blend == com.hinterlay.app.video.TextBlend.NORMAL }

        val (back, bc) = plane()
        bc.drawBitmap(photo, 0f, 0f, colour)
        if (cutout == null) {
            Compositor.drawSmoothLayer(bc, edit, adjust, w, h)
            visible.filterNot(plain).forEach { Compositor.drawLayer(bc, it, w, h) }
            return DepthPlanes(w, h, RectF(region), back, null, null, plainOrNull(visible.filter(plain)), adjust.vignette)
        }

        // The subject's area filled with the clean background, grown a little so no sharp edge peeks out.
        val cut = Compositor.bakeSubject(cutout, edit)
        val fill = plate ?: SubjectPlate.build(photo, cut)
        val grow = Paint().apply { maskFilter = BlurMaskFilter(max(2f, w * 0.014f), BlurMaskFilter.Blur.SOLID) }
        val offset = IntArray(2)
        val area = cut.extractAlpha(grow, offset)
        val saved = bc.saveLayer(null, null)
        bc.drawBitmap(fill, null, android.graphics.Rect(0, 0, w, h), colour)
        bc.drawBitmap(area, offset[0].toFloat(), offset[1].toFloat(), dstIn)
        bc.restoreToCount(saved)
        area.recycle()
        if (fill !== plate) fill.recycle()

        val behind = visible.behindParts()
        behind.filterNot(plain).forEach { Compositor.drawLayer(bc, it, w, h) }
        val mid = plainOrNull(behind.filter(plain))

        val (subject, sc) = plane()
        sc.drawBitmap(cut, 0f, 0f, colour)
        Compositor.drawSmoothLayer(sc, edit, adjust, w, h)
        cut.recycle()
        val front = visible.frontParts()
        front.filterNot(plain).forEach { Compositor.drawLayer(sc, it, w, h) }
        return DepthPlanes(w, h, RectF(region), back, mid, subject, plainOrNull(front.filter(plain)), adjust.vignette)
    }

    /**
     * Draws the scene filling a [sw] x [sh] screen, framed by [frame], at the time in [cal].
     * [tx], [ty] (-1..1) are the smoothed tilt; [clockAlpha] fades the clock (0 = hidden).
     */
    fun draw(
        c: Canvas, sw: Int, sh: Int, p: DepthPlanes, frame: DepthFrame, config: DepthClockConfig,
        cal: Calendar, tx: Float, ty: Float, clockAlpha: Float, paint: Paint,
    ) {
        val win = frame.window(p.imgW, p.imgH, sw / sh.toFloat())
        val s = max(sw / win.width(), sh / win.height())
        val amp = AMP * sw
        val region = p.region

        fun plane(f: Float, block: () -> Unit) {
            c.save()
            c.translate(sw / 2f - win.centerX() * s + tx * f * amp, sh / 2f - win.centerY() * s + ty * f * amp)
            c.scale(s, s)
            block()
            c.restore()
        }
        fun bmp(b: Bitmap?) { if (b != null) c.drawBitmap(b, null, region, paint) }
        fun clock() {
            if (clockAlpha <= 0.01f) return
            val m = Matrix().apply {
                setScale(region.width() / p.back.width, region.height() / p.back.height)
                postTranslate(region.left, region.top)
            }
            val layer = if (clockAlpha < 0.99f) c.saveLayerAlpha(null, (clockAlpha * 255).toInt()) else -1
            ClockRenderer.draw(c, p.imgW, p.imgH, config, cal, p.back, m)
            if (layer >= 0) c.restoreToCount(layer)
        }
        val vignette = p.adjustVignette.takeIf { it > 0.01f }?.let { PhotoAdjust(vignette = it) }

        c.drawColor(0xFF000000.toInt())
        plane(BACK) {
            paint.colorFilter = DepthFx.backFilter(config)
            bmp(p.back)
            paint.colorFilter = null
            DepthFx.drawVignette(c, p.imgW, p.imgH, config)
        }
        val behind = config.behind && p.subject != null
        plane(CLOCK) {
            bmp(p.mid)
            if (behind) clock()
        }
        plane(FRONT) {
            bmp(p.subject)
            vignette?.drawVignette(c, p.imgW, p.imgH)
            bmp(p.top)
            if (!behind) clock()
        }
    }
}

/**
 * In the editor: dims the parts of the photo the phone screen won't show and outlines the screen,
 * so the clock is edited exactly where it will sit. Draws in image coordinates.
 */
fun drawScreenGuide(c: Canvas, imgW: Int, imgH: Int, config: DepthClockConfig, strokePx: Float) {
    if (config.aspect <= 0f) return
    val box = config.box(imgW, imgH)
    val shade = Paint().apply { color = 0x99000000.toInt() }
    c.drawRect(0f, 0f, imgW.toFloat(), box.top, shade)
    c.drawRect(0f, box.bottom, imgW.toFloat(), imgH.toFloat(), shade)
    c.drawRect(0f, box.top, box.left, box.bottom, shade)
    c.drawRect(box.right, box.top, imgW.toFloat(), box.bottom, shade)
    val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = strokePx; color = 0xCCFFFFFF.toInt() }
    val r = box.width() * 0.08f
    c.drawRoundRect(box, r, r, line)
}

/**
 * The phone's tilt as a gentle -1..1 pair, from gravity (or the accelerometer). The resting angle
 * is learnt slowly, so holding the phone at any angle settles back to the middle.
 */
class TiltSensor(context: Context, private val onChange: () -> Unit) : SensorEventListener {
    private val sensors = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private var baseX = Float.NaN
    private var baseY = Float.NaN
    var targetX = 0f; private set
    var targetY = 0f; private set
    /** Smoothed values, moved toward the target by [step]. */
    var x = 0f; private set
    var y = 0f; private set

    fun start() {
        baseX = Float.NaN; baseY = Float.NaN
        val s = sensors.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        // UI rate (~16/s) is plenty: frames ease between readings, and it costs far less than game rate.
        sensors.registerListener(this, s, SensorManager.SENSOR_DELAY_UI)
    }

    fun stop() = sensors.unregisterListener(this)

    override fun onSensorChanged(e: SensorEvent) {
        val gx = e.values[0]
        val gy = e.values[1]
        if (baseX.isNaN()) { baseX = gx; baseY = gy }
        baseX += (gx - baseX) * 0.01f
        baseY += (gy - baseY) * 0.01f
        val nx = ((baseX - gx) / 3.5f).coerceIn(-1f, 1f)
        val ny = ((gy - baseY) / 3.5f).coerceIn(-1f, 1f)
        // Ignore hand tremor so a still phone lets the screen rest (no redraws).
        if (abs(nx - targetX) < 0.015f && abs(ny - targetY) < 0.015f) return
        targetX = nx; targetY = ny
        onChange()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    /** Eases toward the target; returns true while still moving. */
    fun step(): Boolean {
        x += (targetX - x) * 0.12f
        y += (targetY - y) * 0.12f
        val moving = abs(targetX - x) > 0.002f || abs(targetY - y) > 0.002f
        if (!moving) { x = targetX; y = targetY }
        return moving
    }
}
