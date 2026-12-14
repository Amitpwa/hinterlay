package com.hinterlay.app.video

import android.content.Context
import android.net.Uri
import com.hinterlay.app.audio.Music
import com.hinterlay.app.data.HistoryStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Keeps the video in progress on the phone (filesDir/video/current.json) so closing the app never loses
 * work. Clips are referenced by their content Uri; the editor takes a persistable read permission when
 * they are picked.
 */
object VideoStore {
    private fun file(context: Context) = File(File(context.filesDir, "video").apply { mkdirs() }, "current.json")

    fun save(context: Context, p: VideoProject) = runCatching {
        val o = JSONObject()
            .put("v", 1).put("ratio", p.ratio.name).put("fill", p.fill)
            .put("clips", JSONArray(p.clips.map { c ->
                JSONObject().put("id", c.id).put("uri", c.uri.toString()).put("sourceMs", c.sourceMs).put("trimStartMs", c.trimStartMs)
                    .put("trimEndMs", c.trimEndMs).put("speed", c.speed.toDouble()).put("volume", c.volume.toDouble())
                    .put("transition", c.transition.name).put("transitionMs", c.transitionMs)
            }))
            .put("texts", JSONArray(p.texts.map { t ->
                JSONObject().put("id", t.id).put("style", HistoryStore.layersToJson(listOf(t.style)).getJSONObject(0))
                    .put("startMs", t.startMs).put("endMs", t.endMs)
                    .put("position", posJson(t.position)).put("scale", animJson(t.scale)).put("rotation", animJson(t.rotation))
                    .put("opacity", animJson(t.opacity)).put("bend", animJson(t.bend)).put("spacing", animJson(t.spacing))
                    .put("enter", t.enter.name).put("exit", t.exit.name).put("enterMs", t.enterMs).put("exitMs", t.exitMs)
            }))
        p.music?.let { m -> o.put("music", JSONObject().put("uri", m.uri?.toString() ?: JSONObject.NULL).put("builtIn", m.builtIn?.name ?: JSONObject.NULL).put("name", m.name).put("volume", m.volume.toDouble())) }
        file(context).writeText(o.toString())
    }

    fun load(context: Context): VideoProject? = runCatching {
        val f = file(context).takeIf { it.exists() } ?: return null
        val o = JSONObject(f.readText())
        val clips = o.getJSONArray("clips").let { a -> List(a.length()) { i ->
            val c = a.getJSONObject(i)
            VideoClip(
                id = c.getLong("id"), uri = Uri.parse(c.getString("uri")), sourceMs = c.getLong("sourceMs"),
                trimStartMs = c.getLong("trimStartMs"), trimEndMs = c.getLong("trimEndMs"), speed = c.getDouble("speed").toFloat(),
                volume = c.getDouble("volume").toFloat(), transition = enumOr(c.optString("transition"), Transition.NONE), transitionMs = c.optLong("transitionMs", 500),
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
            )
        } }
        val music = o.optJSONObject("music")?.let { m ->
            VideoMusic(
                uri = m.optString("uri").takeIf { it.isNotEmpty() && it != "null" }?.let(Uri::parse),
                builtIn = m.optString("builtIn").takeIf { it.isNotEmpty() && it != "null" }?.let { runCatching { Music.Track.valueOf(it) }.getOrNull() },
                name = m.optString("name"), volume = m.optDouble("volume", 0.8).toFloat(),
            )
        }
        VideoProject(clips, texts, enumOr(o.optString("ratio"), VideoRatio.Story), music, o.optBoolean("fill", true))
    }.getOrNull()

    fun clear(context: Context) { file(context).delete() }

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
