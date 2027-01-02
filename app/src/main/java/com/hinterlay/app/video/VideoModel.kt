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

/**
 * How text or a picture mixes with the video under it, like a layer's blend mode in a photo app. NORMAL simply covers
 * it; the others mix colours (Multiply darkens like ink printed on the surface, Screen lightens like a projection...).
 */
enum class TextBlend(val label: String, val mode: android.graphics.BlendMode) {
    NORMAL("Normal", android.graphics.BlendMode.SRC_OVER),
    MULTIPLY("Multiply", android.graphics.BlendMode.MULTIPLY),
    SCREEN("Screen", android.graphics.BlendMode.SCREEN),
    OVERLAY("Overlay", android.graphics.BlendMode.OVERLAY),
    SOFT_LIGHT("Soft light", android.graphics.BlendMode.SOFT_LIGHT),
    HARD_LIGHT("Hard light", android.graphics.BlendMode.HARD_LIGHT),
    DARKEN("Darken", android.graphics.BlendMode.DARKEN),
    LIGHTEN("Lighten", android.graphics.BlendMode.LIGHTEN),
    COLOR_BURN("Burn", android.graphics.BlendMode.COLOR_BURN),
    COLOR_DODGE("Dodge", android.graphics.BlendMode.COLOR_DODGE),
    DIFFERENCE("Difference", android.graphics.BlendMode.DIFFERENCE),
    LUMINOSITY("Luminosity", android.graphics.BlendMode.LUMINOSITY),
}

/** Slow movement over a photo clip (the "Ken Burns" look), so a still picture doesn't feel frozen in a video. */
enum class PhotoMotion(val label: String) {
    NONE("Still"), ZOOM_IN("Zoom in"), ZOOM_OUT("Zoom out"), PAN_LEFT("Pan left"), PAN_RIGHT("Pan right")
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
    /**
     * A photo shown for a while instead of a video. Its length on the timeline is its trim (trimEndMs - trimStartMs,
     * [sourceMs] = the longest it can be stretched to); every moment shows the same picture, at source time 0.
     */
    val photo: Boolean = false,
    /** Photos only: the slow zoom or pan over the picture. */
    val motion: PhotoMotion = PhotoMotion.ZOOM_IN,
    /** Noise taken out of this clip's own sound (people talking in it). */
    val clean: NoiseReduction = NoiseReduction.OFF,
    /** Speech boost on this clip's own sound. */
    val boost: Boolean = false,
    /** The sound was taken off into its own item in the voice lane ("Detach audio"); the clip itself is silent. */
    val audioDetached: Boolean = false,
) {
    /** Whether this clip adds its own sound to the mix. */
    val playsSound: Boolean get() = volume > 0.01f && !photo && !audioDetached

    /** How long the clip lasts on the timeline. */
    val playedMs: Long get() = ((trimEndMs - trimStartMs) / speed).toLong().coerceAtLeast(MIN_CLIP_MS)

    /** Source time (inside the file) for a time [localMs] since this clip started on the timeline. */
    fun sourceTimeMs(localMs: Long): Long =
        if (photo) 0L
        else if (reversed) (trimEndMs - 1 - localMs * speed).toLong().coerceIn(trimStartMs, trimEndMs - 1)
        else (trimStartMs + localMs * speed).toLong().coerceIn(trimStartMs, trimEndMs)

    /** The source time of the clip's last shown frame (what a transition fades out of). */
    val lastSourceMs: Long get() = if (photo) 0L else if (reversed) trimStartMs else trimEndMs - 1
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
    /** How it mixes with the video under it. */
    val blend: TextBlend = TextBlend.NORMAL,
    /**
     * 0..1: lays the video's own texture and light over the letters (a grey copy of the picture under them, overlaid),
     * so the words look painted on the wall or printed on the shirt rather than stuck on top.
     */
    val sceneBlend: Float = 0f,
    /** The Studio design this picture was made from ("docId/frameId"), or null. It shows in the Designs lane. */
    val design: String? = null,
    /** How fast a ring of words ([TextLayer.wrap]) turns, degrees a second; positive = the near side moves left. */
    val spin: Float = 90f,
) {
    val isImage get() = image != null
    val isDesign get() = image != null && design != null
    /** Needs the picture under it to be drawn (blend modes and scene blend), so it can't go the GPU export way. */
    val mixesWithVideo get() = blend != TextBlend.NORMAL || sceneBlend > 0.01f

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
            curve = if (kotlin.math.abs(b) < 0.01f || style.isRing) null else bendCurve(b.coerceIn(-1.5f, 1.5f)),
            wrap = style.wrap?.let { it - spin * (timeMs - startMs) / 1000f },
            perspective = if (kotlin.math.abs(b) < 0.01f) style.perspective else null, // curve and perspective are exclusive
        )
    }

    /**
     * What this item draws at [timeMs], each part with where it goes: behind the subject (true) or in front. A ring of
     * words is two parts: its far half behind the person (when the item is behind) and its near half in front.
     */
    fun partsAt(timeMs: Long): List<Pair<TextLayer, Boolean>> {
        val l = layerAt(timeMs) ?: return emptyList()
        if (!l.isRing) return listOf(l to l.behindSubject)
        val far = l.copy(wrapSide = -1) to l.behindSubject
        return listOf(far, l.copy(wrapSide = 1) to false)
    }

    companion object {
        /** The photo editor's "Arch" shape scaled by [b]: positive arches up, negative smiles. */
        fun bendCurve(b: Float) = listOf(-0.5f, 0.12f * b, -0.2f, -0.3f * b, 0.2f, -0.3f * b, 0.5f, 0.12f * b)
    }
}

/** Background music for the whole video. */
/**
 * How hard background noise is taken out of speech ([com.hinterlay.app.audio.VoiceEnhance]): [ai] = how much of
 * the neural noise remover's result is used (1 = all), [passes] = times it runs, [wiener] = how hard the steady
 * noise that is left is pushed down (0 = off), [floorDb] = the lowest a noisy frequency goes, [gate] = how much
 * the pauses are quieted (0..1), [expandDb] = sounds this far below the main voice (background voices) are
 * pushed down (0 = off). Saved by name: the first four names come from the older version.
 */
enum class NoiseReduction(val label: String, val ai: Float, val passes: Int, val wiener: Float, val floorDb: Float, val gate: Float, val expandDb: Float) {
    OFF("Off", 0f, 0, 0f, 0f, 0f, 0f),
    LIGHT("Light", 0.7f, 1, 0.7f, -14f, 0f, 0f),
    MEDIUM("Smart", 1f, 1, 1.2f, -22f, 0.35f, 0f),
    STRONG("Strong", 1f, 1, 1.8f, -30f, 0.7f, 24f),
    STUDIO("Studio", 1f, 1, 2.4f, -40f, 1f, 12f),
}

/** A recorded voice-over: a mono WAV in the app's files, placed at [startMs] on the timeline. */
data class VoiceOver(
    val id: Long,
    val path: String,
    val startMs: Long,
    val durationMs: Long,
    val volume: Float = 1f,
    val noise: NoiseReduction = NoiseReduction.MEDIUM,
    /** Speech boost: voice EQ, de-esser, even level, compressor, limiter. */
    val boost: Boolean = true,
    /** Where in its source this item starts (a split voice-over starts partway into the take). */
    val offsetMs: Long = 0,
    /** A video's own sound taken off its clip ("Detach audio"); null = a voice WAV at [path]. */
    val source: android.net.Uri? = null,
    /** The detached clip's speed (its sound plays at the same speed, like the clip did). */
    val speed: Float = 1f,
    /** The clip this sound was detached from, for "Reattach audio". */
    val fromClip: Long? = null,
    /** A detached sound nobody has changed yet (moving, splitting, any setting clears it); only then can it be reattached. */
    val pristine: Boolean = false,
) {
    val endMs get() = startMs + durationMs
    val detached get() = source != null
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
    /**
     * The cover: the first frame of the exported video shows it, so galleries and apps use it as the thumbnail.
     * Either a moment of the video ([coverMs]) or a picture from the phone ([coverImage], a JPEG in app storage).
     */
    val coverMs: Long? = null,
    val coverImage: String? = null,
    /** Effects on their own lane. */
    val fx: List<VideoFx> = emptyList(),
) {
    /** The effects running at [t], each with the time since it began. */
    fun fxAt(t: Long): List<Pair<VideoFx, Long>> = fx.filter { it.isActive(t) }.map { it to (t - it.startMs) }
    /** Whether a subject effect (needs the cut-out) runs at [t]. */
    fun subjectFxAt(t: Long) = fx.any { it.kind.subject && it.isActive(t) }
    val hasCover: Boolean get() = coverMs != null || coverImage != null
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
        // Texts behind the subject and subject effects both need the cut-out.
        val behind = texts.filter { it.style.behindSubject }.map { it.startMs to it.endMs } +
            fx.filter { it.kind.subject }.map { it.startMs to it.endMs }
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

    /**
     * Makes room for [lengthMs] of new picture at timeline time [atMs] (a freeze frame): texts, pictures, effects
     * and voice-overs that start at or after it move later by [lengthMs], so they stay with the video they were on;
     * texts and effects running across [atMs] last [lengthMs] longer (their keys after [atMs] move with it).
     * Voice-overs running across it are left as they are: their sound keeps playing over the inserted part.
     * The clips themselves are not touched (the caller inserts the new clip).
     */
    fun withGap(atMs: Long, lengthMs: Long): VideoProject {
        fun Animated.later() = copy(keys = keys.map { if (it.timeMs >= atMs) it.copy(timeMs = it.timeMs + lengthMs) else it })
        fun AnimatedPos.later() = copy(keys = keys.map { if (it.timeMs >= atMs) it.copy(timeMs = it.timeMs + lengthMs) else it })
        return copy(
            texts = texts.map { t ->
                when {
                    t.startMs >= atMs -> t.shifted(lengthMs)
                    t.endMs > atMs -> t.copy(endMs = t.endMs + lengthMs, position = t.position.later(), scale = t.scale.later(),
                        rotation = t.rotation.later(), opacity = t.opacity.later(), bend = t.bend.later(), spacing = t.spacing.later())
                    else -> t
                }
            },
            fx = fx.map { f ->
                when {
                    f.startMs >= atMs -> f.copy(startMs = f.startMs + lengthMs, endMs = f.endMs + lengthMs)
                    f.endMs > atMs -> f.copy(endMs = f.endMs + lengthMs)
                    else -> f
                }
            },
            voices = voices.map { v -> if (v.startMs >= atMs) v.copy(startMs = v.startMs + lengthMs) else v },
            coverMs = coverMs?.let { if (it >= atMs) it + lengthMs else it },
        )
    }
}

const val MIN_CLIP_MS = 300L
/** A new freeze frame holds the picture this long. */
const val FREEZE_DEFAULT_MS = 2000L
/** A new photo clip lasts this long; it can be stretched up to [PHOTO_MAX_MS]. */
const val PHOTO_DEFAULT_MS = 3000L
const val PHOTO_MAX_MS = 60_000L

object VideoProbe {
    /** A still picture (by its type, or for app files by the name's ending) rather than a video. */
    fun isPhoto(context: Context, uri: Uri): Boolean {
        val type = runCatching { context.contentResolver.getType(uri) }.getOrNull()
        if (type != null) return type.startsWith("image/")
        val name = (uri.lastPathSegment ?: "").lowercase()
        return listOf(".png", ".jpg", ".jpeg", ".webp", ".heic", ".heif", ".gif", ".bmp").any { name.endsWith(it) }
    }

    /** A photo, upright (EXIF turn applied), its long side at most [maxDim]. */
    fun photo(context: Context, uri: Uri, maxDim: Int): android.graphics.Bitmap? = runCatching {
        val src = android.graphics.ImageDecoder.createSource(context.contentResolver, uri)
        android.graphics.ImageDecoder.decodeBitmap(src) { d, info, _ ->
            d.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
            val s = maxDim.toFloat() / maxOf(info.size.width, info.size.height)
            if (s < 1f) d.setTargetSize((info.size.width * s).toInt().coerceAtLeast(1), (info.size.height * s).toInt().coerceAtLeast(1))
        }
    }.getOrNull()

    /** Length of a video in ms (0 if unreadable). */
    fun duration(context: Context, uri: Uri): Long = runCatching {
        MediaMetadataRetriever().use { r ->
            r.setDataSource(context, uri)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() ?: 0L
        }
    }.getOrDefault(0L)

    /** A small frame for the timeline strip. */
    fun thumb(context: Context, uri: Uri, atMs: Long = 0, size: Int = 160): android.graphics.Bitmap? = if (isPhoto(context, uri)) photo(context, uri, size) else runCatching {
        MediaMetadataRetriever().use { r ->
            r.setDataSource(context, uri)
            r.getScaledFrameAtTime(atMs * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, size, size)
        }
    }.getOrNull()
}
