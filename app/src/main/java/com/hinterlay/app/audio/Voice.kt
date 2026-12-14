package com.hinterlay.app.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.DataInputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Records a voice-over from the microphone into a mono 16-bit WAV at [Music.RATE]. Everything stays on the
 * phone. Noise reduction is not baked in: it is applied when mixing ([Denoise]) so its strength can be
 * changed afterwards.
 */
class VoiceRecorder(private val file: File) {
    @Volatile private var running = false
    private var thread: Thread? = null
    /** 0..1, the loudness right now (for the level meter). */
    @Volatile var level = 0f; private set
    @Volatile var recordedMs = 0L; private set

    /** False when the microphone can't be opened (no permission, or in use by another app). */
    @SuppressLint("MissingPermission") // the screen asks for RECORD_AUDIO before starting
    fun start(): Boolean {
        val min = AudioRecord.getMinBufferSize(Music.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (min <= 0) return false
        val rec = runCatching {
            AudioRecord(MediaRecorder.AudioSource.MIC, Music.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, max(min, 8192) * 2)
        }.getOrNull() ?: return false
        if (rec.state != AudioRecord.STATE_INITIALIZED) { rec.release(); return false }
        file.parentFile?.mkdirs()
        val out = RandomAccessFile(file, "rw").apply { setLength(0); write(ByteArray(44)) } // header written at the end
        running = true
        rec.startRecording()
        thread = Thread({
            val buf = ShortArray(2048)
            val bytes = ByteBuffer.allocate(buf.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            var samples = 0L
            try {
                while (running) {
                    val n = rec.read(buf, 0, buf.size)
                    if (n <= 0) continue
                    bytes.clear()
                    var peak = 0
                    for (i in 0 until n) { bytes.putShort(buf[i]); peak = max(peak, abs(buf[i].toInt())) }
                    out.write(bytes.array(), 0, n * 2)
                    samples += n
                    recordedMs = samples * 1000 / Music.RATE
                    level = level * 0.6f + (peak / 32768f) * 0.4f
                }
            } finally {
                runCatching { rec.stop() }; rec.release()
                writeHeader(out, samples)
                out.close()
            }
        }, "voice-record").apply { start() }
        return true
    }

    /** Stops and finishes the file. Returns its length in ms. */
    fun stop(): Long { running = false; thread?.join(); thread = null; level = 0f; return recordedMs }

    private fun writeHeader(f: RandomAccessFile, samples: Long) {
        val data = samples * 2
        val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        h.put("RIFF".toByteArray()).putInt((36 + data).toInt()).put("WAVE".toByteArray())
        h.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(Music.RATE).putInt(Music.RATE * 2).putShort(2).putShort(16)
        h.put("data".toByteArray()).putInt(data.toInt())
        f.seek(0); f.write(h.array())
    }

    companion object {
        /** A mono WAV written by [VoiceRecorder] as samples. */
        fun read(file: File): ShortArray? = runCatching {
            DataInputStream(file.inputStream().buffered()).use { s ->
                val all = s.readBytes()
                if (all.size <= 44) return null
                val bb = ByteBuffer.wrap(all, 44, all.size - 44).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                ShortArray(bb.remaining()).also { bb.get(it) }
            }
        }.getOrNull()
    }
}

/**
 * Noise reduction for voice-overs by spectral subtraction: the steady background (hiss, hum, fan, traffic
 * rumble) is learnt from the quietest moments of the recording and taken out of every moment, gently, so
 * the voice stays natural. Plus a low cut below about 80 Hz (handling noise, wind thumps).
 */
object Denoise {
    private const val N = 1024
    private const val HOP = N / 2
    private val window = FloatArray(N) { sqrt(0.5f - 0.5f * cos(2 * PI * it / N).toFloat()) } // sqrt-Hann: analysis x synthesis sums to 1

    private val cache = object : LinkedHashMap<String, ShortArray>(4, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, ShortArray>) = size > 4
    }

    /** [pcm] cleaned at [strength] (0 = untouched). Results are cached by [key] (file + level). */
    fun apply(key: String, pcm: ShortArray, strength: Float): ShortArray {
        if (strength <= 0f || pcm.size < N * 2) return pcm
        synchronized(cache) { cache[key]?.let { return it } }
        val frames = (pcm.size - N) / HOP + 1
        val bins = N / 2 + 1
        val re = FloatArray(N); val im = FloatArray(N)
        // 1) Magnitudes of every frame, and each frame's energy.
        val mags = Array(frames) { FloatArray(bins) }
        val energy = FloatArray(frames)
        for (f in 0 until frames) {
            for (i in 0 until N) { re[i] = pcm[f * HOP + i] * window[i]; im[i] = 0f }
            fft(re, im)
            var e = 0f
            for (b in 0 until bins) { val m = sqrt(re[b] * re[b] + im[b] * im[b]); mags[f][b] = m; e += m }
            energy[f] = e
        }
        // 2) The noise: the average spectrum of the quietest 15% of moments (pauses between words).
        val quiet = energy.indices.sortedBy { energy[it] }.take(max(1, frames * 15 / 100))
        val noise = FloatArray(bins)
        for (f in quiet) for (b in 0 until bins) noise[b] += mags[f][b] / quiet.size
        // 3) Subtract it, with a floor and gains smoothed over time so nothing "warbles".
        val out = FloatArray(pcm.size)
        val gain = FloatArray(bins) { 1f }
        val lowCut = (80f * N / Music.RATE).toInt()
        for (f in 0 until frames) {
            for (i in 0 until N) { re[i] = pcm[f * HOP + i] * window[i]; im[i] = 0f }
            fft(re, im)
            for (b in 0 until bins) {
                val target = if (b <= lowCut) 0f else max(FLOOR, 1f - strength * noise[b] / (mags[f][b] + 1e-3f))
                // Open quickly for speech, close slowly.
                gain[b] = if (target > gain[b]) target else gain[b] * 0.7f + target * 0.3f
                re[b] *= gain[b]; im[b] *= gain[b]
                if (b in 1 until N / 2) { re[N - b] = re[b]; im[N - b] = -im[b] } // keep the signal real
            }
            ifft(re, im)
            for (i in 0 until N) out[f * HOP + i] += re[i] * window[i]
        }
        val res = ShortArray(pcm.size) { i -> out[i].toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort() }
        synchronized(cache) { cache[key] = res }
        return res
    }

    private const val FLOOR = 0.06f // about -24 dB: background is lowered, never cut to dead silence

    /** In-place radix-2 FFT (N a power of two). */
    private fun fft(re: FloatArray, im: FloatArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j or bit
            if (i < j) { var t = re[i]; re[i] = re[j]; re[j] = t; t = im[i]; im[i] = im[j]; im[j] = t }
        }
        var len = 2
        while (len <= n) {
            val ang = -2 * PI / len
            val wr = cos(ang).toFloat(); val wi = sin(ang).toFloat()
            var i = 0
            while (i < n) {
                var cr = 1f; var ci = 0f
                for (k in 0 until len / 2) {
                    val a = i + k; val b = a + len / 2
                    val tr = re[b] * cr - im[b] * ci; val ti = re[b] * ci + im[b] * cr
                    re[b] = re[a] - tr; im[b] = im[a] - ti; re[a] += tr; im[a] += ti
                    val ncr = cr * wr - ci * wi; ci = cr * wi + ci * wr; cr = ncr
                }
                i += len
            }
            len = len shl 1
        }
    }

    private fun ifft(re: FloatArray, im: FloatArray) {
        for (i in im.indices) im[i] = -im[i]
        fft(re, im)
        val n = re.size.toFloat()
        for (i in re.indices) { re[i] /= n; im[i] = -im[i] / n }
    }

    @Suppress("unused") private fun clamp01(v: Float) = min(1f, max(0f, v))
}
