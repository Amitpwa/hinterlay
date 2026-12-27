package com.hinterlay.app.video

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import com.hinterlay.app.audio.Music
import com.hinterlay.app.audio.VoiceEnhance
import com.hinterlay.app.export.Exporter
import com.hinterlay.app.export.VideoEncoder
import java.io.File
import kotlin.math.roundToInt

/** The whole video's sound: every clip's own audio (trimmed, sped, at its volume) plus the music. */
object AudioMix {
    /**
     * 44.1 kHz stereo 16-bit interleaved, exactly as long as the project. Null when silent.
     *
     * Memory: this one array is the only full-length buffer (~10 MB a minute). Sounds are streamed into it and added
     * with clipping at each step; a float mix buffer plus whole decoded copies of every clip and the music made a
     * 4.5 minute video need ~280 MB and closed the app.
     */
    fun mix(context: Context, project: VideoProject): ShortArray? {
        val total = project.durationMs
        if (total <= 0) return null
        val frames = (total * Music.RATE / 1000).toInt()
        val acc = ShortArray(frames * Music.CHANNELS)
        var any = false
        fun add(i: Int, v: Float) { acc[i] = (acc[i] + v).toInt().coerceIn(-32768, 32767).toShort() }

        // How much each moment is "speaking" (voice-overs), for ducking the music: only when it is needed, as bytes.
        val duck: ByteArray? = if (project.duckMusic && project.voices.isNotEmpty() && project.music != null) {
            val speaking = ByteArray(frames)
            for (v in project.voices) {
                val n = (v.durationMs * Music.RATE / 1000).toInt()
                val base = (v.startMs * Music.RATE / 1000).toInt()
                for (k in 0 until n) { val f = base + k; if (f >= frames) break; speaking[f] = 1 }
            }
            // Smooth on/off into a gentle envelope: ~0.15 s down, ~0.6 s back up (0..100 in a byte).
            val down = 1f / (0.15f * Music.RATE); val up = 1f / (0.6f * Music.RATE)
            var e = 0f
            for (f in 0 until frames) { e = if (speaking[f] > 0) minOf(1f, e + down) else maxOf(0f, e - up); speaking[f] = (e * 100).toInt().toByte() }
            speaking
        } else null

        // Music first, while the buffer is still empty: a short song is looped by copying what was already written.
        project.music?.let { m ->
            var n = 0
            if (m.builtIn != null) {
                val pcm = Music.synth(m.builtIn, total / 1000.0)
                n = minOf(pcm.size, acc.size) / Music.CHANNELS
                System.arraycopy(pcm, 0, acc, 0, n * Music.CHANNELS)
            } else if (m.uri != null) {
                n = Music.stream(context, m.uri, 0, total) { f, l, r -> acc[2 * f] = l.toShort(); acc[2 * f + 1] = r.toShort() }.coerceAtLeast(0)
            }
            if (n > 0) {
                any = true
                // Loop to the video's length, then fade the whole bed once, so the only fades are at the video's
                // real start and end (not a dip at every loop seam); volume and ducking in the same pass.
                for (i in n * Music.CHANNELS until acc.size) acc[i] = acc[i % (n * Music.CHANNELS)]
                val fi = 150 * Music.RATE / 1000; val fo = 1200 * Music.RATE / 1000
                for (f in 0 until frames) {
                    var g = m.volume
                    if (f < fi) g *= f / fi.toFloat()
                    if (f > frames - fo) g *= (frames - f) / fo.toFloat()
                    if (duck != null) g *= 1f - 0.7f * duck[f] / 100f
                    acc[2 * f] = (acc[2 * f] * g).toInt().toShort(); acc[2 * f + 1] = (acc[2 * f + 1] * g).toInt().toShort()
                }
            }
        }

        var startMs = 0L
        for (clip in project.clips) {
            if (clip.playsSound) { // a photo has no sound; a detached sound plays from the voice lane
                val outFrames = (clip.playedMs * Music.RATE / 1000).toInt()
                val base = (startMs * Music.RATE / 1000).toInt()
                val vol = clip.volume
                val lenMs = clip.trimEndMs - clip.trimStartMs
                if (clip.reversed) {
                    // Played backwards: needs the whole part at once (only this clip's part, not the video).
                    val src = Music.decode(context, clip.uri, clip.trimStartMs, lenMs)?.let { cleanUp(context, clip, it) }
                    if (src != null && src.isNotEmpty()) {
                        any = true
                        val srcFrames = src.size / Music.CHANNELS
                        for (f in 0 until outFrames) {
                            val fwd = (f * clip.speed).toInt()
                            if (fwd >= srcFrames || base + f >= frames) break
                            val sf = srcFrames - 1 - fwd
                            for (ch in 0 until Music.CHANNELS) add((base + f) * Music.CHANNELS + ch, src[sf * Music.CHANNELS + ch] * vol)
                        }
                    }
                } else {
                    // Source frame k plays at output frames f with floor(f * speed) == k (speed changes pitch too,
                    // like a tape): one frame or several when slowed down, none for some when sped up.
                    val sp = clip.speed.toDouble()
                    val place = { k: Int, l: Int, r: Int ->
                        var f = kotlin.math.ceil(k / sp).toInt()
                        val end = minOf(kotlin.math.ceil((k + 1) / sp).toInt(), outFrames)
                        while (f < end) {
                            val o = base + f
                            if (o >= frames) break
                            add(o * 2, l * vol); add(o * 2 + 1, r * vol)
                            f++
                        }
                    }
                    // Speech clean-up / boost streams with the sound (same frame numbers out as in).
                    val enh = if (clip.clean != NoiseReduction.OFF || clip.boost) VoiceEnhance.Stream(context, clip.clean, clip.boost, place) else null
                    val got = Music.stream(context, clip.uri, clip.trimStartMs, lenMs) { k, l, r -> if (enh != null) enh.put(l, r) else place(k, l, r) }
                    enh?.finish()
                    if (got > 0) any = true
                }
            }
            startMs += clip.playedMs
        }

        // Voice-overs, cleaned at their noise setting and boosted.
        for (v in project.voices) {
            val pcm = voicePcm(context, v) ?: continue
            val base = (v.startMs * Music.RATE / 1000).toInt()
            any = true
            for (k in pcm.indices) {
                val f = base + k
                if (f >= frames) break
                val sample = pcm[k] * v.volume
                add(f * 2, sample); add(f * 2 + 1, sample)
            }
        }
        return if (any) acc else null
    }

    /**
     * The preview's sound, one piece at a time from any point, mixed like [mix] (clips with trim/speed/volume/reverse,
     * looped music with its fades and ducking, voice-overs). Play used to wait for the whole video's sound first:
     * ~20 s for a 6 minute video, which looked like Play doing nothing. Now only the first short piece is waited for.
     * Each piece is decoded on its own, so speech clean-up restarts at piece edges: fine for listening; the export
     * uses [mix].
     */
    class Preview(private val context: Context, private val project: VideoProject) {
        val totalFrames = (project.durationMs * Music.RATE / 1000).toInt()
        private val song: ShortArray? by lazy { project.music?.builtIn?.let { Music.synth(it, project.durationMs / 1000.0) } }
        private val songFrames: Int by lazy {
            project.music?.uri?.let { (Music.durationMs(context, it) * Music.RATE / 1000).toInt() } ?: 0
        }
        private val voicePcm = HashMap<Long, ShortArray?>()
        private fun voice(v: VoiceOver): ShortArray? = voicePcm.getOrPut(v.id) {
            voicePcm(context, v)
        }
        private fun voiceSpan(v: VoiceOver): IntRange {
            val a = (v.startMs * Music.RATE / 1000).toInt()
            return a until a + (v.durationMs * Music.RATE / 1000).toInt()
        }

        /** [frames] stereo frames from [from] (fewer at the end of the video); silence is zeros. */
        fun piece(from: Int, frames: Int): ShortArray {
            val n = minOf(frames, totalFrames - from).coerceAtLeast(0)
            val acc = ShortArray(n * Music.CHANNELS)
            if (n == 0) return acc
            val to = from + n
            fun add(f: Int, l: Float, r: Float) {
                if (f < from || f >= to) return
                val i = (f - from) * 2
                acc[i] = (acc[i] + l).toInt().coerceIn(-32768, 32767).toShort()
                acc[i + 1] = (acc[i + 1] + r).toInt().coerceIn(-32768, 32767).toShort()
            }

            project.music?.let { m ->
                // Ducking envelope as in [mix]; started 0.6 s early so its slow release is right at the piece's start.
                val duck: FloatArray? = if (project.duckMusic && project.voices.isNotEmpty()) {
                    val spans = project.voices.map { voiceSpan(it) }
                    val down = 1f / (0.15f * Music.RATE); val up = 1f / (0.6f * Music.RATE)
                    val out = FloatArray(n); var e = 0f
                    for (f in (from - (0.6f * Music.RATE).toInt()).coerceAtLeast(0) until to) {
                        e = if (spans.any { f in it }) minOf(1f, e + down) else maxOf(0f, e - up)
                        if (f >= from) out[f - from] = e
                    }
                    out
                } else null
                val fi = 150 * Music.RATE / 1000; val fo = 1200 * Music.RATE / 1000
                val put = { f: Int, l: Int, r: Int ->
                    var g = m.volume
                    if (f < fi) g *= f / fi.toFloat()
                    if (f > totalFrames - fo) g *= (totalFrames - f) / fo.toFloat()
                    if (duck != null && f in from until to) g *= 1f - 0.7f * duck[f - from]
                    add(f, l * g, r * g)
                }
                val s = song
                if (s != null) {
                    for (f in from until minOf(to, s.size / 2)) put(f, s[2 * f].toInt(), s[2 * f + 1].toInt())
                } else if (m.uri != null && songFrames > 0) {
                    var f = from // looped like [mix]: the song starts again from its beginning
                    while (f < to) {
                        val at = f % songFrames
                        val len = minOf(to - f, songFrames - at)
                        val base = f - at
                        val offMs = at * 1000L / Music.RATE
                        val first = (offMs * Music.RATE / 1000).toInt()
                        val got = Music.stream(context, m.uri, offMs, len * 1000L / Music.RATE + 2) { k, l, r -> put(base + first + k, l, r) }
                        if (got <= 0) break
                        f += len
                    }
                }
            }

            var startMs = 0L
            for (clip in project.clips) {
                val base = (startMs * Music.RATE / 1000).toInt()
                val outFrames = (clip.playedMs * Music.RATE / 1000).toInt()
                startMs += clip.playedMs
                if (!clip.playsSound) continue
                val a = maxOf(from, base) - base; val b = minOf(to, base + outFrames) - base // this piece, in clip frames
                if (a >= b) continue
                val sp = clip.speed.toDouble(); val vol = clip.volume
                if (clip.reversed) {
                    val srcFrames = ((clip.trimEndMs - clip.trimStartMs) * Music.RATE / 1000).toInt()
                    val hi = srcFrames - 1 - (a * sp).toInt(); val lo = (srcFrames - 1 - ((b - 1) * sp).toInt()).coerceAtLeast(0)
                    if (hi < lo) continue
                    val offMs = lo * 1000L / Music.RATE; val first = (offMs * Music.RATE / 1000).toInt()
                    val part = Music.decode(context, clip.uri, clip.trimStartMs + offMs, (hi - first + 1) * 1000L / Music.RATE + 2)
                        ?.let { cleanUp(context, clip, it) } ?: continue
                    for (f in a until b) {
                        val i = (srcFrames - 1 - (f * sp).toInt() - first) * 2
                        if (i < 0 || i + 1 >= part.size) continue
                        add(base + f, part[i] * vol, part[i + 1] * vol)
                    }
                } else {
                    val k0 = (a * sp).toInt(); val k1 = ((b - 1) * sp).toInt() + 1
                    val offMs = k0 * 1000L / Music.RATE; val first = (offMs * Music.RATE / 1000).toInt()
                    val place = { k: Int, l: Int, r: Int ->
                        val src = first + k // source frame from the trim start
                        var f = kotlin.math.ceil(src / sp).toInt()
                        val end = minOf(kotlin.math.ceil((src + 1) / sp).toInt(), b)
                        while (f < end) { add(base + f, l * vol, r * vol); f++ }
                    }
                    val enh = if (clip.clean != NoiseReduction.OFF || clip.boost) VoiceEnhance.Stream(context, clip.clean, clip.boost, place) else null
                    Music.stream(context, clip.uri, clip.trimStartMs + offMs, (k1 - first) * 1000L / Music.RATE + 2) { k, l, r ->
                        if (enh != null) enh.put(l, r) else place(k, l, r)
                    }
                    enh?.finish()
                }
            }

            for (v in project.voices) {
                val span = voiceSpan(v)
                if (span.last < from || span.first >= to) continue
                val pcm = voice(v) ?: continue
                for (f in maxOf(from, span.first) until minOf(to, span.first + pcm.size)) {
                    val s = pcm[f - span.first] * v.volume
                    add(f, s, s)
                }
            }
            return acc
        }
    }

    /**
     * A voice-over's sound, mono at [Music.RATE], exactly its [VoiceOver.durationMs] long from its own start: a voice
     * WAV (cleaned and boosted as a whole take, then the item's part), or a detached clip's sound (its part, at the
     * clip's speed, then cleaned). Null when it can't be read.
     */
    fun voicePcm(context: Context, v: VoiceOver): ShortArray? {
        val frames = (v.durationMs * Music.RATE / 1000).toInt()
        if (frames <= 0) return null
        val src = v.source
        if (src == null) {
            val raw = com.hinterlay.app.audio.VoiceRecorder.read(File(v.path)) ?: return null
            val pcm = VoiceEnhance.voiceOver(context, v.path, raw, v.noise, v.boost)
            val from = (v.offsetMs * Music.RATE / 1000).toInt().coerceIn(0, pcm.size)
            return pcm.copyOfRange(from, minOf(pcm.size, from + frames))
        }
        val sp = v.speed.toDouble().coerceAtLeast(0.1)
        val st = Music.decode(context, src, v.offsetMs, (v.durationMs * sp).toLong() + 20) ?: return null
        val n = st.size / 2
        // Same timing as a clip's own sound: output frame f plays source frame floor(f * speed).
        val mono = ShortArray(frames) { f ->
            val k = (f * sp).toInt()
            if (k >= n) 0 else ((st[2 * k] + st[2 * k + 1]) / 2).toShort()
        }
        if (v.noise == NoiseReduction.OFF && !v.boost) return mono
        return VoiceEnhance.voiceOver(context, "$src@${v.offsetMs}+${v.durationMs}x${v.speed}", mono, v.noise, v.boost)
    }

    /** A clip's decoded stereo sound with its speech clean-up and boost (unchanged when both are off). */
    private fun cleanUp(context: Context, clip: VideoClip, src: ShortArray): ShortArray {
        if (clip.clean == NoiseReduction.OFF && !clip.boost) return src
        val out = ShortArray(src.size)
        val s = VoiceEnhance.Stream(context, clip.clean, clip.boost) { k, l, r -> out[2 * k] = l.toShort(); out[2 * k + 1] = r.toShort() }
        for (f in 0 until src.size / 2) s.put(src[2 * f].toInt(), src[2 * f + 1].toInt())
        s.finish()
        return out
    }
}

/** Renders a [VideoProject] to an MP4 and saves it to Movies/Hinterlay. */
/** A frame's subject cut-out: alpha bytes [w] x [h], drawn over [rect] (null = the whole frame). */
private class Cut(val w: Int, val h: Int, val bytes: ByteArray, val rect: android.graphics.RectF? = null)
/** Marks a frame whose cut-out is the blend of its neighbours'. */
private val BLEND = Cut(0, 0, ByteArray(0))

object VideoExport {
    const val FPS = 30

    enum class Quality(val label: String, val shortSide: Int) { HD("720p", 720), FULL_HD("1080p", 1080) }

    class Result(val file: File, val savedToGallery: Boolean, val audioOnly: Boolean = false)

    /**
     * What the export makes: picture size (short side), frame rate, bit rate (null = picked from size and rate) or just
     * the sound as an .m4a.
     */
    data class Settings(val shortSide: Int = 1080, val fps: Int = FPS, val bitrate: Int? = null, val audioOnly: Boolean = false)

    /** Short sides offered, with their names. 2K/4K appear only where the phone's encoder takes them. */
    val SIZES = listOf(720 to "720p", 1080 to "1080p", 1440 to "2K", 2160 to "4K")
    val RATES = listOf(24, 25, 30, 50, 60)
    const val AUDIO_BITRATE = 128_000

    /** A bit rate that looks clean for most videos: ~0.14 bits per pixel per frame. */
    fun autoBitrate(w: Int, h: Int, fps: Int): Int = (w.toLong() * h * fps * 0.14).toInt().coerceIn(2_000_000, 60_000_000)

    /** True when some H.264 encoder on this phone can make [w] x [h] at [fps]. */
    fun encoderTakes(w: Int, h: Int, fps: Int): Boolean = runCatching {
        android.media.MediaCodecList(android.media.MediaCodecList.REGULAR_CODECS).codecInfos.any { info ->
            info.isEncoder && info.supportedTypes.any { it.equals(android.media.MediaFormat.MIMETYPE_VIDEO_AVC, true) } &&
                info.getCapabilitiesForType(android.media.MediaFormat.MIMETYPE_VIDEO_AVC).videoCapabilities
                    ?.let { it.areSizeAndRateSupported(w, h, fps.toDouble()) || it.areSizeAndRateSupported(h, w, fps.toDouble()) } == true
        }
    }.getOrDefault(w <= 1920 && h <= 1920 && fps <= 30)

    /** About how big the file will be, in bytes. */
    fun estimateBytes(project: VideoProject, s: Settings): Long {
        val sec = project.durationMs / 1000.0
        if (s.audioOnly) return (AUDIO_BITRATE * sec / 8).toLong()
        val (w, h) = VideoRenderer.sizeFor(project.ratio, s.shortSide)
        return (((s.bitrate ?: autoBitrate(w, h, s.fps)) + AUDIO_BITRATE) * sec / 8).toLong()
    }

    /** Just the sound: AAC in an .m4a, saved to Music/Hinterlay. */
    private fun exportAudio(context: Context, project: VideoProject, onProgress: (Float) -> Unit): Result? {
        onProgress(0.05f)
        val pcm = AudioMix.mix(context, project) ?: return null
        onProgress(0.5f)
        val aac = VideoEncoder.encodeAac(pcm) ?: return null
        onProgress(0.9f)
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val out = File(dir, "hinterlay_audio_${System.currentTimeMillis()}.m4a")
        val mx = android.media.MediaMuxer(out.path, android.media.MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        try {
            val t = mx.addTrack(aac.format)
            mx.start()
            for ((bytes, info) in aac.frames) mx.writeSampleData(t, java.nio.ByteBuffer.wrap(bytes, 0, info.size), info)
            mx.stop()
        } catch (e: Exception) {
            android.util.Log.e("VideoExport", "audio export failed", e); out.delete(); return null
        } finally { runCatching { mx.release() } }
        val saved = Exporter.saveAudio(context, out)
        onProgress(1f)
        com.hinterlay.app.cloud.Track.event("audio_exported", "clips" to project.clips.size.toString())
        return Result(out, saved, audioOnly = true)
    }

    /**
     * Blocking; call off the main thread. [onProgress] gets 0..1. Returns null on failure. [proxies]: the editor's
     * prepared clips; their stored cut-outs are reused, so only frames without one run segmentation here.
     */
    fun export(context: Context, project: VideoProject, quality: Quality, proxies: ProxyStore? = null, onProgress: (Float) -> Unit): Result? =
        export(context, project, Settings(quality.shortSide), proxies, onProgress)

    fun export(context: Context, project: VideoProject, settings: Settings, proxies: ProxyStore? = null, onProgress: (Float) -> Unit): Result? {
        if (project.clips.isEmpty()) return null
        if (settings.audioOnly) return exportAudio(context, project, onProgress)
        val fps = settings.fps
        val (w, h) = VideoRenderer.sizeFor(project.ratio, settings.shortSide)
        val frames = (project.durationMs * fps / 1000).toInt().coerceAtLeast(1)
        onProgress(0.01f)
        // The sound is mixed and compressed on its own thread while the pictures are made; the encoder waits for it
        // only when it is about to write the file.
        val audio = java.util.concurrent.CompletableFuture.supplyAsync {
            val ta = android.os.SystemClock.elapsedRealtime()
            val pcm = AudioMix.mix(context, project)
            val tb = android.os.SystemClock.elapsedRealtime()
            pcm?.let { VideoEncoder.encodeAac(it) }.also {
                android.util.Log.d("VideoExport", "sound: mixed in ${tb - ta} ms, AAC in ${android.os.SystemClock.elapsedRealtime() - tb} ms")
            }
        }
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val out = File(dir, "hinterlay_video_${System.currentTimeMillis()}.mp4")
        // Three things run at once: a reader thread draws the clip pictures in order, worker threads find the
        // subject (the slowest step; every 2nd frame, the ones between blend their neighbours' cut-outs), and
        // this thread puts the text on, then encodes, in order.
        // The frames are made on the GPU wherever it can (the picture never leaves it); the rest, or everything if the
        // GPU path fails on this phone, the CPU way below.
        // The cover is frame 0: a moment of the video (made like any frame) or a picture from the phone (drawn
        // filling the frame), so galleries and apps show it as the thumbnail. The rest of the video is unchanged.
        val coverMs = project.coverMs?.coerceIn(0, (frames - 1).coerceAtLeast(0) * 1000L / fps) // at most the last frame's moment
        val coverPic: Bitmap? = if (coverMs == null) project.coverImage?.let { path ->
            runCatching { android.graphics.BitmapFactory.decodeFile(path) }.getOrNull()?.let { src ->
                Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { b ->
                    val sc = maxOf(w.toFloat() / src.width, h.toFloat() / src.height)
                    val dw = src.width * sc; val dh = src.height * sc
                    Canvas(b).drawBitmap(src, null, android.graphics.RectF((w - dw) / 2, (h - dh) / 2, (w + dw) / 2, (h + dh) / 2),
                        android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
                    src.recycle()
                }
            }
        } else null
        fun tAt(j: Int): Long = if (j == 0 && coverMs != null) coverMs else j * 1000L / fps
        val readable = HashMap<android.net.Uri, Boolean>()
        fun gpuPlan(t: Long): GpuPlan? {
            val (ci, local) = project.clipAt(t) ?: return null
            val clip = project.clips[ci]
            if (clip.reversed || clip.photo || !project.fill) return null
            if (project.fx.any { it.isActive(t) }) return null // effects are drawn the CPU way
            // Blend modes mix with the picture under the text, which only the CPU way has.
            if (project.texts.any { it.mixesWithVideo && it.layerAt(t) != null }) return null
            if (ci > 0 && clip.transition != Transition.NONE && local < clip.transitionMs) return null
            if (!readable.getOrPut(clip.uri) { FrameStream.readable(context, clip.uri) }) return null
            val src = clip.sourceTimeMs(local)
            val behind = project.texts.any { it.layerAt(t)?.behindSubject == true }
            val cut = if (behind) proxies?.cut(clip.uri, src) ?: return null else null
            return GpuPlan(ci, src, t, behind, cut)
        }
        var gpuFrames = 0
        val big = w.toLong() * h > 2_500_000 // above 1080p a frame is 15-33 MB: fewer in flight
        val workers = if (big) 1 else (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 3)
        var waited = 0L
        val reused = java.util.concurrent.atomic.AtomicInteger(0)
        val segmented = java.util.concurrent.atomic.AtomicInteger(0)
        val readMs = java.util.concurrent.atomic.AtomicLong(0)
        var drawMs = 0L
        fun run(useGpu: Boolean): Boolean {
        val slots = Array(if (big) 4 else workers * 2 + 4) { Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888) }
        val free = java.util.concurrent.Semaphore(slots.size)
        val pool = java.util.concurrent.Executors.newFixedThreadPool(workers) { r -> Thread(r, "export-cutout") }
        val segmenters = java.util.concurrent.ConcurrentLinkedQueue<PeopleMask>()
        val seg = ThreadLocal.withInitial { PeopleMask().also { segmenters.add(it) } }
        /** Per frame: null = no text behind the subject then; else the cut-out (null inside = blend neighbours). */
        val ready = Array(frames) { java.util.concurrent.CompletableFuture<java.util.concurrent.Future<Cut?>?>() }
        val planned = Array(frames) { java.util.concurrent.CompletableFuture<GpuPlan?>() }
        val cuts = HashMap<Int, Cut?>()
        val stopped = java.util.concurrent.atomic.AtomicBoolean(false)
        var maskBmp: Bitmap? = null
        val ok = try {
            VideoRenderer(context, w, h, readAhead = true).use { renderer ->
                val reader = Thread({
                    try {
                        for (j in 0 until frames) {
                            free.acquire()
                            if (stopped.get()) return@Thread
                            val slot = slots[j % slots.size]
                            val tr = android.os.SystemClock.elapsedRealtime()
                            if (j == 0 && coverPic != null) {
                                Canvas(slot).drawBitmap(coverPic, 0f, 0f, null)
                                planned[j].complete(null); ready[j].complete(null); continue
                            }
                            val gp = if (useGpu) gpuPlan(tAt(j)) else null
                            planned[j].complete(gp)
                            if (gp != null) { ready[j].complete(null); readMs.addAndGet(android.os.SystemClock.elapsedRealtime() - tr); continue }
                            val need = renderer.picture(project, tAt(j), slot)
                            readMs.addAndGet(android.os.SystemClock.elapsedRealtime() - tr)
                            // Reuse the cut-out the editor already stored for this moment (not mid-transition, where
                            // the picture mixes two clips); only frames without one are worked out here.
                            val stored = if (need != null && !need.moving && need.rect != null) proxies?.cut(need.uri, need.sourceMs) else null
                            ready[j].complete(when {
                                need == null -> null
                                stored != null -> { reused.incrementAndGet(); java.util.concurrent.CompletableFuture.completedFuture(Cut(stored.first, stored.second, stored.third, need.rect)) }
                                j % 2 == 0 || j == frames - 1 -> pool.submit(java.util.concurrent.Callable {
                                    segmented.incrementAndGet(); seg.get()!!.alpha(slot, PeopleMask.WORK)?.let { Cut(it.first, it.second, it.third) }
                                })
                                else -> java.util.concurrent.CompletableFuture.completedFuture(BLEND)
                            })
                        }
                    } catch (e: Throwable) { ready.forEach { it.completeExceptionally(e) }; planned.forEach { it.completeExceptionally(e) } }
                }, "export-reader").apply { start() }
                fun cut(j: Int): Cut? = cuts.getOrPut(j) { ready[j].get()?.get() }
                // "Made with HINTERLAY" corner mark (same switch as photos), drawn once and stamped on every frame.
                val mark = if (com.hinterlay.app.render.ExportMark.isOn(context))
                    com.hinterlay.app.render.ExportMark.apply(context, Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)) else null
                val gpu = if (useGpu) GpuCompose(context, project, renderer, mark, plan = { planned[it].get() }, onDrawn = { i ->
                    cuts.remove(i - 1); free.release()
                }) else null
                val result = try { VideoEncoder.encode(
                    out, w, h, fps, frames,
                    draw = { i: Int, canvas: Canvas ->
                        val tw = android.os.SystemClock.elapsedRealtime()
                        var a = cut(i)
                        if (a === BLEND) {
                            // Between two cut-outs: their average (the next one is already on its way).
                            val before = cut(i - 1)?.takeIf { it !== BLEND }
                            val after = if (i + 1 < frames) cut(i + 1)?.takeIf { it !== BLEND } else null
                            a = when {
                                before != null && after != null && before.w == after.w && before.h == after.h && before.rect == after.rect ->
                                    Cut(before.w, before.h, ByteArray(before.bytes.size) { k ->
                                        (((before.bytes[k].toInt() and 0xFF) + (after.bytes[k].toInt() and 0xFF) + 1) shr 1).toByte()
                                    }, before.rect)
                                else -> before ?: after
                            }
                        }
                        val td = android.os.SystemClock.elapsedRealtime()
                        waited += td - tw
                        val mask = a?.takeIf { it.w > 0 && it.h > 0 }?.let { cut ->
                            val m = maskBmp?.takeIf { it.width == cut.w && it.height == cut.h }
                                ?: Bitmap.createBitmap(cut.w, cut.h, Bitmap.Config.ALPHA_8).also { maskBmp?.recycle(); maskBmp = it }
                            m.copyPixelsFromBuffer(java.nio.ByteBuffer.wrap(cut.bytes)); m
                        }
                        if (i == 0 && coverPic != null) canvas.drawBitmap(slots[0], 0f, 0f, null)
                        else renderer.finish(project, tAt(i), slots[i % slots.size], mask, canvas, a?.rect)
                        mark?.let { canvas.drawBitmap(it, 0f, 0f, null) }
                        drawMs += android.os.SystemClock.elapsedRealtime() - td
                        cuts.remove(i - 1)
                        free.release()
                    },
                    onProgress = { onProgress(0.02f + it * 0.96f) },
                    audio = audio,
                    gpu = gpu,
                    bitrate = settings.bitrate ?: autoBitrate(w, h, fps),
                ) } finally {
                    stopped.set(true); free.release(slots.size); reader.join()
                    mark?.recycle()
                    gpuFrames = gpu?.frames ?: 0
                }
                result
            }
        } finally {
            stopped.set(true)
            pool.shutdownNow()
            segmenters.forEach { it.close() }
            slots.forEach { it.recycle() }
            maskBmp?.recycle()
        }
        return ok
        }
        val t0 = android.os.SystemClock.elapsedRealtime()
        // Debug only: a file "force_cpu" in the cache makes the CPU path (to compare the two).
        val gpuAllowed = !(com.hinterlay.app.BuildConfig.DEBUG && File(context.cacheDir, "force_cpu").exists())
        val ok = try { run(useGpu = gpuAllowed) } catch (e: VideoEncoder.GpuFailed) {
            android.util.Log.w("VideoExport", "GPU export failed (${e.message}); making it on the CPU")
            com.hinterlay.app.cloud.Crash.nonFatal("video export: GPU path failed, retried on the CPU", e,
                "width" to w, "height" to h, "fps" to fps, "frames" to frames, "path" to "gpu", "encoder" to VideoEncoder.lastEncoder)
            run(useGpu = false)
        }
        val took = android.os.SystemClock.elapsedRealtime() - t0
        android.util.Log.d("VideoExport", "$frames frames ${w}x$h in $took ms (${took / frames.coerceAtLeast(1)} ms/frame; $gpuFrames on the GPU; reading ${readMs.get()} ms, waiting $waited ms, drawing $drawMs ms, $workers cut-out workers, ${reused.get()} cut-outs reused, ${segmented.get()} made)")
        coverPic?.recycle()
        if (!ok) return null
        val saved = Exporter.saveVideoToGallery(context, out)
        onProgress(1f)
        com.hinterlay.app.cloud.Track.event("video_exported", "clips" to project.clips.size.toString(), "texts" to project.texts.size.toString())
        return Result(out, saved)
    }

    /** A still of [timeMs] at preview size (for the paused preview and the cover). */
    fun still(renderer: VideoRenderer, project: VideoProject, timeMs: Long, into: Bitmap) = renderer.render(project, timeMs, Canvas(into))
}
