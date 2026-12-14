package com.hinterlay.app.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File

/**
 * Turns a picked photo (or one of the user's stickers) into a picture layer file: a PNG in the app's own files,
 * optionally cut out to just its subject so it looks like a sticker. Used by the photo and the video editor.
 */
object PictureImport {
    /** The saved PNG and its height / width, or null if the picture can't be read. Runs ML Kit when [cutOut]. */
    suspend fun prepare(context: Context, uri: Uri?, file: File?, cutOut: Boolean, folder: String): Pair<File, Float>? = runCatching {
        val src = when {
            file != null -> BitmapFactory.decodeFile(file.path)
            uri != null -> ImageLoader.decode(context, uri).let { b ->
                val k = 1600f / maxOf(b.width, b.height)
                if (k < 1f) Bitmap.createScaledBitmap(b, (b.width * k).toInt(), (b.height * k).toInt(), true) else b
            }
            else -> null
        } ?: return null
        val img = if (cutOut) {
            val d = SubjectDetector()
            try { trimTransparent(d.extract(src) {} ?: src) } finally { d.close() }
        } else src
        val out = File(File(context.filesDir, folder).apply { mkdirs() }, "${System.currentTimeMillis()}_${(0..9999).random()}.png")
        out.outputStream().use { img.compress(Bitmap.CompressFormat.PNG, 100, it) }
        out to img.height.toFloat() / img.width
    }.getOrNull()

    /** Crops a cut-out to its visible part, so the layer's box hugs the subject. */
    fun trimTransparent(b: Bitmap): Bitmap {
        val w = b.width; val h = b.height
        val px = IntArray(w * h); b.getPixels(px, 0, w, 0, 0, w, h)
        var l = w; var t = h; var r = -1; var btm = -1
        for (y in 0 until h) for (x in 0 until w) if ((px[y * w + x] ushr 24) > 16) {
            if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > btm) btm = y
        }
        if (r < l || btm < t) return b
        return Bitmap.createBitmap(b, l, t, r - l + 1, btm - t + 1)
    }
}
