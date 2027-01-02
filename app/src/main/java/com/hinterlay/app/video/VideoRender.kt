package com.hinterlay.app.video

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.hinterlay.app.render.Compositor
import java.io.Closeable
import kotlin.math.max
import kotlin.math.min

/**
 * Reads frames of one video file, scaled so the long side is at most [maxDim]. Forward reads (playback, export)
 * use the hardware decoder ([FrameStream]); a clip played backwards ([backwards]), or a video the hardware path
 * can't read, decodes in small batches with MediaMetadataRetriever (slower, but goes either way).
 */
class ClipFrames(
    private val context: Context, private val uri: Uri, private val maxDim: Int, private val backwards: Boolean = false,
    /** Export: decode the next frame on another thread while the caller draws this one. */
    private val readAhead: Boolean = false,
    /** Output size the frames should already fill (cropped and scaled on the GPU), or null for whole frames. */
    private val cover: Pair<Int, Int>? = null,
) : Closeable {
    private var stream: FrameStream? = null
    private var streamTried = backwards
    private val retriever = lazy { MediaMetadataRetriever().apply { setDataSource(context, uri) } }
    private val r by retriever
    private val durationUs by lazy { (r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 1L) * 1000 }
    private val frameCount by lazy { r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toIntOrNull() ?: 0 }
    private val cache = LinkedHashMap<Int, Bitmap>()
    private var lastIndex = -10

    /** A still photo (a photo clip): decoded once, the same picture for every moment. */
    private val isPhoto by lazy { VideoProbe.isPhoto(context, uri) }
    private var still: Bitmap? = null

    fun frameAt(sourceMs: Long): Bitmap? {
        // A little bigger than the frame, so the slow zoom / pan over a photo stays sharp.
        if (isPhoto) return still ?: VideoProbe.photo(context, uri, (maxDim * 1.2f).toInt())?.also { still = it }
        if (!streamTried) { streamTried = true; stream = FrameStream.open(context, uri, maxDim, cover) }
        val s = stream ?: return slowFrameAt(sourceMs)
        val got = if (readAhead) aheadFrameAt(s, sourceMs) else s.frameAt(sourceMs)
        if (got == null && s.broken && !readAhead) {
            // The hardware decoder failed: open a fresh one next time (a few tries), else keep to the slow reader.
            runCatching { s.close() }; stream = null
            if (++reopens <= 2) streamTried = false
            else com.hinterlay.app.cloud.Crash.nonFatal("video decode: gave up on the hardware decoder",
                IllegalStateException("decoder failed ${reopens} times; using the slow reader"), "reopens" to reopens, "maxDim" to maxDim)
        }
        return got ?: slowFrameAt(sourceMs)
    }
    private var reopens = 0

    /**
     * When frames come back already cropped to [cover]: the clip's own upright size (to place a cut-out made from the
     * whole picture). Null when frames are whole pictures.
     */
    fun coverSource(f: Bitmap): Pair<Int, Int>? {
        val s = stream ?: return null
        if (cover == null || f.width != cover.first || f.height != cover.second) return null
        return s.displayW to s.displayH
    }

    // ---- Read-ahead (export) -------------------------------------------------------------------------------------
    // Reads come at a steady step, so the next ones are guessed and decoded on another thread while the caller draws.
    // [LANES] decoders can take turns (even / odd frames); on the Moto G85 two were no faster than one (the phone's
    // decoder and GPU are shared), so one lane is used.
    private inner class Lane(val index: Int) {
        val thread = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "frame-ahead-$index") }
        var stream: FrameStream? = null
        var opened = false
        val ring = arrayOfNulls<Bitmap>(3) // handed out + up to two on the way
        var turn = 0
        fun read(ms: Long): Bitmap? {
            if (!opened) { opened = true; stream = if (index == 0) this@ClipFrames.stream else FrameStream.open(context, uri, maxDim, cover) }
            val b = stream?.frameAt(ms) ?: return null
            turn = (turn + 1) % ring.size
            val out = ring[turn]?.takeIf { it.width == b.width && it.height == b.height }
                ?: Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888).also { ring[turn]?.recycle(); ring[turn] = it }
            android.graphics.Canvas(out).drawBitmap(b, 0f, 0f, null)
            return out
        }
        fun close() {
            thread.shutdown(); runCatching { thread.awaitTermination(2, java.util.concurrent.TimeUnit.SECONDS) }
            if (index != 0) stream?.close()
            ring.forEach { it?.recycle() }
        }
    }
    private var lanes: Array<Lane>? = null
    private class Job(val ms: Long, val lane: Int, val result: java.util.concurrent.Future<Bitmap?>)
    private val queue = ArrayDeque<Job>()
    private var prevMs = Long.MIN_VALUE
    private var nextLane = 0

    private fun aheadFrameAt(s: FrameStream, sourceMs: Long): Bitmap? {
        val ls = lanes ?: Array(LANES) { Lane(it) }.also { lanes = it }
        val step = sourceMs - prevMs
        prevMs = sourceMs
        val head = queue.firstOrNull()
        val frame: Bitmap?
        // Frame times come in whole ms (33, 33, 34...), so a guess a few ms off is the same frame.
        if (head != null && kotlin.math.abs(head.ms - sourceMs) <= 4) {
            queue.removeFirst()
            frame = runCatching { head.result.get() }.getOrNull()
            nextLane = (head.lane + 1) % ls.size
        } else {
            // A miss (seek, transition, speed change): let the lanes finish, then read this one directly.
            queue.forEach { runCatching { it.result.get() } }; queue.clear()
            frame = runCatching { ls[0].thread.submit(java.util.concurrent.Callable { ls[0].read(sourceMs) }).get() }.getOrNull()
            nextLane = 1 % ls.size
        }
        // Keep two frames on their way, alternating lanes.
        if (frame != null && step in 1..250) {
            var t = queue.lastOrNull()?.ms ?: sourceMs
            var lane = queue.lastOrNull()?.let { (it.lane + 1) % ls.size } ?: nextLane
            while (queue.size < 2) {
                t += step
                // A second decoder this phone couldn't open: lane 0 does every frame.
                val l = if (lane != 0 && ls[lane].opened && ls[lane].stream == null) 0 else lane; val at = t
                queue.addLast(Job(at, l, ls[l].thread.submit(java.util.concurrent.Callable { ls[l].read(at) })))
                lane = (lane + 1) % ls.size
            }
        } else if (frame == null) { queue.forEach { runCatching { it.result.get() } }; queue.clear() }
        return frame
    }

    private fun slowFrameAt(sourceMs: Long): Bitmap? {
        val us = (sourceMs * 1000).coerceIn(0, durationUs - 1)
        if (frameCount <= 0) return seek(us)
        val idx = ((us.toDouble() / durationUs) * frameCount).toInt().coerceIn(0, frameCount - 1)
        cache[idx]?.let { lastIndex = idx; return it }
        val forward = idx in (lastIndex + 1)..(lastIndex + 6)
        val backward = idx in (lastIndex - 6)..(lastIndex - 1) // a reversed clip reads its frames backwards
        lastIndex = idx
        if (!forward && !backward) return seek(us)
        val from = if (forward) idx else max(0, idx - BATCH + 1)
        val count = if (forward) min(BATCH, frameCount - idx) else idx - from + 1
        val frames = runCatching { r.getFramesAtIndex(from, count) }.getOrNull() ?: return seek(us)
        evict()
        frames.forEachIndexed { i, f -> cache[from + i] = scaled(f) }
        return cache[idx]
    }

    private fun seek(us: Long): Bitmap? = runCatching {
        val w0 = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: maxDim
        val h0 = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: maxDim
        val rot = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
        val (w, h) = if (rot % 180 != 0) h0 to w0 else w0 to h0
        val s = min(1f, maxDim.toFloat() / max(w, h))
        r.getScaledFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST, (w * s).toInt().coerceAtLeast(2), (h * s).toInt().coerceAtLeast(2))
    }.getOrNull()

    private fun scaled(b: Bitmap): Bitmap {
        val s = maxDim.toFloat() / max(b.width, b.height)
        if (s >= 1f) return b
        return Bitmap.createScaledBitmap(b, (b.width * s).toInt().coerceAtLeast(2), (b.height * s).toInt().coerceAtLeast(2), true).also { if (it !== b) b.recycle() }
    }

    private fun evict() { while (cache.size > BATCH * 2) cache.remove(cache.keys.first())?.recycle() }

    override fun close() {
        queue.forEach { runCatching { it.result.get() } }; queue.clear()
        lanes?.forEach { it.close() }
        stream?.close(); stream = null
        cache.values.forEach { it.recycle() }; cache.clear()
        still?.recycle(); still = null
        if (retriever.isInitialized()) runCatching { r.release() }
    }

    companion object { private const val BATCH = 6; private const val LANES = 1 }
}

/**
 * Subject cut-out for video frames, using the same Play-services ML Kit subject segmentation as photos
 * (people, pets, objects; no extra app size). Returns a soft mask, white where the subject is, at a
 * small working size; the renderer scales it up. With [reuseFrames] > 0 (preview playback) the last mask
 * is reused for that many frames to keep playback smooth; export computes every frame.
 */
class PeopleMask : Closeable {
    private val segmenter = com.google.mlkit.vision.segmentation.subject.SubjectSegmentation.getClient(
        // Same mode as the photo editor (foreground cut-out); its alpha is the mask. The confidence-mask
        // mode fails on some Play-services versions ("Tensor should have 2, 3, or 4 dims").
        com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions.Builder().enableForegroundBitmap().build(),
    )
    private var maskBmp: Bitmap? = null
    private var pixels = IntArray(0)
    private var sinceLast = Int.MAX_VALUE
    var reuseFrames = 0

    /** Blocks (call off the main thread). Null if nothing could be found. */
    fun mask(frame: Bitmap): Bitmap? {
        maskBmp?.let { if (sinceLast < reuseFrames) { sinceLast++; return it } }
        return runCatching {
            val s = WORK / max(frame.width, frame.height).toFloat()
            val small = if (s < 1f) Bitmap.createScaledBitmap(frame, (frame.width * s).toInt().coerceAtLeast(2), (frame.height * s).toInt().coerceAtLeast(2), true) else frame
            val res = Tasks.await(segmenter.process(InputImage.fromBitmap(small, 0)))
            val w = small.width; val h = small.height
            if (small !== frame) small.recycle()
            val fg = res.foregroundBitmap ?: return@runCatching null
            if (pixels.size != w * h) pixels = IntArray(w * h)
            val scaledFg = if (fg.width != w || fg.height != h) Bitmap.createScaledBitmap(fg, w, h, true) else fg
            scaledFg.getPixels(pixels, 0, w, 0, 0, w, h)
            if (scaledFg !== fg) scaledFg.recycle()
            fg.recycle()
            for (i in pixels.indices) pixels[i] = (pixels[i] and 0xFF000000.toInt()) or 0x00FFFFFF // keep only alpha
            val bmp = maskBmp?.takeIf { it.width == w && it.height == h } ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { maskBmp?.recycle(); maskBmp = it }
            bmp.setPixels(pixels, 0, w, 0, 0, w, h)
            sinceLast = 0
            bmp
        }.onFailure { Log.w("PeopleMask", "segmentation failed: ${it.message}") }.getOrNull()
    }

    /** The cut-out's alpha at long side [work]: width, height, one byte per pixel. Blocking. */
    fun alpha(frame: Bitmap, work: Float): Triple<Int, Int, ByteArray>? = runCatching {
        val s = work / max(frame.width, frame.height).toFloat()
        val small = if (s < 1f) Bitmap.createScaledBitmap(frame, (frame.width * s).toInt().coerceAtLeast(2), (frame.height * s).toInt().coerceAtLeast(2), true) else frame
        val res = Tasks.await(segmenter.process(InputImage.fromBitmap(small, 0)))
        val w = small.width; val h = small.height
        if (small !== frame) small.recycle()
        val fg = res.foregroundBitmap ?: return@runCatching null
        val scaledFg = if (fg.width != w || fg.height != h) Bitmap.createScaledBitmap(fg, w, h, true) else fg
        val px = IntArray(w * h); scaledFg.getPixels(px, 0, w, 0, 0, w, h)
        if (scaledFg !== fg) scaledFg.recycle()
        fg.recycle()
        Triple(w, h, ByteArray(w * h) { (px[it] ushr 24).toByte() })
    }.onFailure { Log.w("PeopleMask", "segmentation failed: ${it.message}") }.getOrNull()

    override fun close() { runCatching { segmenter.close() }; maskBmp?.recycle(); maskBmp = null }

    companion object { const val WORK = 384f }
}

/**
 * Draws any moment of a [VideoProject] into a [width] x [height] canvas: the clip frame (cover or fit
 * with soft blurred bars), the incoming transition, text behind people, the people on top, then text in
 * front. The same renderer feeds the preview and the export, so what you see is what you get.
 */
class VideoRenderer(
    private val context: Context, val width: Int, val height: Int, private val proxies: ProxyStore? = null,
    /** Export: clips decode their next frame ahead (reads are strictly in order). */
    private val readAhead: Boolean = false,
) : Closeable {
    /** Open clip readers, most recent last; only a few at once (each holds a hardware decoder). */
    private val readers = LinkedHashMap<String, ClipFrames>(8, 0.75f, true)
    private val people = PeopleMask()

    /** Preview playback: reuse the subject mask for a couple of frames (the cut-out is the slow part). */
    var fastPreview: Boolean = false
        set(v) { field = v; people.reuseFrames = if (v) 6 else 0 }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val frameBmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    private val fromBmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    private val toBmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    private val subjectBmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    private val dstIn = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
    private val srcIn = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN) }
    private val finishPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val full = RectF(0f, 0f, width.toFloat(), height.toFloat())
    private val maxDim = max(width, height)

    private fun reader(clip: VideoClip, fill: Boolean): ClipFrames? {
        val key = "${clip.id}/${clip.reversed}/$fill"
        readers[key]?.let { return it }
        while (readers.size >= MAX_READERS) readers.remove(readers.keys.first())?.close()
        // Filling the frame: the GPU crops and scales while decoding (much cheaper than scaling the picture here).
        return runCatching { ClipFrames(context, clip.uri, maxDim, clip.reversed, readAhead, if (fill) width to height else null) }
            .getOrNull()?.also { readers[key] = it }
    }

    /** Drops readers of clips no longer in the project. */
    fun sync(project: VideoProject) {
        val keys = project.clips.flatMap { c -> listOf(true, false).map { "${c.id}/${c.reversed}/$it" } }.toSet()
        readers.keys.filter { it !in keys }.forEach { readers.remove(it)?.close() }
    }

    /** Renders [project] at [timeMs] into [out] (must be [width] x [height]). Blocking; call off the main thread. */
    fun render(project: VideoProject, timeMs: Long, out: Canvas) {
        out.drawColor(Color.BLACK)
        val at = project.clipAt(timeMs) ?: return drawTexts(project, timeMs, out, behind = null)
        val (i, local) = at
        val clip = project.clips[i]
        val toSrc = clip.sourceTimeMs(local)
        val toRect = drawClip(project, clip, toSrc, toBmp, local / clip.playedMs.toFloat())
        val frame = Canvas(frameBmp)
        // Which clip's stored cut-out lines up with the picture (preview only): the incoming one, or during the
        // first half of a transition the outgoing one.
        var maskClip = clip; var maskSrc = toSrc; var maskRect = toRect
        if (i > 0 && clip.transition != Transition.NONE && local < clip.transitionMs) {
            val prev = project.clips[i - 1]
            val fromRect = drawClip(project, prev, prev.lastSourceMs, fromBmp, 1f)
            val p = local / clip.transitionMs.toFloat()
            TransitionPainter.draw(frame, fromBmp, toBmp, clip.transition, p)
            if (p < 0.5f) { maskClip = prev; maskSrc = prev.lastSourceMs; maskRect = fromRect }
        } else frame.drawBitmap(toBmp, 0f, 0f, null)

        // Text behind the subject or a subject effect: the person's cut-out. Preview: the clip's stored cut-out
        // (instant) placed where the clip is drawn; otherwise (not prepared yet) worked out on this very frame.
        val needMask = project.texts.any { it.layerAt(timeMs)?.behindSubject == true } || project.subjectFxAt(timeMs)
        var mask: Bitmap? = null; var rect: RectF = full
        if (needMask) {
            val stored = if (proxies != null && maskRect != null) proxies.mask(maskClip.uri, maskSrc) else null
            if (stored != null) { mask = stored; rect = maskRect!! } else mask = people.mask(frameBmp)
            if (mask === ProxyStore.EMPTY) mask = null
        }
        finish(project, timeMs, frameBmp, mask, out, rect)
    }

    // Blending: the item is drawn into its own layer first, then mixed with the picture under it.
    private var layerBmp: Bitmap? = null
    private var alphaBmp: Bitmap? = null
    /** The picture under the item, grey, hard-light: darker than mid-grey darkens the letters, lighter lightens. */
    private val scenePaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix().apply { setSaturation(0f) })
        blendMode = android.graphics.BlendMode.HARD_LIGHT
    }
    private val keepShape = Paint().apply { blendMode = android.graphics.BlendMode.DST_IN }
    private val mixPaint = Paint(Paint.FILTER_BITMAP_FLAG)

    /**
     * One text, picture or sticker as it looks now ([layer] = its animated state). [backdrop]: the picture it sits
     * on ([width] x [height]), for its blend mode and scene blend.
     */
    private fun drawItem(out: Canvas, t: VideoText, layer: com.hinterlay.app.editor.TextLayer, backdrop: Bitmap?) {
        // Pictures go through the photo Compositor too, so perspective works on them like on text.
        val l = if (t.image != null) layer.copy(image = t.image, imageAspect = t.imageAspect) else layer
        if (!t.mixesWithVideo || backdrop == null) return Compositor.drawLayer(out, l, width, height)
        val lay = layerBmp ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { layerBmp = it }
        lay.eraseColor(Color.TRANSPARENT)
        val c = Canvas(lay)
        Compositor.drawLayer(c, l, width, height)
        if (t.sceneBlend > 0.01f) {
            // The wall's own texture and light over the letters, then cut back to the letters' shape.
            val a = alphaBmp ?: Bitmap.createBitmap(width, height, Bitmap.Config.ALPHA_8).also { alphaBmp = it }
            a.eraseColor(Color.TRANSPARENT)
            Canvas(a).drawBitmap(lay, 0f, 0f, null)
            scenePaint.alpha = (t.sceneBlend.coerceIn(0f, 1f) * 255).toInt()
            c.drawBitmap(backdrop, 0f, 0f, scenePaint)
            c.drawBitmap(a, 0f, 0f, keepShape)
        }
        mixPaint.blendMode = t.blend.mode
        out.drawBitmap(lay, 0f, 0f, mixPaint)
    }

    // ---- Export in stages, so the slow subject cut-out of the next frames can run in parallel ----------------

    /**
     * What a frame's cut-out must match: the clip file and time shown, and where on the frame that clip is drawn
     * ([rect]). [moving] = mid-transition, when the picture is a mix of two clips and a stored cut-out won't fit.
     */
    class CutNeed(val uri: android.net.Uri, val sourceMs: Long, val rect: RectF?, val moving: Boolean)

    /**
     * Export stage 1 (call in frame order: clip readers decode sequentially): the clips' picture at [timeMs],
     * transition included, into [into]. Returns what its cut-out must match when a text or picture is behind the
     * subject at that moment, or null when the frame needs no cut-out at all.
     */
    fun picture(project: VideoProject, timeMs: Long, into: Bitmap): CutNeed? {
        val c = Canvas(into)
        val (i, local) = project.clipAt(timeMs) ?: run { c.drawColor(Color.BLACK); return null }
        val clip = project.clips[i]
        val src = clip.sourceTimeMs(local)
        val moving = i > 0 && clip.transition != Transition.NONE && local < clip.transitionMs
        val rect: RectF?
        if (moving) {
            rect = drawClip(project, clip, src, toBmp, local / clip.playedMs.toFloat())
            val prev = project.clips[i - 1]
            drawClip(project, prev, prev.lastSourceMs, fromBmp, 1f)
            TransitionPainter.draw(c, fromBmp, toBmp, clip.transition, local / clip.transitionMs.toFloat())
        } else rect = drawClip(project, clip, src, into, local / clip.playedMs.toFloat()) // straight into the slot: one full-frame copy less
        if (project.texts.none { it.layerAt(timeMs)?.behindSubject == true } && !project.subjectFxAt(timeMs)) return null
        return CutNeed(clip.uri, src, rect?.let { RectF(it) }, moving)
    }

    /**
     * Export stage 3: [picture], the texts behind, the subject back on top ([mask]: its alpha, any size, drawn over
     * [maskRect], or the whole frame when null), the rest.
     */
    fun finish(project: VideoProject, timeMs: Long, picture: Bitmap, mask: Bitmap?, finalOut: Canvas, maskRect: RectF? = null) {
        val fx = project.fxAt(timeMs)
        val frameFx = fx.filter { !it.first.kind.subject }
        // With whole-frame effects the frame is made here first, then drawn out through them.
        val work = if (frameFx.isEmpty()) null else fxBmp ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { fxBmp = it }
        val out = if (work != null) Canvas(work) else finalOut
        val parts = project.texts.flatMap { t -> t.partsAt(timeMs).map { (l, b) -> Triple(t, l, b) } }
        val behind = parts.filter { it.third }.map { it.first to it.second }
        val rect = maskRect ?: full
        val pop = fx.firstOrNull { it.first.kind == FxKind.COLOR_POP }?.first?.strength ?: 0f
        val blur = fx.firstOrNull { it.first.kind == FxKind.BG_BLUR }?.first?.strength ?: 0f
        val glow = fx.firstOrNull { it.first.kind == FxKind.GLOW }
        val dark = fx.firstOrNull { it.first.kind == FxKind.SPOTLIGHT }?.first?.strength ?: 0f
        val outline = fx.firstOrNull { it.first.kind == FxKind.OUTLINE }?.first
        // The background (changed by subject effects, which need the cut-out), then the texts behind.
        if (mask != null && (pop > 0f || blur > 0f || dark > 0f)) fxPainter.background(out, picture, pop, blur, dark)
        else out.drawBitmap(picture, 0f, 0f, null)
        behind.forEach { (t, layer) -> drawItem(out, t, layer, picture) }
        if (mask != null && (behind.isNotEmpty() || pop > 0f || blur > 0f || dark > 0f || glow != null || outline != null)) {
            glow?.let { (f, t) -> fxPainter.glow(out, mask, rect, f.strength, t) }
            outline?.let { fxPainter.outline(out, mask, rect, it.strength) }
            // The person back on top, as filmed.
            val c = Canvas(subjectBmp)
            c.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
            c.drawBitmap(mask, Rect(0, 0, mask.width, mask.height), rect, finishPaint) // own Paint: pictures are drawn on another thread
            c.drawBitmap(picture, 0f, 0f, srcIn)
            out.drawBitmap(subjectBmp, 0f, 0f, null)
        }
        parts.filter { !it.third }.forEach { (t, layer) -> drawItem(out, t, layer, picture) }
        if (work != null) fxPainter.frame(finalOut, work, frameFx, timeMs)
    }

    private val fxPainter = FxPainter(width, height)
    private var fxBmp: Bitmap? = null

    /** GPU export: draws the items behind ([behind] = true) or in front of the subject at [timeMs]. False if none. */
    fun drawItems(project: VideoProject, timeMs: Long, out: Canvas, behind: Boolean): Boolean {
        var any = false
        project.texts.forEach { t -> t.partsAt(timeMs).forEach { (l, b) -> if (b == behind) { drawItem(out, t, l, null); any = true } } }
        return any
    }

    private fun drawTexts(project: VideoProject, timeMs: Long, out: Canvas, behind: Boolean?) {
        project.texts.forEach { t -> t.partsAt(timeMs).forEach { (l, b) -> if (behind == null || b == behind) drawItem(out, t, l, null) } }
    }

    /**
     * One clip frame into [target], covering the frame or fitted on soft blurred bars. Returns where the
     * picture was drawn (so a stored cut-out can be placed on it), or null if there was no frame.
     */
    private fun drawClip(project: VideoProject, clip: VideoClip, sourceMs: Long, target: Bitmap, progress: Float = 0f): RectF? {
        val c = Canvas(target)
        c.drawColor(Color.BLACK)
        val r = reader(clip, project.fill) ?: return null
        val f = r.frameAt(sourceMs) ?: return null
        val src = r.coverSource(f)
        val rect = if (src != null && project.fill) {
            // Already cropped to fill: drawn 1:1. The rect returned is where the WHOLE picture would sit, so a cut-out
            // made from the whole picture still lines up.
            c.drawBitmap(f, 0f, 0f, clipPaint(clip))
            val s = max(width / src.first.toFloat(), height / src.second.toFloat())
            val dw = src.first * s; val dh = src.second * s
            RectF((width - dw) / 2, (height - dh) / 2, (width + dw) / 2, (height + dh) / 2)
        } else drawClipPicture(project, clip, f, c, progress)
        clip.adjust.drawVignette(c, target.width, target.height)
        return rect
    }

    // One filtered paint per clip look (a clip's look rarely changes, so this stays tiny).
    private val lookPaints = HashMap<com.hinterlay.app.render.PhotoAdjust, Paint>()
    private fun clipPaint(clip: VideoClip): Paint = synchronized(lookPaints) {
        if (lookPaints.size > 16) lookPaints.clear()
        lookPaints.getOrPut(clip.adjust) { clip.adjust.paint(paint) ?: paint }
    }

    /** A photo clip's slow zoom or pan: [r] (where the picture fills the frame) at [progress] 0..1 through the clip. */
    private fun moved(r: RectF, clip: VideoClip, progress: Float): RectF {
        if (!clip.photo || clip.motion == PhotoMotion.NONE) return r
        val e = Easing.EASE_IN_OUT.apply(progress.coerceIn(0f, 1f))
        val (z, dx) = when (clip.motion) {
            PhotoMotion.ZOOM_IN -> (1f + 0.12f * e) to 0f
            PhotoMotion.ZOOM_OUT -> (1.12f - 0.12f * e) to 0f
            PhotoMotion.PAN_LEFT -> 1.12f to (0.5f - e) * 0.1f
            PhotoMotion.PAN_RIGHT -> 1.12f to (e - 0.5f) * 0.1f
            PhotoMotion.NONE -> 1f to 0f
        }
        val cx = r.centerX() + dx * width; val cy = r.centerY()
        val hw = r.width() / 2 * z; val hh = r.height() / 2 * z
        return RectF(cx - hw, cy - hh, cx + hw, cy + hh)
    }

    private fun drawClipPicture(project: VideoProject, clip: VideoClip, f: Bitmap, c: Canvas, progress: Float = 0f): RectF {
        val paint = clipPaint(clip)
        val w = width.toFloat(); val h = height.toFloat()
        val cover = max(w / f.width, h / f.height)
        if (project.fill) {
            val dw = f.width * cover; val dh = f.height * cover
            return moved(RectF((w - dw) / 2, (h - dh) / 2, (w + dw) / 2, (h + dh) / 2), clip, progress).also { c.drawBitmap(f, null, it, paint) }
        } else {
            // Blurred bars: a tiny copy stretched over the frame, dimmed, then the whole clip on top.
            val tiny = Bitmap.createScaledBitmap(f, 12, (12f * f.height / f.width).toInt().coerceAtLeast(2), true)
            val dw = tiny.width * (max(w / tiny.width, h / tiny.height)); val dh = tiny.height * (max(w / tiny.width, h / tiny.height))
            c.drawBitmap(tiny, null, RectF((w - dw) / 2, (h - dh) / 2, (w + dw) / 2, (h + dh) / 2), paint)
            tiny.recycle()
            c.drawColor(Color.argb(90, 0, 0, 0))
            val fit = min(w / f.width, h / f.height)
            val fw = f.width * fit; val fh = f.height * fit
            return moved(RectF((w - fw) / 2, (h - fh) / 2, (w + fw) / 2, (h + fh) / 2), clip, progress).also { c.drawBitmap(f, null, it, paint) }
        }
    }

    override fun close() {
        readers.values.forEach { it.close() }; readers.clear(); people.close()
        frameBmp.recycle(); fromBmp.recycle(); toBmp.recycle(); subjectBmp.recycle(); fxPainter.release(); fxBmp?.recycle()
        layerBmp?.recycle(); layerBmp = null; alphaBmp?.recycle(); alphaBmp = null
    }

    companion object {
        private const val MAX_READERS = 3

        /** Output size for a ratio with the given short side (even numbers for the encoder). */
        fun sizeFor(ratio: VideoRatio, shortSide: Int): Pair<Int, Int> {
            val (w, h) = if (ratio.w <= ratio.h) shortSide to shortSide * ratio.h / ratio.w else shortSide * ratio.w / ratio.h to shortSide
            return (w and 1.inv()) to (h and 1.inv())
        }
    }
}

/**
 * What [t] looks like with [blend] over [backdrop] (a preview frame), cut to the area around it and scaled to
 * [outW] x [outH]: for the blend tiles, so every mode can be seen before it's picked. Stands alone (own bitmaps),
 * so it can run next to the preview renderer. The subject cut-out is left out (the words show in full).
 */
fun blendSample(backdrop: Bitmap, t: VideoText, layer: com.hinterlay.app.editor.TextLayer, blend: TextBlend, outW: Int, outH: Int): Bitmap? {
    val w = backdrop.width; val h = backdrop.height
    val l = (if (t.image != null) layer.copy(image = t.image, imageAspect = t.imageAspect) else layer).copy(behindSubject = false)
    val box = if (t.image != null) (l.sizeRel * w).let { it to it * t.imageAspect }
        else Compositor.measure(l, w)?.let { it.width.toFloat() to it.height.toFloat() } ?: return null
    val out = backdrop.copy(Bitmap.Config.ARGB_8888, true)
    val lay = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(lay)
    Compositor.drawLayer(c, l, w, h)
    if (t.sceneBlend > 0.01f) {
        val a = Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8)
        Canvas(a).drawBitmap(lay, 0f, 0f, null)
        c.drawBitmap(backdrop, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix().apply { setSaturation(0f) })
            blendMode = android.graphics.BlendMode.HARD_LIGHT; alpha = (t.sceneBlend.coerceIn(0f, 1f) * 255).toInt()
        })
        c.drawBitmap(a, 0f, 0f, Paint().apply { blendMode = android.graphics.BlendMode.DST_IN })
        a.recycle()
    }
    Canvas(out).drawBitmap(lay, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply { blendMode = blend.mode })
    lay.recycle()
    // Around the item, at the tile's shape.
    val cx = l.x * w; val cy = l.y * h
    var cw = box.first * 1.1f; var ch = cw * outH / outW
    if (ch < box.second * 1.3f) { ch = box.second * 1.3f; cw = ch * outW / outH }
    val r = Rect((cx - cw / 2).toInt(), (cy - ch / 2).toInt(), (cx + cw / 2).toInt(), (cy + ch / 2).toInt())
    val tile = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
    Canvas(tile).apply { drawColor(Color.BLACK); drawBitmap(out, r, Rect(0, 0, outW, outH), Paint(Paint.FILTER_BITMAP_FLAG)) }
    out.recycle()
    return tile
}
