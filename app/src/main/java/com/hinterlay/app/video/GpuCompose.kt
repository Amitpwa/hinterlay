package com.hinterlay.app.video

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLUtils
import android.util.Log
import com.hinterlay.app.export.VideoEncoder
import com.hinterlay.app.render.PhotoAdjust
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.max

/**
 * One export frame done on the GPU: the clip at [sourceMs] of clip number [clip], whether something sits behind the
 * subject then ([behind]), and the subject's stored cut-out for it ([cut]: width, height, alpha bytes).
 */
internal class GpuPlan(val clip: Int, val sourceMs: Long, val timeMs: Long, val behind: Boolean, val cut: Triple<Int, Int, ByteArray>?)

/**
 * Draws export frames with the GPU straight onto the encoder's input surface, so the picture never leaves the
 * GPU: the decoded clip (cropped to fill, its colour look and vignette), the texts behind the subject, the subject
 * again through its cut-out, the texts in front, the corner mark. Texts are still drawn by the same Canvas code as the
 * preview (so every style looks the same) into a see-through picture that is then laid on top.
 *
 * Frames it can't do (clip played backwards, fit with bars, a transition, no stored cut-out) get no [GpuPlan] and
 * are made by the CPU path as before.
 */
internal class GpuCompose(
    private val context: Context,
    private val project: VideoProject,
    private val renderer: VideoRenderer,
    private val mark: Bitmap?,
    /** Blocks until the frame is planned; null = made by the CPU path. */
    private val plan: (Int) -> GpuPlan?,
    private val onDrawn: (Int) -> Unit,
) : VideoEncoder.GpuFrames {
    private var w = 0
    private var h = 0
    private var clipProg = 0
    private var texProg = 0
    private val streams = LinkedHashMap<Long, FrameStream>(4, 0.75f, true)
    private var overlay: Bitmap? = null
    private var overlayCanvas: Canvas? = null
    private val tex = IntArray(4) // overlay, mark, mask, (spare)
    private var overlaySized = false
    private var markReady = false
    var frames = 0; private set
    private var nDecode = 0L; private var nItems = 0L; private var nGl = 0L

    override fun setUp(width: Int, height: Int) {
        w = width; h = height
        clipProg = program(CLIP_VERTEX, CLIP_FRAGMENT)
        texProg = program(TEX_VERTEX, TEX_FRAGMENT)
        GLES20.glGenTextures(tex.size, tex, 0)
        for (t in tex) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, t)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        }
        checkGl("set up")
    }

    override fun draw(index: Int): Boolean {
        val p = plan(index) ?: return false
        val clip = project.clips[p.clip]
        val t0 = System.nanoTime()
        val s = stream(clip)
        if (!s.textureAt(p.sourceMs)) throw VideoEncoder.GpuFailed("no frame at ${p.sourceMs} ms")
        val t1 = System.nanoTime()
        GLES20.glViewport(0, 0, w, h)
        GLES20.glDisable(GLES20.GL_BLEND)
        drawClip(s, clip.adjust, null, null)
        if (p.behind) {
            layer(p.timeMs, behind = true)
            p.cut?.let { cut ->
                // The subject back on top of the text behind it: the same picture again, seen only through the cut-out.
                GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex[2])
                GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1)
                GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_ALPHA, cut.first, cut.second, 0, GLES20.GL_ALPHA, GLES20.GL_UNSIGNED_BYTE, ByteBuffer.wrap(cut.third))
                GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 4)
                GLES20.glEnable(GLES20.GL_BLEND)
                GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
                drawClip(s, clip.adjust, coverRect(s), tex[2])
            }
        }
        layer(p.timeMs, behind = false)
        mark?.let { m ->
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex[1])
            if (!markReady) { GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, m, 0); markReady = true }
            drawTexture(tex[1])
        }
        checkGl("frame $index")
        nDecode += t1 - t0; nGl += System.nanoTime() - t1
        frames++
        onDrawn(index)
        return true
    }

    /** The texts (and pictures) behind or in front of the subject, drawn on the CPU into a see-through layer. */
    private fun layer(timeMs: Long, behind: Boolean) {
        val ti = System.nanoTime()
        val bmp = overlay ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { overlay = it; overlayCanvas = Canvas(it) }
        bmp.eraseColor(0)
        val any = renderer.drawItems(project, timeMs, overlayCanvas!!, behind)
        nItems += System.nanoTime() - ti
        if (!any) return
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex[0])
        if (!overlaySized) { GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0); overlaySized = true }
        else GLUtils.texSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, bmp)
        drawTexture(tex[0])
    }

    /** A premultiplied picture the size of the frame, over what is there. */
    private fun drawTexture(t: Int) {
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glUseProgram(texProg)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, t)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(texProg, "uTex"), 0)
        quad(texProg)
    }

    private fun drawClip(s: FrameStream, adjust: PhotoAdjust, maskRect: RectF?, maskTex: Int?) {
        GLES20.glUseProgram(clipProg)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, s.oesTexture)
        fun loc(n: String) = GLES20.glGetUniformLocation(clipProg, n)
        GLES20.glUniform1i(loc("uTex"), 0)
        GLES20.glUniformMatrix4fv(loc("uST"), 1, false, s.transform, 0)
        GLES20.glUniform4f(loc("uCrop"), s.crop[0], s.crop[1], s.crop[2], s.crop[3])
        GLES20.glUniform2f(loc("uStep"), s.stepX, s.stepY)
        GLES20.glUniform2f(loc("uSize"), w.toFloat(), h.toFloat())
        val (m, o) = colour(adjust)
        GLES20.glUniformMatrix4fv(loc("uCm"), 1, false, m, 0)
        GLES20.glUniform4f(loc("uCo"), o[0], o[1], o[2], 0f)
        GLES20.glUniform1f(loc("uVig"), if (adjust.vignette > 0.01f) adjust.vignette * 190f / 255f else 0f)
        if (maskRect != null && maskTex != null) {
            GLES20.glUniform1f(loc("uUseMask"), 1f)
            GLES20.glUniform1i(loc("uMask"), 1)
            GLES20.glUniform4f(loc("uMaskRect"), maskRect.left, maskRect.top, maskRect.width(), maskRect.height())
        } else {
            GLES20.glUniform1f(loc("uUseMask"), 0f)
            GLES20.glUniform1i(loc("uMask"), 1)
        }
        quad(clipProg)
    }

    /** Where the whole (uncropped) clip picture sits when it fills the frame: the rect its cut-out is laid over. */
    private fun coverRect(s: FrameStream): RectF {
        val sc = max(w / s.displayW.toFloat(), h / s.displayH.toFloat())
        val dw = s.displayW * sc; val dh = s.displayH * sc
        return RectF((w - dw) / 2, (h - dh) / 2, (w + dw) / 2, (h + dh) / 2)
    }

    private val colours = HashMap<PhotoAdjust, Pair<FloatArray, FloatArray>>()
    /** The clip look's colour matrix in GL form (column-major 4x4 + offset in 0..1). */
    private fun colour(a: PhotoAdjust): Pair<FloatArray, FloatArray> = colours.getOrPut(a) {
        val m = FloatArray(16).also { android.opengl.Matrix.setIdentityM(it, 0) }
        val o = FloatArray(3)
        a.colorMatrix()?.array?.let { cm ->
            for (row in 0 until 3) {
                for (col in 0 until 4) m[col * 4 + row] = cm[row * 5 + col]
                o[row] = cm[row * 5 + 4] / 255f
            }
        }
        m to o
    }

    private fun stream(clip: VideoClip): FrameStream {
        streams[clip.id]?.let { return it }
        while (streams.size >= 2) streams.remove(streams.keys.first())?.close()
        val s = FrameStream.open(context, clip.uri, max(w, h), w to h, shared = true)
            ?: throw VideoEncoder.GpuFailed("can't decode ${clip.uri} on the GPU")
        streams[clip.id] = s
        return s
    }

    private fun quad(prog: Int) {
        val pos = GLES20.glGetAttribLocation(prog, "aPos"); val uv = GLES20.glGetAttribLocation(prog, "aUv")
        QUAD.position(0); GLES20.glVertexAttribPointer(pos, 2, GLES20.GL_FLOAT, false, 16, QUAD); GLES20.glEnableVertexAttribArray(pos)
        QUAD.position(2); GLES20.glVertexAttribPointer(uv, 2, GLES20.GL_FLOAT, false, 16, QUAD); GLES20.glEnableVertexAttribArray(uv)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun checkGl(where: String) {
        val e = GLES20.glGetError()
        if (e != GLES20.GL_NO_ERROR) throw VideoEncoder.GpuFailed("GL error 0x${Integer.toHexString(e)} at $where")
    }

    override fun close() {
        if (frames > 0) Log.d("GpuCompose", "$frames frames on the GPU, per frame: decode ${nDecode / frames / 1000} us, texts ${nItems / frames / 1000} us, GL ${nGl / frames / 1000} us")
        streams.values.forEach { runCatching { it.close() } }; streams.clear()
        runCatching { GLES20.glDeleteTextures(tex.size, tex, 0) }
        runCatching { GLES20.glDeleteProgram(clipProg); GLES20.glDeleteProgram(texProg) }
        overlay?.recycle(); overlay = null
    }

    private fun program(vs: String, fs: String): Int {
        fun shader(type: Int, src: String) = GLES20.glCreateShader(type).also {
            GLES20.glShaderSource(it, src); GLES20.glCompileShader(it)
            val ok = IntArray(1); GLES20.glGetShaderiv(it, GLES20.GL_COMPILE_STATUS, ok, 0)
            if (ok[0] != GLES20.GL_TRUE) throw VideoEncoder.GpuFailed("shader: ${GLES20.glGetShaderInfoLog(it)}")
        }
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, shader(GLES20.GL_VERTEX_SHADER, vs))
        GLES20.glAttachShader(p, shader(GLES20.GL_FRAGMENT_SHADER, fs))
        GLES20.glLinkProgram(p)
        val ok = IntArray(1); GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0)
        if (ok[0] != GLES20.GL_TRUE) throw VideoEncoder.GpuFailed("link: ${GLES20.glGetProgramInfoLog(p)}")
        return p
    }

    private companion object {
        // x, y, u, v; v = 0 at the bottom (GL's way). The encoder surface shows GL's top row at the top.
        val QUAD: FloatBuffer = ByteBuffer.allocateDirect(64).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(floatArrayOf(-1f, -1f, 0f, 0f, 1f, -1f, 1f, 0f, -1f, 1f, 0f, 1f, 1f, 1f, 1f, 1f)); position(0)
        }

        const val CLIP_VERTEX = """
            attribute vec2 aPos;
            attribute vec2 aUv;
            uniform mat4 uST;
            uniform vec4 uCrop;
            varying vec2 vUv;
            void main() {
                gl_Position = vec4(aPos, 0.0, 1.0);
                vUv = (uST * vec4(uCrop.xy + aUv * uCrop.zw, 0.0, 1.0)).xy;
            }"""

        // Same steps as the Canvas path: shrink filter, colour matrix (clamped), vignette, and optionally only where
        // the cut-out is (its alpha laid over uMaskRect, in pixels from the top left).
        const val CLIP_FRAGMENT = """
            #extension GL_OES_EGL_image_external : require
            precision highp float;
            uniform samplerExternalOES uTex;
            uniform vec2 uStep;
            uniform mat4 uCm;
            uniform vec4 uCo;
            uniform float uVig;
            uniform vec2 uSize;
            uniform float uUseMask;
            uniform sampler2D uMask;
            uniform vec4 uMaskRect;
            varying vec2 vUv;
            void main() {
                vec4 c = 0.25 * (texture2D(uTex, vUv + vec2(-uStep.x, -uStep.y)) + texture2D(uTex, vUv + vec2(uStep.x, -uStep.y))
                    + texture2D(uTex, vUv + vec2(-uStep.x, uStep.y)) + texture2D(uTex, vUv + vec2(uStep.x, uStep.y)));
                vec3 rgb = clamp((uCm * vec4(c.rgb, 1.0)).rgb + uCo.rgb, 0.0, 1.0);
                vec2 px = vec2(gl_FragCoord.x, uSize.y - gl_FragCoord.y);
                if (uVig > 0.0) {
                    float d = length(px - uSize * 0.5) / (length(uSize) * 0.5);
                    rgb *= 1.0 - uVig * clamp((d - 0.55) / 0.45, 0.0, 1.0);
                }
                float a = 1.0;
                if (uUseMask > 0.5) {
                    vec2 m = (px - uMaskRect.xy) / uMaskRect.zw;
                    a = (m.x < 0.0 || m.y < 0.0 || m.x > 1.0 || m.y > 1.0) ? 0.0 : texture2D(uMask, m).a;
                }
                gl_FragColor = vec4(rgb, a);
            }"""

        // A Bitmap uploaded as is: its row 0 (top) is texture v = 0.
        const val TEX_VERTEX = """
            attribute vec2 aPos;
            attribute vec2 aUv;
            varying vec2 vUv;
            void main() { gl_Position = vec4(aPos, 0.0, 1.0); vUv = vec2(aUv.x, 1.0 - aUv.y); }"""

        const val TEX_FRAGMENT = """
            precision mediump float;
            uniform sampler2D uTex;
            varying vec2 vUv;
            void main() { gl_FragColor = texture2D(uTex, vUv); }"""
    }
}
