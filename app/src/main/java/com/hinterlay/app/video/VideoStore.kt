package com.hinterlay.app.video

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.hinterlay.app.audio.Music
import com.hinterlay.app.data.HistoryStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.max
import kotlin.math.min

/** A video that hasn't been exported yet. [thumb] is the last preview picture (may be missing). */
class VideoDraft(val id: String, val file: File, val updatedAt: Long, val durationMs: Long, val clipCount: Int) {
    val thumb: File get() = File(file.parentFile, "$id.jpg")
}

/** An exported video kept in Library: the MP4, its cover, and the project it was made from (for "Edit again"). */
class SavedVideo(val id: String, val dir: File, val createdAt: Long, val durationMs: Long) {
    val video: File get() = File(dir, "video.mp4")
    val thumb: File get() = File(dir, "thumb.jpg")
    val project: File get() = File(dir, "project.json")
}

/**
 * Videos on this phone. Every video being made is a draft (filesDir/video/drafts/<id>.json + <id>.jpg) so
 * closing the app never loses work and several can be in progress; an export moves it to Library
 * (filesDir/video/library/<id>/). Clips are referenced by their content Uri; the editor takes a
 * persistable read permission when they are picked.
 */
object VideoStore {
    private fun root(context: Context) = File(context.filesDir, "video").apply { mkdirs() }
    private fun draftsDir(context: Context) = File(root(context), "drafts").apply { mkdirs() }
    private fun libraryDir(context: Context) = File(root(context), "library").apply { mkdirs() }
    private fun draftFile(context: Context, id: String) = File(draftsDir(context), "$id.json")

    fun newId(): String = System.currentTimeMillis().toString()

    /** Saves a draft. A draft with no clips is not worth keeping, so it is removed instead. */
    fun save(context: Context, id: String, p: VideoProject) = runCatching {
        migrate(context)
        if (p.clips.isEmpty()) { deleteDraft(context, id); return@runCatching }
        writeSafely(draftFile(context, id), toJson(p).toString())
    }

    fun load(context: Context, id: String): VideoProject? { migrate(context); return read(draftFile(context, id)) }

    /** Drafts, most recently edited first. */
    fun drafts(context: Context): List<VideoDraft> {
        migrate(context)
        return draftsDir(context).listFiles { f -> f.name.endsWith(".json") }.orEmpty().mapNotNull { f ->
            val p = read(f) ?: run {
                // Unreadable (an empty file left by a crash before saves were made safe): nothing to keep.
                if (f.length() == 0L) { f.delete(); File(f.parentFile, f.nameWithoutExtension + ".jpg").delete() }
                return@mapNotNull null
            }
            VideoDraft(f.nameWithoutExtension, f, f.lastModified(), p.durationMs, p.clips.size).also { d ->
                // No cover yet (an older draft, or the editor was closed before one was taken): the first clip's frame.
                if (d.thumb.length() == 0L) p.clips.firstOrNull()?.let { c -> clipThumb(context, c.uri, c.trimStartMs, d.thumb) }
            }
        }.sortedByDescending { it.updatedAt }
    }

    fun deleteDraft(context: Context, id: String) {
        draftFile(context, id).delete(); File(draftsDir(context), "$id.jpg").delete()
    }

    /** The preview picture shown on the draft's card in Library. */
    fun saveThumb(context: Context, id: String, picture: Bitmap) = runCatching {
        val s = 360f / max(picture.width, picture.height)
        val small = Bitmap.createScaledBitmap(picture, (picture.width * s).toInt().coerceAtLeast(1), (picture.height * s).toInt().coerceAtLeast(1), true)
        val tmp = File(draftsDir(context), "$id.jpg.tmp")
        tmp.outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 80, it) }
        tmp.renameTo(File(draftsDir(context), "$id.jpg"))
        if (small !== picture) small.recycle()
    }

    /**
     * After an export: the MP4 [mp4] (moved, not copied) and the project go to Library, with a cover taken
     * from the video, and the draft [draftId] is removed.
     */
    fun addToLibrary(context: Context, draftId: String, p: VideoProject, mp4: File): SavedVideo? = runCatching {
        val id = newId()
        val dir = File(libraryDir(context), id).apply { mkdirs() }
        val video = File(dir, "video.mp4")
        if (!mp4.renameTo(video)) { mp4.copyTo(video, overwrite = true); mp4.delete() }
        File(dir, "project.json").writeText(toJson(p).toString())
        MediaMetadataRetriever().let { r ->
            try {
                r.setDataSource(video.path)
                // With a cover, the first frame is the cover; else a moment a little in.
                (if (p.hasCover) r.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 360, 640)
                else r.getScaledFrameAtTime(min(1_000_000L, p.durationMs * 500L), MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 360, 640))
                    ?.let { b -> File(dir, "thumb.jpg").outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 82, it) }; b.recycle() }
            } finally { runCatching { r.release() } }
        }
        File(dir, "meta.json").writeText(JSONObject().put("createdAt", System.currentTimeMillis()).put("durationMs", p.durationMs).toString())
        deleteDraft(context, draftId)
        library(context).first { it.id == id }
    }.onFailure { android.util.Log.w("VideoStore", "library add failed: ${it.message}") }.getOrNull()

    /** Exported videos, newest first. */
    fun library(context: Context): List<SavedVideo> = libraryDir(context).listFiles().orEmpty().mapNotNull { dir ->
        if (!File(dir, "video.mp4").exists()) return@mapNotNull null
        val meta = runCatching { JSONObject(File(dir, "meta.json").readText()) }.getOrNull()
        SavedVideo(dir.name, dir, meta?.optLong("createdAt") ?: dir.lastModified(), meta?.optLong("durationMs") ?: 0L)
    }.sortedByDescending { it.createdAt }

    fun deleteSaved(v: SavedVideo) { v.dir.deleteRecursively() }

    /** "Edit again": the exported video's project becomes a new draft. Returns its id. */
    fun draftFrom(context: Context, v: SavedVideo): String? {
        val p = read(v.project) ?: return null
        val id = newId()
        writeSafely(draftFile(context, id), toJson(p).toString())
        v.thumb.takeIf { it.exists() }?.copyTo(File(draftsDir(context), "$id.jpg"), overwrite = true)
        return id
    }

    /**
     * Writes a whole file or nothing: the text goes to a temporary file that then replaces [f], so a phone that
     * dies mid-save keeps the previous version instead of an empty draft.
     */
    private fun writeSafely(f: File, text: String) {
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
    }

    private fun clipThumb(context: Context, uri: Uri, atMs: Long, out: File) = runCatching {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(context, uri)
            r.getScaledFrameAtTime(atMs * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 360, 640)?.let { b ->
                out.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 80, it) }; b.recycle()
            }
        } finally { runCatching { r.release() } }
        out.setLastModified(System.currentTimeMillis())
    }

    /** Before drafts, there was one video in progress (video/current.json): it becomes the first draft. */
    private fun migrate(context: Context) {
        val old = File(root(context), "current.json")
        if (!old.exists()) return
        val dest = draftFile(context, old.lastModified().toString())
        if (read(old)?.clips?.isNotEmpty() == true && !dest.exists()) old.copyTo(dest).setLastModified(old.lastModified())
        old.delete()
    }

    private fun toJson(p: VideoProject): JSONObject {
        val o = JSONObject()
            .put("v", 1).put("ratio", p.ratio.name).put("fill", p.fill)
            .put("clips", JSONArray(p.clips.map { c ->
                JSONObject().put("id", c.id).put("uri", c.uri.toString()).put("sourceMs", c.sourceMs).put("trimStartMs", c.trimStartMs)
                    .put("trimEndMs", c.trimEndMs).put("speed", c.speed.toDouble()).put("volume", c.volume.toDouble())
                    .put("transition", c.transition.name).put("transitionMs", c.transitionMs).put("reversed", c.reversed)
                    .put("photo", c.photo).put("motion", c.motion.name).put("clean", c.clean.name).put("boost", c.boost).put("audioDetached", c.audioDetached)
                    .put("adjust", c.adjust.let { a -> JSONObject().put("look", a.look.name).put("brightness", a.brightness.toDouble())
                        .put("contrast", a.contrast.toDouble()).put("saturation", a.saturation.toDouble()).put("warmth", a.warmth.toDouble())
                        .put("vignette", a.vignette.toDouble()) })
            }))
            .put("texts", JSONArray(p.texts.map { t ->
                JSONObject().put("id", t.id).put("style", HistoryStore.layersToJson(listOf(t.style)).getJSONObject(0))
                    .put("startMs", t.startMs).put("endMs", t.endMs)
                    .put("position", posJson(t.position)).put("scale", animJson(t.scale)).put("rotation", animJson(t.rotation))
                    .put("opacity", animJson(t.opacity)).put("bend", animJson(t.bend)).put("spacing", animJson(t.spacing))
                    .put("enter", t.enter.name).put("exit", t.exit.name).put("enterMs", t.enterMs).put("exitMs", t.exitMs)
                    .put("image", t.image ?: JSONObject.NULL).put("imageAspect", t.imageAspect.toDouble())
                    .put("blend", t.blend.name).put("sceneBlend", t.sceneBlend.toDouble())
                    .put("design", t.design ?: JSONObject.NULL).put("spin", t.spin.toDouble())
            }))
            .put("voices", JSONArray(p.voices.map { v ->
                JSONObject().put("id", v.id).put("path", v.path).put("startMs", v.startMs).put("durationMs", v.durationMs)
                    .put("volume", v.volume.toDouble()).put("noise", v.noise.name).put("boost", v.boost)
                    .put("offsetMs", v.offsetMs).put("source", v.source?.toString() ?: JSONObject.NULL).put("speed", v.speed.toDouble())
                    .put("fromClip", v.fromClip ?: JSONObject.NULL).put("pristine", v.pristine)
            }))
            .put("duckMusic", p.duckMusic)
            .put("coverMs", p.coverMs ?: JSONObject.NULL).put("coverImage", p.coverImage ?: JSONObject.NULL)
            .put("fx", JSONArray(p.fx.map { f -> JSONObject().put("id", f.id).put("kind", f.kind.name).put("startMs", f.startMs).put("endMs", f.endMs).put("strength", f.strength.toDouble()) }))
        p.music?.let { m -> o.put("music", JSONObject().put("uri", m.uri?.toString() ?: JSONObject.NULL).put("builtIn", m.builtIn?.name ?: JSONObject.NULL).put("name", m.name).put("volume", m.volume.toDouble())) }
        return o
    }

    private fun read(f: File): VideoProject? = runCatching {
        if (!f.exists()) return null
        val o = JSONObject(f.readText())
        val clips = o.getJSONArray("clips").let { a -> List(a.length()) { i ->
            val c = a.getJSONObject(i)
            VideoClip(
                id = c.getLong("id"), uri = Uri.parse(c.getString("uri")), sourceMs = c.getLong("sourceMs"),
                trimStartMs = c.getLong("trimStartMs"), trimEndMs = c.getLong("trimEndMs"), speed = c.getDouble("speed").toFloat(),
                volume = c.getDouble("volume").toFloat(), transition = enumOr(c.optString("transition"), Transition.NONE), transitionMs = c.optLong("transitionMs", 500),
                reversed = c.optBoolean("reversed", false),
                photo = c.optBoolean("photo", false), motion = enumOr(c.optString("motion"), PhotoMotion.ZOOM_IN),
                clean = enumOr(c.optString("clean"), NoiseReduction.OFF), boost = c.optBoolean("boost", false), audioDetached = c.optBoolean("audioDetached", false),
                adjust = c.optJSONObject("adjust")?.let { a -> com.hinterlay.app.render.PhotoAdjust(
                    look = enumOr(a.optString("look"), com.hinterlay.app.render.Look.NORMAL),
                    brightness = a.optDouble("brightness", 0.0).toFloat(), contrast = a.optDouble("contrast", 0.0).toFloat(),
                    saturation = a.optDouble("saturation", 0.0).toFloat(), warmth = a.optDouble("warmth", 0.0).toFloat(),
                    vignette = a.optDouble("vignette", 0.0).toFloat(),
                ) } ?: com.hinterlay.app.render.PhotoAdjust(),
            )
        } }
        val texts = o.getJSONArray("texts").let { a -> List(a.length()) { i ->
            val t = a.getJSONObject(i)
            val id = t.getLong("id")
            VideoText(
                id = id, style = HistoryStore.layerFromJson(t.getJSONObject("style"), id), startMs = t.getLong("startMs"), endMs = t.getLong("endMs"),
                position = posFrom(t.getJSONObject("position")), scale = animFrom(t.getJSONObject("scale")), rotation = animFrom(t.getJSONObject("rotation")),
                opacity = animFrom(t.getJSONObject("opacity")), bend = animFrom(t.getJSONObject("bend")), spacing = animFrom(t.getJSONObject("spacing")),
                enter = enumOr(t.optString("enter"), TextAnim.FADE), exit = enumOr(t.optString("exit"), TextAnim.FADE),
                enterMs = t.optLong("enterMs", 450), exitMs = t.optLong("exitMs", 350),
                image = t.optString("image").takeIf { it.isNotEmpty() && it != "null" }, imageAspect = t.optDouble("imageAspect", 1.0).toFloat(),
                blend = enumOr(t.optString("blend"), TextBlend.NORMAL), sceneBlend = t.optDouble("sceneBlend", 0.0).toFloat(),
                design = t.optString("design").takeIf { it.isNotEmpty() && it != "null" },
                spin = t.optDouble("spin", 90.0).toFloat(),
            )
        } }
        val music = o.optJSONObject("music")?.let { m ->
            VideoMusic(
                uri = m.optString("uri").takeIf { it.isNotEmpty() && it != "null" }?.let(Uri::parse),
                builtIn = m.optString("builtIn").takeIf { it.isNotEmpty() && it != "null" }?.let { runCatching { Music.Track.valueOf(it) }.getOrNull() },
                name = m.optString("name"), volume = m.optDouble("volume", 0.8).toFloat(),
            )
        }
        val voices = o.optJSONArray("voices")?.let { a -> List(a.length()) { i ->
            val v = a.getJSONObject(i)
            VoiceOver(v.getLong("id"), v.getString("path"), v.getLong("startMs"), v.getLong("durationMs"),
                v.optDouble("volume", 1.0).toFloat(), enumOr(v.optString("noise"), NoiseReduction.MEDIUM), v.optBoolean("boost", true),
                v.optLong("offsetMs", 0), v.optString("source").takeIf { it.isNotEmpty() && it != "null" }?.let { android.net.Uri.parse(it) },
                v.optDouble("speed", 1.0).toFloat(), if (v.isNull("fromClip") || !v.has("fromClip")) null else v.getLong("fromClip"), v.optBoolean("pristine", false))
        } }.orEmpty().filter { it.source != null || File(it.path).exists() }
        VideoProject(clips, texts, enumOr(o.optString("ratio"), VideoRatio.Story), music, o.optBoolean("fill", true), voices, o.optBoolean("duckMusic", true),
            coverMs = if (o.has("coverMs") && !o.isNull("coverMs")) o.getLong("coverMs") else null,
            coverImage = o.optString("coverImage").takeIf { it.isNotEmpty() && it != "null" && File(it).exists() },
            fx = o.optJSONArray("fx")?.let { a -> List(a.length()) { i -> a.getJSONObject(i) }.mapNotNull { f ->
                runCatching { VideoFx(f.getLong("id"), FxKind.valueOf(f.getString("kind")), f.getLong("startMs"), f.getLong("endMs"), f.optDouble("strength", 0.7).toFloat()) }.getOrNull()
            } }.orEmpty())
    }.getOrNull()

    private fun animJson(a: Animated) = JSONObject().put("base", a.base.toDouble())
        .put("keys", JSONArray(a.keys.map { JSONObject().put("t", it.timeMs).put("v", it.value.toDouble()).put("e", it.easing.name) }))

    private fun animFrom(o: JSONObject) = Animated(o.getDouble("base").toFloat(), o.getJSONArray("keys").let { a ->
        List(a.length()) { i -> a.getJSONObject(i).let { k -> Key(k.getLong("t"), k.getDouble("v").toFloat(), enumOr(k.optString("e"), Easing.EASE_IN_OUT)) } }
    })

    private fun posJson(p: AnimatedPos) = JSONObject().put("x", p.baseX.toDouble()).put("y", p.baseY.toDouble()).put("path", p.path.name)
        .put("keys", JSONArray(p.keys.map { JSONObject().put("t", it.timeMs).put("x", it.x.toDouble()).put("y", it.y.toDouble()).put("e", it.easing.name) }))

    private fun posFrom(o: JSONObject) = AnimatedPos(o.getDouble("x").toFloat(), o.getDouble("y").toFloat(), o.getJSONArray("keys").let { a ->
        List(a.length()) { i -> a.getJSONObject(i).let { k -> PosKey(k.getLong("t"), k.getDouble("x").toFloat(), k.getDouble("y").toFloat(), enumOr(k.optString("e"), Easing.EASE_IN_OUT)) } }
    }, enumOr(o.optString("path"), PathShape.CURVED))

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E = runCatching { enumValueOf<E>(name ?: "") }.getOrDefault(default)
}
