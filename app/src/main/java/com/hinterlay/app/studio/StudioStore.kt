package com.hinterlay.app.studio

import android.content.Context
import android.graphics.Bitmap
import java.io.File

/**
 * Studio documents on the phone: `filesDir/studio/<docId>.json`, a thumbnail per frame in
 * `filesDir/studio/thumbs/<docId>_<frameId>.png`, pictures in `filesDir/studio/media/`.
 * Writes go to a temp file first and are renamed into place, so a crash never leaves half a document.
 */
object StudioStore {

    private fun dir(c: Context) = File(c.filesDir, "studio").apply { mkdirs() }
    private fun thumbs(c: Context) = File(dir(c), "thumbs").apply { mkdirs() }
    const val MEDIA = "studio/media"

    fun newDoc(): StudioDoc {
        val p = FramePreset.Portrait
        return StudioDoc(
            id = "d" + System.currentTimeMillis().toString(36),
            frames = listOf(Frame(id = 1, name = "Design 1", w = p.w, h = p.h)),
            nextId = 100,
        )
    }

    fun save(c: Context, d: StudioDoc) = runCatching {
        val f = File(dir(c), "${d.id}.json")
        val tmp = File(dir(c), "${d.id}.json.tmp")
        tmp.writeText(StudioJson.write(d))
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        c.getSharedPreferences("studio", Context.MODE_PRIVATE).edit().putString("last", d.id).apply()
    }.isSuccess

    fun load(c: Context, id: String): StudioDoc? =
        runCatching { StudioJson.read(File(dir(c), "$id.json").readText()) }.getOrNull()

    /** The document the user worked on last, if it still exists. */
    fun last(c: Context): StudioDoc? =
        c.getSharedPreferences("studio", Context.MODE_PRIVATE).getString("last", null)?.let { load(c, it) }

    /** Every saved document, newest first. */
    fun all(c: Context): List<StudioDoc> =
        dir(c).listFiles { f -> f.name.endsWith(".json") }.orEmpty()
            .mapNotNull { runCatching { StudioJson.read(it.readText()) }.getOrNull() }
            .sortedByDescending { it.updatedAt }

    fun thumbFile(c: Context, docId: String, frameId: Long) = File(thumbs(c), "${docId}_$frameId.png")

    fun saveThumb(c: Context, docId: String, frameId: Long, b: Bitmap) = runCatching {
        val f = thumbFile(c, docId, frameId)
        val tmp = File(f.path + ".tmp")
        tmp.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
    }
}
