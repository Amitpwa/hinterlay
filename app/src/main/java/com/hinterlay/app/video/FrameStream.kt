package com.hinterlay.app.video

import android.content.Context
import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.Surface
import java.io.Closeable
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.max
import kotlin.math.min

/**
 * Reads a video's frames with the phone's hardware decoder, already scaled to what is needed: MediaCodec decodes
 * into a SurfaceTexture, the GPU turns and shrinks the picture into a small offscreen buffer, and only that small
 * picture is copied into one [Bitmap]. Many times faster than MediaMetadataRetriever, which hands back every frame
 * at full size, so playback, cut-outs and export can read video as it is, with no preparing step.
 *
 * Built for reading forward (playback, export): a jump back, or far ahead, seeks to the key frame before the moment
 * and decodes up to it. The returned Bitmap is reused by the next call. One thread at a time (any thread: the GL
 * context is made current for each call and released after).
 */
class FrameStream private constructor(
    private val extractor: MediaExtractor, format: MediaFormat, maxDim: Int, cover: Pair<Int, Int>?,
    /**
     * GPU export: no context or read-back of its own. The texture lives in the caller's current GL context and
     * [textureAt] only brings the right frame into it; the caller draws it ([oesTexture], [transform], [crop]).
     */
    private val shared: Boolean = false,
) : Closeable {
    private val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else Long.MAX_VALUE
    private val rotation = if (format.containsKey(MediaFormat.KEY_ROTATION)) format.getInteger(MediaFormat.KEY_ROTATION) else 0
    /** Half a source frame: a request this close to the frame on hand gets that frame. */
    private val tolUs = 500_000L / (if (format.containsKey(MediaFormat.KEY_FRAME_RATE)) runCatching { format.getInteger(MediaFormat.KEY_FRAME_RATE) }.getOrDefault(30).coerceIn(10, 240) else 30)
    val width: Int
    val height: Int
    /** The picture's own size, turned upright (before any [cover] crop). */
    val displayW: Int
    val displayH: Int
    /** Part of the upright picture shown: offset x, y, size x, y (0..1). */
    val crop: FloatArray
    /** Half-pixel step for the 4-tap shrink filter (0 = not shrinking much). */
    var stepX = 0f; private set
    var stepY = 0f; private set

    private val egl: Egl? = if (shared) null else Egl()
    private val tex: Int
    private val texture: SurfaceTexture
    private val surface: Surface
    private val codec: MediaCodec
    private val program: Int
    private val stMatrix = FloatArray(16)
    private val pixels: ByteBuffer
    private val bmp: Bitmap
    private val frameLock = Object()
    private var frameAvailable = false

    private var lastPtsUs = -1L
    private var inputDone = false
    private var outputDone = false
    /** Something was fed to the decoder since the last flush. */
    private var fed = false
    private val info = MediaCodec.BufferInfo()
    private var nDecode = 0L; private var nAwait = 0L; private var nDraw = 0L; private var frames = 0

    init {
        val w0 = format.getInteger(MediaFormat.KEY_WIDTH)
        val h0 = format.getInteger(MediaFormat.KEY_HEIGHT)
        val (dw, dh) = if (rotation % 180 != 0) h0 to w0 else w0 to h0
        // [cover]: hand back frames already cropped to fill that size (the export's "fill" frames), so the GPU does
        // the crop and scale instead of a big software scale later. Otherwise: the whole picture, long side maxDim.
        displayW = dw; displayH = dh
        var cropX = 1f; var cropY = 1f
        if (cover != null) {
            width = cover.first; height = cover.second
            val a = dw / dh.toFloat(); val t = width / height.toFloat()
            if (a > t) cropX = t / a else cropY = a / t
        } else {
            val s = min(1f, maxDim.toFloat() / max(dw, dh))
            width = (dw * s).toInt().coerceAtLeast(2)
            height = (dh * s).toInt().coerceAtLeast(2)
        }
        crop = floatArrayOf((1 - cropX) / 2, (1 - cropY) / 2, cropX, cropY)
        egl?.setUp(width, height)
        try {
            tex = IntArray(1).also { GLES20.glGenTextures(1, it, 0) }[0]
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, tex)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            texture = SurfaceTexture(tex).apply {
                setOnFrameAvailableListener({ synchronized(frameLock) { frameAvailable = true; frameLock.notifyAll() } }, callbacks)
            }
            surface = Surface(texture)
            // Sample a little around each output pixel when shrinking a lot, so fine detail doesn't shimmer.
            val srcW = width
            val srcH = height
            val dw0 = (if (rotation % 180 != 0) h0 else w0) * crop[2]
            val dh0 = (if (rotation % 180 != 0) w0 else h0) * crop[3]
            stepX = if (dw0 >= srcW * 1.5f) 0.25f * crop[2] / srcW else 0f
            stepY = if (dh0 >= srcH * 1.5f) 0.25f * crop[3] / srcH else 0f
            if (shared) {
                program = 0
                pixels = ByteBuffer.allocateDirect(4)
                bmp = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
            } else {
                program = buildProgram()
                GLES20.glUseProgram(program)
                GLES20.glUniform4f(GLES20.glGetUniformLocation(program, "uCrop"), crop[0], crop[1], crop[2], crop[3])
                GLES20.glUniform2f(GLES20.glGetUniformLocation(program, "uStep"), stepX, stepY)
                pixels = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder())
                bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            }
            codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!).apply {
                configure(format, surface, null, 0)
                start()
            }
        } catch (e: Throwable) { egl?.tearDown(); throw e } finally { egl?.release() }
    }

    /** The OES texture holding the current frame ([shared] mode). */
    val oesTexture: Int get() = tex
    /** The SurfaceTexture's transform for the current frame ([shared] mode). */
    val transform: FloatArray get() = stMatrix

    /**
     * [shared] mode: brings the frame showing at [sourceMs] into [oesTexture]. Call with the caller's GL context
     * current. False if no frame could be decoded.
     */
    fun textureAt(sourceMs: Long): Boolean {
        val target = (sourceMs * 1000).coerceIn(0, max(0, durationUs - 1))
        if (lastPtsUs >= 0 && target in (lastPtsUs - tolUs)..(lastPtsUs + tolUs)) return true
        if (lastPtsUs >= 0 && outputDone && target >= lastPtsUs) return true
        if (broken) return false
        return try {
            if (lastPtsUs < 0 || target < lastPtsUs - tolUs || target > lastPtsUs + SEEK_AHEAD_US) seek(target)
            decodeTo(target) || lastPtsUs >= 0
        } catch (e: Exception) { fail(e); false }
    }

    /** The frame showing at [sourceMs] (nearest), or null if none could be decoded. */
    fun frameAt(sourceMs: Long): Bitmap? {
        val target = (sourceMs * 1000).coerceIn(0, max(0, durationUs - 1))
        if (lastPtsUs >= 0 && target in (lastPtsUs - tolUs)..(lastPtsUs + tolUs)) return bmp
        if (lastPtsUs >= 0 && outputDone && target >= lastPtsUs) return bmp // past the last frame
        if (broken) return null
        egl?.makeCurrent()
        try {
            // seek() flushes the decoder, which throws once the decoder is in an error state (for example when the
            // phone takes codecs back for a 1080p export), so it stays inside the try.
            if (lastPtsUs < 0 || target < lastPtsUs - tolUs || target > lastPtsUs + SEEK_AHEAD_US) seek(target)
            return if (decodeTo(target)) bmp else bmp.takeIf { lastPtsUs >= 0 }
        }
        catch (e: Exception) { fail(e); return null }
        finally { egl?.release() }
    }

    /**
     * True after the decoder failed (MediaCodec.CodecException and friends): every later read returns nothing, so the
     * owner can close this stream and read the clip another way.
     */
    @Volatile var broken = false
        private set

    private fun fail(e: Exception) {
        Log.w(TAG, "decode failed (${e.javaClass.simpleName}): ${e.message}")
        if (e is IllegalStateException) { // CodecException is one: the decoder won't recover
            if (!broken) com.hinterlay.app.cloud.Crash.nonFatal("video decode: hardware decoder failed", e,
                "decoder" to runCatching { codec.name }.getOrDefault(""), "width" to width, "height" to height)
            broken = true
        }
    }

    private fun seek(targetUs: Long) {
        extractor.seekTo(targetUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        if (fed) { codec.flush(); fed = false }
        inputDone = false; outputDone = false; lastPtsUs = -1
    }

    /** Decodes forward and draws the first frame at (or just before) [targetUs]. False if the stream ended first. */
    private fun decodeTo(targetUs: Long): Boolean {
        val start = System.nanoTime()
        val deadline = start + 3_000_000_000L
        while (System.nanoTime() < deadline) {
            // Keep the decoder's queue full (it works several frames ahead), then take what it has.
            while (!inputDone) {
                val ii = codec.dequeueInputBuffer(0)
                if (ii < 0) break
                val n = extractor.readSampleData(codec.getInputBuffer(ii)!!, 0)
                if (n < 0) { codec.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inputDone = true }
                else { codec.queueInputBuffer(ii, 0, n, extractor.sampleTime, 0); extractor.advance() }
                fed = true
            }
            if (outputDone) return false
            val oi = codec.dequeueOutputBuffer(info, 5_000)
            if (oi < 0) continue
            val eos = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
            val show = info.size > 0 && info.presentationTimeUs >= targetUs - tolUs
            codec.releaseOutputBuffer(oi, show)
            if (show) {
                val t1 = System.nanoTime()
                if (!awaitFrame()) return false
                val t2 = System.nanoTime()
                texture.updateTexImage()
                texture.getTransformMatrix(stMatrix)
                if (!shared) draw()
                nDecode += t1 - start; nAwait += t2 - t1; nDraw += System.nanoTime() - t2; frames++
                lastPtsUs = info.presentationTimeUs
                if (eos) outputDone = true
                return true
            }
            if (eos) { outputDone = true; return false }
        }
        Log.w(TAG, "decoder stalled")
        return false
    }

    private fun awaitFrame(): Boolean = synchronized(frameLock) {
        val until = System.currentTimeMillis() + 500
        while (!frameAvailable) {
            val left = until - System.currentTimeMillis()
            if (left <= 0) return@synchronized false
            frameLock.wait(left)
        }
        frameAvailable = false
        true
    }

    private fun draw() {
        GLES20.glViewport(0, 0, width, height)
        GLES20.glUseProgram(program)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, tex)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "uST"), 1, false, stMatrix, 0)
        val pos = GLES20.glGetAttribLocation(program, "aPos")
        val uv = GLES20.glGetAttribLocation(program, "aUv")
        quad.position(0); GLES20.glVertexAttribPointer(pos, 2, GLES20.GL_FLOAT, false, 16, quad); GLES20.glEnableVertexAttribArray(pos)
        quad.position(2); GLES20.glVertexAttribPointer(uv, 2, GLES20.GL_FLOAT, false, 16, quad); GLES20.glEnableVertexAttribArray(uv)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        pixels.rewind()
        GLES20.glReadPixels(0, 0, width, height, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixels)
        pixels.rewind()
        bmp.copyPixelsFromBuffer(pixels)
    }

    private fun buildProgram(): Int {
        fun shader(type: Int, src: String) = GLES20.glCreateShader(type).also { GLES20.glShaderSource(it, src); GLES20.glCompileShader(it) }
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, shader(GLES20.GL_VERTEX_SHADER, VERTEX))
        GLES20.glAttachShader(p, shader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT))
        GLES20.glLinkProgram(p)
        val ok = IntArray(1); GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0)
        check(ok[0] == GLES20.GL_TRUE) { "shader link failed: ${GLES20.glGetProgramInfoLog(p)}" }
        return p
    }

    override fun close() {
        if (frames > 0) Log.d(TAG, "${codec.name}: $frames frames ${width}x$height, per frame: decode ${nDecode / frames / 1000} us, wait ${nAwait / frames / 1000} us, draw+read ${nDraw / frames / 1000} us")
        runCatching { codec.stop() }; runCatching { codec.release() }
        runCatching { extractor.release() }
        runCatching { surface.release() }; runCatching { texture.release() }
        egl?.tearDown()
        if (shared) runCatching { GLES20.glDeleteTextures(1, intArrayOf(tex), 0) }
        bmp.recycle()
    }

    /** Own EGL context on a small offscreen surface; current only while a call is running. */
    private class Egl {
        var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
        var context: EGLContext = EGL14.EGL_NO_CONTEXT
        var surface: EGLSurface = EGL14.EGL_NO_SURFACE

        fun setUp(w: Int, h: Int) {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            check(display != EGL14.EGL_NO_DISPLAY) { "no EGL display" }
            val v = IntArray(2); check(EGL14.eglInitialize(display, v, 0, v, 1)) { "EGL init failed" }
            val attrs = intArrayOf(
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT, EGL14.EGL_NONE,
            )
            val configs = arrayOfNulls<EGLConfig>(1); val n = IntArray(1)
            check(EGL14.eglChooseConfig(display, attrs, 0, configs, 0, 1, n, 0) && n[0] > 0) { "no EGL config" }
            context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
            check(context != EGL14.EGL_NO_CONTEXT) { "no EGL context" }
            surface = EGL14.eglCreatePbufferSurface(display, configs[0], intArrayOf(EGL14.EGL_WIDTH, w, EGL14.EGL_HEIGHT, h, EGL14.EGL_NONE), 0)
            check(surface != EGL14.EGL_NO_SURFACE) { "no EGL surface" }
            makeCurrent()
        }

        fun makeCurrent() { check(EGL14.eglMakeCurrent(display, surface, surface, context)) { "eglMakeCurrent failed" } }
        fun release() { if (display != EGL14.EGL_NO_DISPLAY) EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT) }
        fun tearDown() {
            if (display == EGL14.EGL_NO_DISPLAY) return
            release()
            EGL14.eglDestroySurface(display, surface)
            EGL14.eglDestroyContext(display, context)
            display = EGL14.EGL_NO_DISPLAY
        }
    }

    companion object {
        private const val TAG = "FrameStream"

        /** True when [open] can read this video (a video track that isn't HDR). Cheap: reads only the header. */
        fun readable(context: Context, uri: Uri): Boolean {
            val ex = MediaExtractor()
            return try {
                ex.setDataSource(context, uri, null)
                (0 until ex.trackCount).map { ex.getTrackFormat(it) }.firstOrNull { it.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true }?.let { f ->
                    val transfer = if (f.containsKey(MediaFormat.KEY_COLOR_TRANSFER)) f.getInteger(MediaFormat.KEY_COLOR_TRANSFER) else 0
                    transfer != MediaFormat.COLOR_TRANSFER_ST2084 && transfer != MediaFormat.COLOR_TRANSFER_HLG
                } ?: false
            } catch (e: Exception) { false } finally { runCatching { ex.release() } }
        }
        /** Further ahead than this, seeking to a key frame beats decoding every frame in between. */
        private const val SEEK_AHEAD_US = 1_500_000L

        /** SurfaceTexture "frame ready" callbacks for every stream. */
        private val callbacks: Handler by lazy { Handler(HandlerThread("frame-stream").apply { start() }.looper) }

        // Full-screen quad: x, y, u, v. A clip's rotation needs nothing here: decoding to a surface, MediaCodec
        // turns the picture itself (it is in the SurfaceTexture's transform), we only swap width and height.
        private val quad: FloatBuffer = ByteBuffer.allocateDirect(16 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(floatArrayOf(-1f, -1f, 0f, 0f, 1f, -1f, 1f, 0f, -1f, 1f, 0f, 1f, 1f, 1f, 1f, 1f)); position(0)
        }

        private const val VERTEX = """
            attribute vec2 aPos;
            attribute vec2 aUv;
            uniform mat4 uST;
            uniform vec4 uCrop; // offset x, y, scale x, y (upright picture space)
            varying vec2 vUv;
            void main() {
                gl_Position = vec4(aPos.x, -aPos.y, 0.0, 1.0); // flipped, so rows read top first
                vUv = (uST * vec4(uCrop.xy + aUv * uCrop.zw, 0.0, 1.0)).xy;
            }"""

        private const val FRAGMENT = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            uniform samplerExternalOES uTex;
            uniform vec2 uStep;
            varying vec2 vUv;
            void main() {
                gl_FragColor = 0.25 * (texture2D(uTex, vUv + vec2(-uStep.x, -uStep.y)) + texture2D(uTex, vUv + vec2(uStep.x, -uStep.y))
                    + texture2D(uTex, vUv + vec2(-uStep.x, uStep.y)) + texture2D(uTex, vUv + vec2(uStep.x, uStep.y)));
                gl_FragColor.a = 1.0;
            }"""

        /**
         * Opens [uri] for reading at long side [maxDim], or null when the hardware path can't (no video track, HDR
         * video whose colours it would get wrong, decoder refused): callers then fall back to MediaMetadataRetriever.
         */
        fun open(context: Context, uri: Uri, maxDim: Int, cover: Pair<Int, Int>? = null, shared: Boolean = false): FrameStream? {
            val ex = MediaExtractor()
            return try {
                ex.setDataSource(context, uri, null)
                val track = (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true }
                    ?: run { ex.release(); return null }
                val format = ex.getTrackFormat(track)
                val transfer = if (format.containsKey(MediaFormat.KEY_COLOR_TRANSFER)) format.getInteger(MediaFormat.KEY_COLOR_TRANSFER) else 0
                if (transfer == MediaFormat.COLOR_TRANSFER_ST2084 || transfer == MediaFormat.COLOR_TRANSFER_HLG) { ex.release(); return null }
                ex.selectTrack(track)
                FrameStream(ex, format, maxDim, cover, shared)
            } catch (e: Exception) {
                Log.w(TAG, "can't open $uri: ${e.message}")
                runCatching { ex.release() }
                null
            }
        }
    }
}
