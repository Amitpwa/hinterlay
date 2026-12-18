package com.hinterlay.app.video

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.hinterlay.app.editor.TextLayer

/** Frame shape of the finished video. */
enum class VideoRatio(val label: String, val w: Int, val h: Int) {
    Story("9:16", 9, 16), Post("4:5", 4, 5), Square("1:1", 1, 1), Wide("16:9", 16, 9)
}

/**
 * How a clip arrives. A transition plays over the first [VideoClip.transitionMs] of the incoming clip,
 * blending from the previous clip's last frame, so the total length never changes when you add one.
 */
enum class Transition(val label: String) {
    NONE("None"),
    DISSOLVE("Dissolve"),
    FADE_BLACK("Fade black"),
    FADE_WHITE("Flash"),
    SLIDE_LEFT("Slide left"),
    SLIDE_RIGHT("Slide right"),
    SLIDE_UP("Slide up"),
    PUSH("Push"),
    ZOOM_IN("Zoom in"),
    ZOOM_OUT("Zoom out"),
    SPIN("Spin"),
    WIPE("Wipe"),
    IRIS("Reveal"),
    BLINDS("Blinds"),
    GLITCH("Glitch"),
}

/** One-tap entrance and exit motions for text, layered on top of keyframes. */
enum class TextAnim(val label: String) {
    NONE("None"), FADE("Fade"), RISE("Rise"), DROP("Drop"), POP("Pop"), SLIDE("Slide"),
    ZOOM("Zoom"), SPIN("Spin"), BLUR("Soft"), TYPEWRITER("Typewriter"), BEND("Unbend"),
}

data class VideoClip(
    val id: Long,
    val uri: Uri,
    /** Full length of the source file. */
    val sourceMs: Long,
    val trimStartMs: Long = 0,
    val trimEndMs: Long = sourceMs,
    /** 0.25..4. Changes the length on the timeline. */
    val speed: Float = 1f,
    /** Clip sound, 0..2 (1 = as recorded). */
    val volume: Float = 1f,
    val transition: Transition = Transition.NONE,
    val transitionMs: Long = 500,
    /** Plays backwards (picture and sound). */
    val reversed: Boolean = false,
    /** Colour look and sliders (the photo editor's looks), applied to this clip's picture. */
    val adjust: com.hinterlay.app.render.PhotoAdjust = com.hinterlay.app.render.PhotoAdjust(),
) {
    /** How long the clip lasts on the timeline. */
    val playedMs: Long get() = ((trimEndMs - trimStartMs) / speed).toLong().coerceAtLeast(MIN_CLIP_MS)

    /** Source time (inside the file) for a time [localMs] since this clip started on the timeline. */
    fun sourceTimeMs(localMs: Long): Long =
        if (reversed) (trimEndMs - 1 - localMs * speed).toLong().coerceIn(trimStartMs, trimEndMs - 1)
        else (trimStartMs + localMs * speed).toLong().coerceIn(trimStartMs, trimEndMs)

    /** The source time of the clip's last shown frame (what a transition fades out of). */
    val lastSourceMs: Long get() = if (reversed) trimStartMs else trimEndMs - 1
}

/**
 * Text on the video. Its look (font, colour, 3D material...) is a normal [TextLayer] from the photo
 * editor, so every style works in video too. Position, scale, rotation, opacity, bend and letter
 * spacing can each be keyframed; [enter] and [exit] add quick one-tap motions on top.
 */
data class VideoText(
    val id: Long,
    val style: TextLayer,
    val startMs: Long,
    val endMs: Long,
    val position: AnimatedPos = AnimatedPos(style.x, style.y),
    val scale: Animated = Animated(1f),
    val rotation: Animated = Animated(style.rotation),
    val opacity: Animated = Animated(1f),
    /** -1 (smile) .. 0 (straight) .. 1 (arch). */
    val bend: Animated = Animated(0f),
    val spacing: Animated = Animated(style.letterSpacing),
    val enter: TextAnim = TextAnim.FADE,
    val exit: TextAnim = TextAnim.FADE,
    val enterMs: Long = 450,
    val exitMs: Long = 350,
    /**
     * A picture or sticker instead of words (PNG in the app's files). It moves, animates and can sit behind
     * the subject exactly like text; its width is the style's sizeRel x the frame width.
     */
    val image: String? = null,
    /** Height / width of [image]. */
    val imageAspect: Float = 1f,
) {
    val isImage get() = image != null

    val hasKeys get() = position.keys.isNotEmpty() || scale.keys.isNotEmpty() || rotation.keys.isNotEmpty() ||
        opacity.keys.isNotEmpty() || bend.keys.isNotEmpty() || spacing.keys.isNotEmpty()

    /** Every keyframe time on any property (for the diamonds on the timeline). */
    val keyTimes: List<Long> get() = (position.keys.map { it.timeMs } + scale.keys.map { it.timeMs } + rotation.keys.map { it.timeMs } +
        opacity.keys.map { it.timeMs } + bend.keys.map { it.timeMs } + spacing.keys.map { it.timeMs }).distinct().sorted()

    fun isActive(timeMs: Long) = timeMs in startMs until endMs

    /** Moves the whole text (and its keyframes) along the timeline. */
    fun shifted(deltaMs: Long) = copy(
        startMs = startMs + deltaMs, endMs = endMs + deltaMs, position = position.shifted(deltaMs), scale = scale.shifted(deltaMs),
        rotation = rotation.shifted(deltaMs), opacity = opacity.shifted(deltaMs), bend = bend.shifted(deltaMs), spacing = spacing.shifted(deltaMs),
    )

    /**
     * The text exactly as it looks at [timeMs], ready for the photo Compositor, or null when not visible.
     * Keyframes first, then the enter / exit motion on top.
     */
    fun layerAt(timeMs: Long): TextLayer? {
        if (!isActive(timeMs)) return null
        var (x, y) = position.at(timeMs)
        var s = scale.at(timeMs)
        var rot = rotation.at(timeMs)
        var alpha = opacity.at(timeMs).coerceIn(0f, 1f)
        var b = bend.at(timeMs)
        var text = style.text
        // 0 -> 1 while entering, 1 -> 0 while leaving.
        val inP = if (enter == TextAnim.NONE) 1f else ((timeMs - startMs).toFloat() / enterMs.coerceAtLeast(1)).coerceIn(0f, 1f)
        val outP = if (exit == TextAnim.NONE) 1f else ((endMs - timeMs).toFloat() / exitMs.coerceAtLeast(1)).coerceIn(0f, 1f)
        fun applyAnim(anim: TextAnim, p: Float, leaving: Boolean) {
            if (p >= 1f) return
            val e = Easing.EASE_OUT.apply(p)
            when (anim) {
                TextAnim.NONE -> Unit
                TextAnim.FADE -> alpha *= e
                TextAnim.RISE -> { y += (1f - e) * 0.08f * (if (leaving) -1 else 1); alpha *= e }
                TextAnim.DROP -> { y -= (1f - e) * 0.08f * (if (leaving) -1 else 1); alpha *= e }
                TextAnim.POP -> { s *= Easing.BACK.apply(p).coerceAtLeast(0.01f); alpha *= ease01(p * 2f) }
                TextAnim.SLIDE -> { x += (1f - e) * 0.6f * (if (leaving) 1 else -1); alpha *= ease01(p * 1.5f) }
                TextAnim.ZOOM -> { s *= 1f + (1f - e) * 1.2f; alpha *= e }
                TextAnim.SPIN -> { rot += (1f - e) * 180f; s *= e.coerceAtLeast(0.01f); alpha *= e }
                TextAnim.BLUR -> { s *= 0.92f + 0.08f * e; alpha *= e * e }
                TextAnim.TYPEWRITER -> text = text.take((text.length * p).toInt().coerceAtLeast(if (p > 0f) 1 else 0))
                TextAnim.BEND -> { b += (1f - e) * (if (b >= 0f) 1f else -1f); alpha *= ease01(p * 2f) }
            }
        }
        applyAnim(enter, inP, leaving = false)
        applyAnim(exit, outP, leaving = true)
        if (alpha <= 0.003f || text.isEmpty()) return null
        return style.copy(
            text = text, x = x, y = y, sizeRel = style.sizeRel * s, rotation = rot,
            opacity = style.opacity * alpha, letterSpacing = spacing.at(timeMs),
            curve = if (kotlin.math.abs(b) < 0.01f) null else bendCurve(b.coerceIn(-1.5f, 1.5f)),
            perspective = if (kotlin.math.abs(b) < 0.01f) style.perspective else null, // curve and perspective are exclusive
        )
    }

    companion object {
        /** The photo editor's "Arch" shape scaled by [b]: positive arches up, negative smiles. */
        fun bendCurve(b: Float) = listOf(-0.5f, 0.12f * b, -0.2f, -0.3f * b, 0.2f, -0.3f * b, 0.5f, 0.12f * b)
    }
}

/** Background music for the whole video. */
/** How much background hiss and hum is taken out of a voice-over. */
enum class NoiseReduction(val label: String, val strength: Float) {
    OFF("Off", 0f), LIGHT("Light", 1.2f), MEDIUM("Medium", 2f), STRONG("Strong", 2.8f)
}

/** A recorded voice-over: a mono WAV in the app's files, placed at [startMs] on the timeline. */
data class VoiceOver(
    val id: Long,
    val path: String,
    val startMs: Long,
    val durationMs: Long,
    val volume: Float = 1f,
    val noise: NoiseReduction = NoiseReduction.MEDIUM,
) {
    val endMs get() = startMs + durationMs
}

data class VideoMusic(val uri: Uri?, val builtIn: com.hinterlay.app.audio.Music.Track?, val name: String, val volume: Float = 0.8f)

data class VideoProject(
    val clips: List<VideoClip> = emptyList(),
    val texts: List<VideoText> = emptyList(),
    val ratio: VideoRatio = VideoRatio.Story,
    val music: VideoMusic? = null,
    /** Fills the frame (crop) or shows the whole clip with blurred bars. */
    val fill: Boolean = true,
    val voices: List<VoiceOver> = emptyList(),
    /** Music gets quieter while a voice-over speaks. */
    val duckMusic: Boolean = true,
) {
    val durationMs: Long get() = clips.sumOf { it.playedMs }

    /** Where each clip starts on the timeline. */
    fun clipStarts(): LongArray { val out = LongArray(clips.size); var t = 0L; clips.forEachIndexed { i, c -> out[i] = t; t += c.playedMs }; return out }

    /** The clip index and time inside it at timeline time [timeMs]. */
    fun clipAt(timeMs: Long): Pair<Int, Long>? {
        if (clips.isEmpty()) return null
        var t = 0L
        clips.forEachIndexed { i, c ->
            if (timeMs < t + c.playedMs || i == clips.lastIndex) return i to (timeMs - t).coerceIn(0, c.playedMs - 1)
            t += c.playedMs
        }
        return null
    }

    /**
     * Where the subject cut-out is actually needed: for each clip file, the source-time ranges (ms inside the
     * file) during which some text or picture sits behind the subject, widened by [padMs]. Everything else
     * never needs a cut-out, so it is never worked out (on import, in preview or on export).
     */
    fun cutoutNeeds(padMs: Long = 250): Map<Uri, List<LongRange>> {
        val behind = texts.filter { it.style.behindSubject }.map { it.startMs to it.endMs }
        if (behind.isEmpty() || clips.isEmpty()) return emptyMap()
        val out = HashMap<Uri, MutableList<LongRange>>()
        val starts = clipStarts()
        clips.forEachIndexed { i, c ->
            val s = starts[i]; val e = s + c.playedMs
            behind.forEach { (ts, te) ->
                val a = maxOf(s, ts - padMs); val b = minOf(e, te + padMs)
                if (a < b) {
                    val x = c.sourceTimeMs(a - s); val y = c.sourceTimeMs(b - s)
                    out.getOrPut(c.uri) { mutableListOf() } += minOf(x, y)..maxOf(x, y)
                }
                // The first half of a transition into this clip shows the previous clip's last frame.
                if (i > 0 && c.transition != Transition.NONE && ts < s + c.transitionMs + padMs && te > s - padMs) {
                    val p = clips[i - 1]; val l = p.lastSourceMs
                    out.getOrPut(p.uri) { mutableListOf() } += (l - padMs).coerceAtLeast(0)..l
                }
            }
        }
        return out
    }
}

const val MIN_CLIP_MS = 300L

object VideoProbe {
    /** Length of a video in ms (0 if unreadable). */
    fun duration(context: Context, uri: Uri): Long = runCatching {
        MediaMetadataRetriever().use { r ->
            r.setDataSource(context, uri)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() ?: 0L
        }
    }.getOrDefault(0L)

    /** A small frame for the timeline strip. */
    fun thumb(context: Context, uri: Uri, atMs: Long = 0, size: Int = 160): android.graphics.Bitmap? = runCatching {
        MediaMetadataRetriever().use { r ->
            r.setDataSource(context, uri)
            r.getScaledFrameAtTime(atMs * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, size, size)
        }
    }.getOrNull()
}
