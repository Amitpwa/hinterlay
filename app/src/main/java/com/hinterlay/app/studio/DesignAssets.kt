package com.hinterlay.app.studio

import android.content.Context
import android.graphics.Bitmap
import java.io.File
import kotlin.math.max

/**
 * The user's Studio designs as pictures for the photo and video editors. Every frame with something on it is
 * one design; using one renders it once to a PNG (see-through where the frame has no background), which the
 * editors then add like any other picture.
 */
object DesignAssets {

    data class Item(val docId: String, val frameId: Long, val name: String, val w: Int, val h: Int, val thumb: File) {
        /** Saved on a video item so it knows which design it came from ("docId/frameId"). */
        val ref get() = "$docId/$frameId"
    }

    /** Every frame that has something on it, newest document first. */
    fun list(c: Context): List<Item> = StudioStore.all(c).flatMap { d ->
        d.frames.filter { it.nodes.isNotEmpty() }.map { f -> Item(d.id, f.id, f.name, f.w, f.h, StudioStore.thumbFile(c, d.id, f.id)) }
    }

    /** Renders the design (long side at most [maxSide]) into a PNG in the cache, or null if it is gone. */
    fun snapshot(c: Context, docId: String, frameId: Long, maxSide: Int = 1600): File? = runCatching {
        val f = StudioStore.load(c, docId)?.frames?.firstOrNull { it.id == frameId } ?: return null
        val bmp = StudioRender.renderFrame(f, minOf(1f, maxSide.toFloat() / max(f.w, f.h)))
        val out = File(File(c.cacheDir, "designs").apply { mkdirs() }, "${docId}_${frameId}_${System.currentTimeMillis()}.png")
        out.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        out
    }.getOrNull()
}
