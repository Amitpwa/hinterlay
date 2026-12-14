package com.hinterlay.app.video

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import com.hinterlay.app.audio.Music
import com.hinterlay.app.export.Exporter
import com.hinterlay.app.export.VideoEncoder
import java.io.File
import kotlin.math.roundToInt

/** The whole video's sound: every clip's own audio (trimmed, sped, at its volume) plus the music. */
object AudioMix {
    /** 44.1 kHz stereo 16-bit interleaved, exactly as long as the project. Null when silent. */
    fun mix(context: Context, project: VideoProject): ShortArray? {
        val total = project.durationMs
        if (total <= 0) return null
        val frames = (total * Music.RATE / 1000).toInt()
        val acc = FloatArray(frames * Music.CHANNELS)
        var any = false
        var startMs = 0L
        for (clip in project.clips) {
            if (clip.volume > 0.01f) {
                val src = Music.decode(context, clip.uri, clip.trimStartMs, clip.trimEndMs - clip.trimStartMs)
                if (src != null && src.isNotEmpty()) {
                    any = true
                    val srcFrames = src.size / Music.CHANNELS
                    val outFrames = (clip.playedMs * Music.RATE / 1000).toInt()
                    val base = (startMs * Music.RATE / 1000).toInt()
                    for (f in 0 until outFrames) {
                        val sf = (f * clip.speed).toInt()          // speed changes pitch too, like a tape
                        if (sf >= srcFrames || base + f >= frames) break
                        for (ch in 0 until Music.CHANNELS) acc[(base + f) * Music.CHANNELS + ch] += src[sf * Music.CHANNELS + ch] * clip.volume
                    }
                }
            }
            startMs += clip.playedMs
        }
        project.music?.let { m ->
            val pcm = when {
                m.builtIn != null -> Music.synth(m.builtIn, total / 1000.0)
                m.uri != null -> Music.decode(context, m.uri, 0, total, pad = false)
                else -> null
            }
            if (pcm != null && pcm.isNotEmpty()) {
                any = true
                // Loop a short song to the video's length first, then fade the whole bed, so the only fades are at
                // the video's real start and end (not a dip at every loop seam).
                val bed = ShortArray(acc.size) { pcm[it % pcm.size] }
                Music.fade(bed, 150, 1200)
                for (i in acc.indices) acc[i] += bed[i] * m.volume
            }
        }
        if (!any) return null
        return ShortArray(acc.size) { acc[it].roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort() }
    }
}

/** Renders a [VideoProject] to an MP4 and saves it to Movies/Hinterlay. */
object VideoExport {
    const val FPS = 30

    enum class Quality(val label: String, val shortSide: Int) { HD("720p", 720), FULL_HD("1080p", 1080) }

    class Result(val file: File, val savedToGallery: Boolean)

    /** Blocking; call off the main thread. [onProgress] gets 0..1. Returns null on failure. */
    fun export(context: Context, project: VideoProject, quality: Quality, onProgress: (Float) -> Unit): Result? {
        if (project.clips.isEmpty()) return null
        val (w, h) = VideoRenderer.sizeFor(project.ratio, quality.shortSide)
        val frames = (project.durationMs * FPS / 1000).toInt().coerceAtLeast(1)
        onProgress(0.01f)
        val audio = AudioMix.mix(context, project)?.let { VideoEncoder.encodeAac(it) }
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val out = File(dir, "hinterlay_video_${System.currentTimeMillis()}.mp4")
        val ok = VideoRenderer(context, w, h).use { renderer ->
            VideoEncoder.encode(
                out, w, h, FPS, frames,
                draw = { i: Int, canvas: Canvas -> renderer.render(project, i * 1000L / FPS, canvas) },
                onProgress = { onProgress(0.02f + it * 0.96f) },
                audio = audio,
            )
        }
        if (!ok) return null
        val saved = Exporter.saveVideoToGallery(context, out)
        onProgress(1f)
        com.hinterlay.app.cloud.Track.event("video_exported", "clips" to project.clips.size.toString(), "texts" to project.texts.size.toString())
        return Result(out, saved)
    }

    /** A still of [timeMs] at preview size (for the paused preview and the cover). */
    fun still(renderer: VideoRenderer, project: VideoProject, timeMs: Long, into: Bitmap) = renderer.render(project, timeMs, Canvas(into))
}
