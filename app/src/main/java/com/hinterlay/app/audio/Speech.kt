package com.hinterlay.app.audio

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale

/**
 * Text to speech with the phone's own speech engine. Only voices installed on the phone are offered (none that need
 * the internet), so the words never leave the device. Speech is written as a voice-over WAV: mono 16-bit at
 * [Music.RATE], the same as a mic recording.
 */
class Speech(context: Context) : AutoCloseable {
    private val app = context.applicationContext
    private val pending = HashMap<String, CompletableDeferred<Boolean>>()

    /** Null while the engine starts, then true (ready) or false (no speech engine on this phone). */
    private val _ready = MutableStateFlow<Boolean?>(null); val ready = _ready.asStateFlow()

    private val tts: TextToSpeech = TextToSpeech(app) { status -> _ready.value = status == TextToSpeech.SUCCESS }.apply {
        setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String) = Unit
            override fun onDone(id: String) { synchronized(pending) { pending.remove(id) }?.complete(true) }
            @Deprecated("Deprecated in Java") override fun onError(id: String) { synchronized(pending) { pending.remove(id) }?.complete(false) }
            override fun onError(id: String, errorCode: Int) { synchronized(pending) { pending.remove(id) }?.complete(false) }
        })
    }

    /** Installed, offline voices, grouped by language (the phone's own language first). */
    fun voices(): Map<Locale, List<Voice>> {
        val raw = runCatching { tts.voices }.getOrNull().orEmpty()
        val all = raw.filter { v ->
            !v.isNetworkConnectionRequired && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in v.features
        }
        val mine = Locale.getDefault()
        // Nothing marked installed (some engines report so before first use): the engine's own default voice.
        if (all.isEmpty()) return runCatching { tts.defaultVoice }.getOrNull()?.let { mapOf(Locale(it.locale.language, it.locale.country) to listOf(it)) }.orEmpty()
        return all.groupBy { Locale(it.locale.language, it.locale.country) }
            .toSortedMap(compareBy<Locale>({ it.language != mine.language }, { it != Locale(mine.language, mine.country) }, { it.displayName }))
            .mapValues { (_, v) -> v.sortedBy { it.name } }
    }

    val maxLength: Int get() = TextToSpeech.getMaxSpeechInputLength()

    private fun apply(voice: Voice?, rate: Float, pitch: Float) {
        voice?.let { tts.voice = it }
        tts.setSpeechRate(rate)
        tts.setPitch(pitch)
    }

    /** Says [text] out loud (the Preview button). */
    fun preview(text: String, voice: Voice?, rate: Float, pitch: Float) {
        apply(voice, rate, pitch)
        tts.speak(text.take(maxLength), TextToSpeech.QUEUE_FLUSH, null, "preview")
    }

    fun stop() { runCatching { tts.stop() } }

    /**
     * Writes [text] as a voice-over WAV into [out]. Returns its length in ms, or null when the engine fails.
     */
    suspend fun toVoiceOver(text: String, voice: Voice?, rate: Float, pitch: Float, out: File): Long? {
        val raw = File(app.cacheDir, "tts_${System.nanoTime()}.wav")
        val id = "file-${System.nanoTime()}"
        val done = CompletableDeferred<Boolean>()
        synchronized(pending) { pending[id] = done }
        stop()
        apply(voice, rate, pitch)
        if (tts.synthesizeToFile(text.take(maxLength), Bundle(), raw, id) != TextToSpeech.SUCCESS) {
            synchronized(pending) { pending.remove(id) }; return null
        }
        // Long texts take a while on slow engines; give up after two minutes.
        val ok = withTimeoutOrNull(120_000) { done.await() } == true
        return try {
            if (!ok) null else withContext(Dispatchers.IO) { convert(raw, out) }
        } finally { raw.delete() }
    }

    override fun close() { runCatching { tts.stop(); tts.shutdown() } }

    companion object {
        /**
         * Any 16-bit PCM WAV (engines write 16-24 kHz, mono or stereo) -> mono 16-bit at [Music.RATE] with the same
         * 44-byte header the mic recorder writes. Returns the length in ms, or null for a file it can't read.
         */
        fun convert(src: File, out: File): Long? {
            val all = src.readBytes()
            if (all.size < 12 || String(all, 0, 4) != "RIFF" || String(all, 8, 4) != "WAVE") return null
            var rate = 0; var channels = 0; var bits = 0
            var dataAt = -1; var dataLen = 0
            var p = 12
            while (p + 8 <= all.size) {
                val id = String(all, p, 4)
                val len = ByteBuffer.wrap(all, p + 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
                val body = p + 8
                if (id == "fmt ") {
                    val b = ByteBuffer.wrap(all, body, 16).order(ByteOrder.LITTLE_ENDIAN)
                    b.short; channels = b.short.toInt(); rate = b.int; b.int; b.short; bits = b.short.toInt()
                } else if (id == "data") {
                    dataAt = body
                    // Some engines leave the size at 0 or too big while streaming: take what is there.
                    dataLen = if (len <= 0 || body + len > all.size) all.size - body else len
                    break
                }
                p = body + len + (len and 1)
            }
            if (dataAt < 0 || rate <= 0 || channels !in 1..2 || bits != 16) return null
            val sb = ByteBuffer.wrap(all, dataAt, dataLen).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            val frames = sb.remaining() / channels
            val mono = FloatArray(frames) { i ->
                if (channels == 1) sb.get(i).toFloat() else (sb.get(2 * i) + sb.get(2 * i + 1)) / 2f
            }
            // Linear resampling to 44.1 kHz (speech has little above 8 kHz, so this is clean enough).
            val n = (frames.toLong() * Music.RATE / rate).toInt()
            val pcm = ShortArray(n) { j ->
                val x = j.toDouble() * rate / Music.RATE
                val i = x.toInt(); val f = (x - i).toFloat()
                val a = mono[i.coerceAtMost(frames - 1)]; val b = mono[(i + 1).coerceAtMost(frames - 1)]
                (a + (b - a) * f).toInt().coerceIn(-32768, 32767).toShort()
            }
            if (pcm.isEmpty()) return null
            out.parentFile?.mkdirs()
            RandomAccessFile(out, "rw").use { f ->
                f.setLength(0)
                val data = pcm.size * 2
                val h = ByteBuffer.allocate(44 + data).order(ByteOrder.LITTLE_ENDIAN)
                h.put("RIFF".toByteArray()).putInt(36 + data).put("WAVE".toByteArray())
                h.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(Music.RATE).putInt(Music.RATE * 2).putShort(2).putShort(16)
                h.put("data".toByteArray()).putInt(data)
                pcm.forEach { h.putShort(it) }
                f.write(h.array())
            }
            return pcm.size * 1000L / Music.RATE
        }
    }
}
