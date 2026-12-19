package com.hinterlay.app.video

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import com.hinterlay.app.editor.TextLayer
import java.io.File

/**
 * Debug builds only: times reading and exporting a video with no UI. Start the app with
 * `--es hinterlay_bench_video <file in cacheDir>`; results go to logcat tag "VideoBench". The test export is saved to
 * Movies/Hinterlay like any export: delete it afterwards. A file named rot*.mp4 only saves one frame (bench_frame.png,
 * and bench_ref.png from MediaMetadataRetriever) to check rotation.
 */
object VideoBench {
    fun start(context: Context, name: String?) {
        if (name == null || !com.hinterlay.app.BuildConfig.DEBUG) return
        val app = context.applicationContext
        Thread({ runCatching { if (name.endsWith(".wav")) voice(app, File(app.cacheDir, name)) else run(app, File(app.cacheDir, name)) }
            .onFailure { Log.e(TAG, "bench failed", it) } }, "video-bench").start()
    }

    /** Runs a mono 44.1 kHz WAV through every clean-up level (boost off and on) into cacheDir/voicebench/. */
    private fun voice(context: Context, file: File) {
        val pcm = com.hinterlay.app.audio.VoiceRecorder.read(file) ?: return
        val dir = File(context.cacheDir, "voicebench").apply { mkdirs() }
        for (level in NoiseReduction.entries) for (boost in listOf(false, true)) {
            if (level == NoiseReduction.OFF && !boost) continue
            val t = SystemClock.elapsedRealtime()
            val out = com.hinterlay.app.audio.VoiceEnhance.voiceOver(context, file.path + System.nanoTime(), pcm, level, boost)
            val ms = SystemClock.elapsedRealtime() - t
            val f = File(dir, "${level.name.lowercase()}_${if (boost) "boost" else "plain"}.wav")
            java.io.RandomAccessFile(f, "rw").use { w ->
                w.setLength(0)
                val bb = java.nio.ByteBuffer.allocate(44 + out.size * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                bb.put("RIFF".toByteArray()).putInt(36 + out.size * 2).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
                    .putInt(44100).putInt(88200).putShort(2).putShort(16).put("data".toByteArray()).putInt(out.size * 2)
                for (v in out) bb.putShort(v)
                w.write(bb.array())
            }
            Log.d(TAG, "voice $level boost=$boost: ${pcm.size / 44} ms of sound in $ms ms -> ${f.name}")
        }
        // The clip-sound path: the same recording as stereo through the streaming version.
        for (boost in listOf(false, true)) {
            val t = SystemClock.elapsedRealtime()
            val out = ShortArray(pcm.size)
            val st = com.hinterlay.app.audio.VoiceEnhance.Stream(context, NoiseReduction.MEDIUM, boost) { k, l, _ -> out[k] = l.toShort() }
            for (v in pcm) st.put(v.toInt(), v.toInt())
            st.finish()
            val f = File(dir, "stream_medium_${if (boost) "boost" else "plain"}.wav")
            java.io.RandomAccessFile(f, "rw").use { w ->
                w.setLength(0)
                val bb = java.nio.ByteBuffer.allocate(44 + out.size * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                bb.put("RIFF".toByteArray()).putInt(36 + out.size * 2).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
                    .putInt(44100).putInt(88200).putShort(2).putShort(16).put("data".toByteArray()).putInt(out.size * 2)
                for (v in out) bb.putShort(v)
                w.write(bb.array())
            }
            Log.d(TAG, "stream MEDIUM boost=$boost (stereo): ${SystemClock.elapsedRealtime() - t} ms")
        }
        Log.d(TAG, "voice bench done, ai=${com.hinterlay.app.audio.VoiceEnhance.aiAvailable(context)}")
    }

    private fun run(context: Context, file: File) {
        val uri = Uri.fromFile(file)
        val r = android.media.MediaMetadataRetriever().apply { setDataSource(file.path) }
        val dur = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong(); r.release()
        FrameStream.open(context, uri, 640)?.use { s -> s.frameAt(1000)?.let { b -> File(context.cacheDir, "bench_frame.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } } }
        ClipFrames(context, uri, 640, backwards = true).use { c -> c.frameAt(1000)?.let { b -> File(context.cacheDir, "bench_ref.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } } }
        Log.d(TAG, "saved bench_frame.png and bench_ref.png")
        if (name(file).startsWith("rot")) return
        // 1) Hardware reader at preview size, the whole clip at 30 fps.
        var t = SystemClock.elapsedRealtime(); var n = 0
        FrameStream.open(context, uri, 854)?.use { s -> var ms = 0L; while (ms < dur) { if (s.frameAt(ms) != null) n++; ms += 33 } }
            ?: Log.w(TAG, "FrameStream could not open")
        Log.d(TAG, "FrameStream 854: $n frames of ${dur} ms in ${SystemClock.elapsedRealtime() - t} ms")
        // 2) The old reader, 10 s only.
        t = SystemClock.elapsedRealtime(); n = 0
        ClipFrames(context, uri, 854, backwards = true).use { c -> var ms = 0L; while (ms < minOf(dur, 3_000)) { if (c.frameAt(ms) != null) n++; ms += 33 } }
        Log.d(TAG, "Retriever 854: $n frames of 3 s in ${SystemClock.elapsedRealtime() - t} ms")
        // 3) Export 720p with a text behind the subject from 2 to 5 s (no stored cut-outs).
        val project = VideoProject(
            clips = listOf(VideoClip(1, uri, dur)),
            texts = listOf(VideoText(2, TextLayer(id = 2, text = "Hinterlay"), 2_000, 5_000)),
        )
        t = SystemClock.elapsedRealtime()
        val pcm = AudioMix.mix(context, project)
        Log.d(TAG, "audio mix ${pcm?.size} samples in ${SystemClock.elapsedRealtime() - t} ms")
        t = SystemClock.elapsedRealtime()
        val res = VideoExport.export(context, project, if ("1080" in file.name) VideoExport.Quality.FULL_HD else VideoExport.Quality.HD) { }
        Log.d(TAG, "export ${if (res != null) "ok" else "FAILED"} in ${SystemClock.elapsedRealtime() - t} ms -> ${res?.file}")
    }

    private fun name(f: File) = f.name
    private const val TAG = "VideoBench"
}
