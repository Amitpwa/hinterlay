package com.hinterlay.app.video

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri

/**
 * The model of the coming video editor. Kept deliberately small for now: a project is an ordered
 * list of clips, each with a trim window and speed, plus text overlays and an optional music track.
 * Rendering and export will reuse `export/VideoEncoder.kt`; text behind the subject will reuse the
 * photo Compositor frame by frame.
 */
data class VideoClip(
    val uri: Uri,
    val durationMs: Long,
    val trimStartMs: Long = 0,
    val trimEndMs: Long = durationMs,
    val speed: Float = 1f,
) {
    val playedMs: Long get() = ((trimEndMs - trimStartMs) / speed).toLong()
}

/** A word or line shown between [startMs] and [endMs] of the whole video. */
data class VideoText(val text: String, val startMs: Long, val endMs: Long, val behindSubject: Boolean = true)

enum class VideoRatio(val label: String, val w: Int, val h: Int) {
    Story("9:16", 9, 16), Square("1:1", 1, 1), Post("4:5", 4, 5), Wide("16:9", 16, 9)
}

data class VideoProject(
    val clips: List<VideoClip> = emptyList(),
    val texts: List<VideoText> = emptyList(),
    val musicUri: Uri? = null,
    val ratio: VideoRatio = VideoRatio.Story,
) {
    val durationMs: Long get() = clips.sumOf { it.playedMs }
}

/** The editing tools, in the order they appear. [ready] false shows them as "Soon". */
enum class VideoTool(val label: String, val ready: Boolean) {
    Clips("Clips", true),
    Trim("Trim", false),
    Split("Split", false),
    Text("Text behind", false),
    Music("Music", false),
    Speed("Speed", false),
    Filters("Filters", false),
    Ratio("Ratio", true),
}

object VideoProbe {
    fun duration(context: Context, uri: Uri): Long = runCatching {
        MediaMetadataRetriever().use { r ->
            r.setDataSource(context, uri)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() ?: 0L
        }
    }.getOrDefault(0L)

    /** A small frame for the timeline. */
    fun thumb(context: Context, uri: Uri, atMs: Long = 0, size: Int = 160): Bitmap? = runCatching {
        MediaMetadataRetriever().use { r ->
            r.setDataSource(context, uri)
            r.getScaledFrameAtTime(atMs * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, size, size)
        }
    }.getOrNull()
}
