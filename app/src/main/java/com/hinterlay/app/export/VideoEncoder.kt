package com.hinterlay.app.export

import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.opengl.EGL14
import android.opengl.EGLExt
import android.opengl.GLES20
import java.io.File

/**
 * Turns a series of drawn frames into an H.264 .mp4. Each frame is drawn by the caller onto a canvas, converted to
 * YUV and handed to the phone's video encoder with an exact timestamp, so the speed is right however long drawing takes.
 */
object VideoEncoder {

    /** Compressed audio ready to go into the MP4: the codec's format plus every encoded frame with its timestamp. */
    /**
     * Frames drawn with GL straight onto the encoder's input surface (no picture copied through the CPU).
     * [setUp] runs on the encoding thread once its GL context is current; [draw] then returns true when it drew
     * frame i itself, false when the frame should come from the Canvas callback instead. A [GpuFailed] thrown from
     * either one ends the export (the caller can run it again without the GPU).
     */
    interface GpuFrames {
        fun setUp(width: Int, height: Int)
        fun draw(index: Int): Boolean
        fun close()
    }
    class GpuFailed(msg: String) : Exception(msg)

    class AacTrack(val format: MediaFormat, val frames: List<Pair<ByteArray, MediaCodec.BufferInfo>>)

    /**
     * An H.264 encoder configured for [format] (not started). Tries every encoder that says it can make this size, in
     * the platform's order (hardware first), so one that refuses (busy, or no 1080x1920) doesn't end the export; the
     * platform default if none says so. [surface]: called between configure and start (to take the input surface).
     */
    /** Name of the H.264 encoder opened last (for crash reports: which hardware made the video). */
    @Volatile var lastEncoder: String = ""
        private set

    private fun openAvcEncoder(format: MediaFormat, surface: ((MediaCodec) -> Unit)? = null): MediaCodec {
        val w = format.getInteger(MediaFormat.KEY_WIDTH); val h = format.getInteger(MediaFormat.KEY_HEIGHT)
        val names = runCatching {
            android.media.MediaCodecList(android.media.MediaCodecList.REGULAR_CODECS).codecInfos.filter { info ->
                info.isEncoder && info.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_VIDEO_AVC, true) } &&
                    runCatching { info.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC).videoCapabilities.isSizeSupported(w, h) }.getOrDefault(false)
            }.map { it.name }
        }.getOrDefault(emptyList())
        var last: Exception? = null
        for (name in names.ifEmpty { listOf(null) }) {
            var c: MediaCodec? = null
            try {
                c = if (name != null) MediaCodec.createByCodecName(name) else MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
                c.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                surface?.invoke(c)
                lastEncoder = c.name
                return c
            } catch (e: Exception) {
                android.util.Log.w("VideoEncoder", "encoder ${name ?: c?.name} refused ${w}x$h: ${e.message}")
                runCatching { c?.release() }
                last = e
            }
        }
        throw last ?: IllegalStateException("no H.264 encoder for ${w}x$h")
    }

    /** Compresses 44.1 kHz stereo 16-bit [pcm] to AAC (128 kbps). Returns null if the phone can't do it. */
    fun encodeAac(pcm: ShortArray, sampleRate: Int = 44100): AacTrack? {
        var codec: MediaCodec? = null
        return try {
            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 2).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }
            val c = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            codec = c
            c.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            c.start()
            val bytes = java.nio.ByteBuffer.allocate(pcm.size * 2).order(java.nio.ByteOrder.nativeOrder())
            bytes.asShortBuffer().put(pcm)
            val total = pcm.size * 2
            var pos = 0
            var eos = false
            var outFormat: MediaFormat? = null
            val out = ArrayList<Pair<ByteArray, MediaCodec.BufferInfo>>()
            val info = MediaCodec.BufferInfo()
            while (true) {
                if (!eos) {
                    val i = c.dequeueInputBuffer(1_000)
                    if (i >= 0) {
                        val buf = c.getInputBuffer(i)!!
                        buf.clear()
                        val n = minOf(buf.remaining(), total - pos)
                        val pts = (pos / 4L) * 1_000_000L / sampleRate // 4 bytes per stereo frame
                        if (n <= 0) { c.queueInputBuffer(i, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM); eos = true }
                        else {
                            bytes.position(pos); bytes.limit(pos + n)
                            buf.put(bytes); bytes.clear()
                            c.queueInputBuffer(i, 0, n, pts, 0)
                            pos += n
                        }
                    }
                }
                val o = c.dequeueOutputBuffer(info, if (eos) 10_000 else 1_000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) outFormat = c.outputFormat
                else if (o >= 0) {
                    val buf = c.getOutputBuffer(o)!!
                    if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                        buf.position(info.offset); buf.limit(info.offset + info.size)
                        val data = ByteArray(info.size)
                        buf.get(data)
                        out.add(data to MediaCodec.BufferInfo().also { it.set(0, data.size, info.presentationTimeUs, info.flags) })
                    }
                    c.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
            outFormat?.let { AacTrack(it, out) }
        } catch (e: Exception) {
            null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
        }
    }

    /**
     * Encodes [frameCount] frames at [fps]. [draw] is called once per frame, in order, with a canvas the size of the video.
     * [onProgress] gets 0..1. Returns true when the file is complete; on failure the file is deleted.
     */
    fun encode(
        out: File, width: Int, height: Int, fps: Int, frameCount: Int,
        draw: (index: Int, canvas: Canvas) -> Unit, onProgress: (Float) -> Unit,
        audio: java.util.concurrent.Future<AacTrack?>? = null,
        gpu: GpuFrames? = null,
        bitrate: Int? = null,
    ): Boolean {
        // Fast path: frames go to the encoder through the GPU (no colour conversion on the CPU).
        encodeViaSurface(out, width, height, fps, frameCount, draw, onProgress, audio, gpu, bitrate)?.let { return it }
        if (gpu != null) throw GpuFailed("no encoder input surface")
        val w = width and 1.inv() // encoders need even sizes
        val h = height and 1.inv()
        var codec: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        return try {
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                setInteger(MediaFormat.KEY_BIT_RATE, bitrate ?: (w.toLong() * h * fps * 0.14).toInt().coerceIn(2_000_000, 18_000_000))
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            codec = openAvcEncoder(format).also { it.start() }
            muxer = MediaMuxer(out.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val px = IntArray(w * h)
            val info = MediaCodec.BufferInfo()
            var sent = 0
            var eosSent = false
            var track = -1
            val c = codec!!
            val mx = muxer!!
            loop@ while (true) {
                if (!eosSent) {
                    val idx = c.dequeueInputBuffer(10_000)
                    if (idx >= 0) {
                        val pts = sent * 1_000_000L / fps
                        if (sent >= frameCount) {
                            c.queueInputBuffer(idx, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            eosSent = true
                        } else {
                            draw(sent, canvas)
                            bmp.getPixels(px, 0, w, 0, 0, w, h)
                            fillYuv(c.getInputImage(idx) ?: throw IllegalStateException("No input image"), px, w, h)
                            c.queueInputBuffer(idx, 0, w * h * 3 / 2, pts, 0)
                            sent++
                            onProgress(sent / frameCount.toFloat() * 0.96f)
                        }
                    }
                }
                val oi = c.dequeueOutputBuffer(info, 10_000)
                when {
                    oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        track = mx.addTrack(c.outputFormat)
                        val sound = runCatching { audio?.get() }.getOrNull()
                        val audioTrack = sound?.let { mx.addTrack(it.format) } ?: -1
                        mx.start()
                        muxerStarted = true
                        // The music is short, so it goes in right away; the muxer lays the two tracks out in time order.
                        if (sound != null && audioTrack >= 0) {
                            for ((data, bi) in sound.frames) mx.writeSampleData(audioTrack, java.nio.ByteBuffer.wrap(data), bi)
                        }
                    }
                    oi >= 0 -> {
                        val buf = c.getOutputBuffer(oi)
                        if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                        if (buf != null && info.size > 0 && muxerStarted) {
                            buf.position(info.offset)
                            buf.limit(info.offset + info.size)
                            mx.writeSampleData(track, buf, info)
                        }
                        c.releaseOutputBuffer(oi, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break@loop
                    }
                }
            }
            bmp.recycle()
            onProgress(1f)
            true
        } catch (e: Exception) {
            android.util.Log.w("VideoEncoder", "buffer encode ${w}x$h failed", e)
            out.delete()
            false
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { if (muxerStarted) muxer?.stop() }
            runCatching { muxer?.release() }
        }
    }

    /**
     * Like [encode], but each drawn frame is handed to the encoder's own input surface as a GPU texture with its exact
     * timestamp, so the encoder does the colour conversion in hardware. Null when this phone can't set it up (then the
     * caller uses the CPU path); otherwise true/false like [encode].
     */
    private fun encodeViaSurface(
        out: File, width: Int, height: Int, fps: Int, frameCount: Int,
        draw: (index: Int, canvas: Canvas) -> Unit, onProgress: (Float) -> Unit, audio: java.util.concurrent.Future<AacTrack?>?,
        gpu: GpuFrames?, bitrate: Int?,
    ): Boolean? {
        val w = width and 1.inv()
        val h = height and 1.inv()
        var codec: MediaCodec? = null
        var gl: GlInput? = null
        try {
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, bitrate ?: (w.toLong() * h * fps * 0.14).toInt().coerceIn(2_000_000, 18_000_000))
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            codec = openAvcEncoder(format) { c -> gl = GlInput(c.createInputSurface(), w, h) }
            codec.start()
        } catch (e: Exception) {
            android.util.Log.w("VideoEncoder", "surface input unavailable, using buffers: ${e.message}")
            runCatching { gl?.close() }; runCatching { codec?.release() }
            return null
        }
        val c = codec!!
        val input = gl!!
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        return try {
            val mx = MediaMuxer(out.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4).also { muxer = it }
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val info = MediaCodec.BufferInfo()
            var track = -1
            var videoFormat: MediaFormat? = null
            // Until the sound is ready (it is made at the same time), finished video is held in memory.
            val held = ArrayList<Pair<ByteArray, MediaCodec.BufferInfo>>()
            fun startMuxer(sound: AacTrack?) {
                track = mx.addTrack(videoFormat!!)
                val audioTrack = sound?.let { mx.addTrack(it.format) } ?: -1
                mx.start(); muxerStarted = true
                if (sound != null && audioTrack >= 0) for ((data, bi) in sound.frames) mx.writeSampleData(audioTrack, java.nio.ByteBuffer.wrap(data), bi)
                for ((data, bi) in held) mx.writeSampleData(track, java.nio.ByteBuffer.wrap(data), bi)
                held.clear()
            }
            fun maybeStart(wait: Boolean) {
                if (muxerStarted || videoFormat == null) return
                if (audio == null) startMuxer(null)
                else if (wait || audio.isDone) startMuxer(runCatching { audio.get() }.getOrNull())
            }
            /** Writes out whatever the encoder has ready; with [untilEnd], waits for the end of the stream. */
            fun drain(untilEnd: Boolean) {
                while (true) {
                    val oi = c.dequeueOutputBuffer(info, if (untilEnd) 10_000 else 0)
                    when {
                        oi == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!untilEnd) return
                        oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> videoFormat = c.outputFormat
                        oi >= 0 -> {
                            val buf = c.getOutputBuffer(oi)
                            if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                            maybeStart(wait = false)
                            if (buf != null && info.size > 0) {
                                buf.position(info.offset); buf.limit(info.offset + info.size)
                                if (muxerStarted) mx.writeSampleData(track, buf, info)
                                else held += ByteArray(info.size).also { buf.get(it) } to MediaCodec.BufferInfo().also { it.set(0, info.size, info.presentationTimeUs, info.flags) }
                            }
                            c.releaseOutputBuffer(oi, false)
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                        }
                    }
                }
            }
            gpu?.setUp(w, h)
            for (i in 0 until frameCount) {
                val pts = i * 1_000_000_000L / fps
                if (gpu != null && gpu.draw(i)) input.present(pts)
                else { draw(i, canvas); input.post(bmp, pts) }
                drain(false)
                onProgress((i + 1) / frameCount.toFloat() * 0.96f)
            }
            c.signalEndOfInputStream()
            drain(true)
            maybeStart(wait = true)
            bmp.recycle()
            onProgress(1f)
            true
        } catch (e: GpuFailed) {
            out.delete(); throw e
        } catch (e: Exception) {
            android.util.Log.w("VideoEncoder", "surface encode failed: ${e.message}")
            out.delete()
            if (gpu != null) throw GpuFailed("encode failed: ${e.message}")
            false
        } finally {
            runCatching { gpu?.close() }
            runCatching { c.stop() }; runCatching { c.release() }
            runCatching { input.close() }
            runCatching { if (muxerStarted) muxer?.stop() }
            runCatching { muxer?.release() }
        }
    }

    /** An EGL window on the encoder's input surface that shows one Bitmap per frame. */
    private class GlInput(private val surface: android.view.Surface, private val w: Int, private val h: Int) : java.io.Closeable {
        private val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        private val context: android.opengl.EGLContext
        private val window: android.opengl.EGLSurface
        private val program: Int
        private val tex: Int
        private var uploaded = false
        private val quad = java.nio.ByteBuffer.allocateDirect(64).order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer().apply {
            // x, y, u, v: bitmap row 0 is texture v = 0, drawn at the top
            put(floatArrayOf(-1f, -1f, 0f, 1f, 1f, -1f, 1f, 1f, -1f, 1f, 0f, 0f, 1f, 1f, 1f, 0f)); position(0)
        }

        init {
            val v = IntArray(2); check(EGL14.eglInitialize(display, v, 0, v, 1)) { "EGL init failed" }
            val configs = arrayOfNulls<android.opengl.EGLConfig>(1); val n = IntArray(1)
            check(EGL14.eglChooseConfig(display, intArrayOf(
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL_RECORDABLE_ANDROID, 1, EGL14.EGL_NONE,
            ), 0, configs, 0, 1, n, 0) && n[0] > 0) { "no recordable EGL config" }
            context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
            check(context != EGL14.EGL_NO_CONTEXT) { "no EGL context" }
            window = EGL14.eglCreateWindowSurface(display, configs[0], surface, intArrayOf(EGL14.EGL_NONE), 0)
            check(window != EGL14.EGL_NO_SURFACE) { "no EGL window" }
            check(EGL14.eglMakeCurrent(display, window, window, context)) { "eglMakeCurrent failed" }
            fun shader(type: Int, src: String) = GLES20.glCreateShader(type).also { GLES20.glShaderSource(it, src); GLES20.glCompileShader(it) }
            program = GLES20.glCreateProgram().also { p ->
                GLES20.glAttachShader(p, shader(GLES20.GL_VERTEX_SHADER, "attribute vec2 aPos; attribute vec2 aUv; varying vec2 vUv; void main() { gl_Position = vec4(aPos, 0.0, 1.0); vUv = aUv; }"))
                GLES20.glAttachShader(p, shader(GLES20.GL_FRAGMENT_SHADER, "precision mediump float; uniform sampler2D uTex; varying vec2 vUv; void main() { gl_FragColor = texture2D(uTex, vUv); }"))
                GLES20.glLinkProgram(p)
                val ok = IntArray(1); GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0); check(ok[0] == GLES20.GL_TRUE) { "link failed" }
            }
            tex = IntArray(1).also { GLES20.glGenTextures(1, it, 0) }[0]
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        }

        /** Shows [bmp] (w x h) as the frame at [ptsNs]. Call on the thread that created this. */
        fun post(bmp: Bitmap, ptsNs: Long) {
            GLES20.glDisable(GLES20.GL_BLEND)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
            if (!uploaded) { android.opengl.GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0); uploaded = true }
            else android.opengl.GLUtils.texSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, bmp)
            GLES20.glViewport(0, 0, w, h)
            GLES20.glUseProgram(program)
            val pos = GLES20.glGetAttribLocation(program, "aPos"); val uv = GLES20.glGetAttribLocation(program, "aUv")
            quad.position(0); GLES20.glVertexAttribPointer(pos, 2, GLES20.GL_FLOAT, false, 16, quad); GLES20.glEnableVertexAttribArray(pos)
            quad.position(2); GLES20.glVertexAttribPointer(uv, 2, GLES20.GL_FLOAT, false, 16, quad); GLES20.glEnableVertexAttribArray(uv)
            GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uTex"), 0)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            present(ptsNs)
        }

        /** Hands what is drawn on the surface now to the encoder as the frame at [ptsNs]. */
        fun present(ptsNs: Long) {
            EGLExt.eglPresentationTimeANDROID(display, window, ptsNs)
            check(EGL14.eglSwapBuffers(display, window)) { "eglSwapBuffers failed" }
        }

        override fun close() {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(display, window)
            EGL14.eglDestroyContext(display, context)
            surface.release()
        }

        companion object { private const val EGL_RECORDABLE_ANDROID = 0x3142 }
    }

    /** ARGB pixels to the encoder's YUV 4:2:0 planes (BT.601, video range), whatever their strides are. */
    private fun fillYuv(img: Image, px: IntArray, w: Int, h: Int) {
        val yp = img.planes[0]
        val up = img.planes[1]
        val vp = img.planes[2]
        val yb = yp.buffer
        val ub = up.buffer
        val vb = vp.buffer
        // Luma is most of the work: build each row in an array and copy it in one go when the plane allows.
        val line = ByteArray(w)
        for (y in 0 until h) {
            val row = y * yp.rowStride
            val src = y * w
            for (x in 0 until w) {
                val c = px[src + x]
                line[x] = (((66 * ((c shr 16) and 255) + 129 * ((c shr 8) and 255) + 25 * (c and 255) + 128) shr 8) + 16).toByte()
            }
            if (yp.pixelStride == 1) { yb.position(row); yb.put(line, 0, w) }
            else for (x in 0 until w) yb.put(row + x * yp.pixelStride, line[x])
        }
        for (y in 0 until h / 2) {
            val urow = y * up.rowStride
            val vrow = y * vp.rowStride
            for (x in 0 until w / 2) {
                // Average of the 2x2 block, so edges stay clean.
                val i = (2 * y) * w + 2 * x
                val c0 = px[i]; val c1 = px[i + 1]; val c2 = px[i + w]; val c3 = px[i + w + 1]
                val r = (((c0 shr 16) and 255) + ((c1 shr 16) and 255) + ((c2 shr 16) and 255) + ((c3 shr 16) and 255)) shr 2
                val g = (((c0 shr 8) and 255) + ((c1 shr 8) and 255) + ((c2 shr 8) and 255) + ((c3 shr 8) and 255)) shr 2
                val b = ((c0 and 255) + (c1 and 255) + (c2 and 255) + (c3 and 255)) shr 2
                ub.put(urow + x * up.pixelStride, (((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128).toByte())
                vb.put(vrow + x * vp.pixelStride, (((112 * r - 94 * g - 18 * b + 128) shr 8) + 128).toByte())
            }
        }
    }
}
