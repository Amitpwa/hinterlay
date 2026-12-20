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
import kotlin.math.abs
import kotlin.math.max

/**
 * Records a voice-over from the microphone into a mono 16-bit WAV at [Music.RATE]. Everything stays on the
 * phone. Clean-up is not baked in: it is applied when mixing ([VoiceEnhance]) so it can be changed
 * afterwards.
 */
class VoiceRecorder(private val file: File) {
    @Volatile private var running = false
    private var thread: Thread? = null
    /** 0..1, the loudness right now (for the level meter). */
    @Volatile var level = 0f; private set
    @Volatile var recordedMs = 0L; private set
    /** Loudness so far, one peak (0..1) per [PEAK_SAMPLES] samples, for the live waveform. */
    private val peaks = ArrayList<Float>()
    fun envelope(): FloatArray = synchronized(peaks) { peaks.toFloatArray() }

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
            var chunkN = 0; var chunkPeak = 0
            try {
                while (running) {
                    val n = rec.read(buf, 0, buf.size)
                    if (n <= 0) continue
                    bytes.clear()
                    var peak = 0
                    for (i in 0 until n) {
                        bytes.putShort(buf[i]); val a = abs(buf[i].toInt()); peak = max(peak, a)
                        chunkPeak = max(chunkPeak, a)
                        if (++chunkN == PEAK_SAMPLES) { synchronized(peaks) { peaks.add(chunkPeak / 32768f) }; chunkN = 0; chunkPeak = 0 }
                    }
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
        /** Samples per envelope peak (~23 ms). */
        const val PEAK_SAMPLES = 1024

        /** [pcm] as [n] peaks 0..1 (for drawing a waveform). */
        fun peaksOf(pcm: ShortArray, n: Int): FloatArray {
            if (n <= 0 || pcm.isEmpty()) return FloatArray(0)
            val out = FloatArray(n)
            for (i in 0 until n) {
                val a = (i.toLong() * pcm.size / n).toInt(); val b = ((i + 1).toLong() * pcm.size / n).toInt().coerceAtMost(pcm.size)
                var m = 0
                for (k in a until b) { val v = abs(pcm[k].toInt()); if (v > m) m = v }
                out[i] = m / 32768f
            }
            return out
        }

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
