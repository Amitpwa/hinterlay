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
        Thread({ runCatching { run(app, File(app.cacheDir, name)) }.onFailure { Log.e(TAG, "bench failed", it) } }, "video-bench").start()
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
