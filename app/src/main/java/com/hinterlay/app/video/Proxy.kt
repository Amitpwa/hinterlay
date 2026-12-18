package com.hinterlay.app.video

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Preview proxies, like a desktop editor's proxy media: every clip is decoded once in the background into
 * small JPEG frames (30 fps, long side [FRAME_LONG]). The subject cut-out is worked out ([MASK_EVERY] frames
 * apart) ONLY where a text or picture sits behind the subject ([VideoProject.cutoutNeeds]); the rest of a video
 * never needs one. Playback reads a small JPEG and a stored cut-out instead of decoding the full video and
 * running segmentation live, and the export reuses the stored cut-outs (same size as its own), so the slow
 * part is done once.
 *
 * Files live in cacheDir/vproxy/<key>/: f00012.jpg frames, c00006.bin cut-outs, and a "frames.done" marker
 * once a clip's frames are complete, so a clip is prepared only once.
 */
class ProxyStore(context: Context) : Closeable {
    private val app = context.applicationContext
    private val root = File(app.cacheDir, "vproxy").apply { mkdirs() }

    /** Frames / masks ready from the start of each clip (contiguous), by clip key. */
    private val framesReady = ConcurrentHashMap<String, Int>()
    /** Which stored cut-outs exist, by clip key (built coarse to fine, so not contiguous). Guarded by itself. */
    private val masksHave = ConcurrentHashMap<String, java.util.BitSet>()

    private val _status = MutableStateFlow<Status?>(null)
    /** What is being prepared now, for the small badge on the preview. Null when everything is ready. */
    val status: StateFlow<Status?> = _status.asStateFlow()
    data class Status(val label: String, val progress: Float)

    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "proxy-build").apply { priority = Thread.MIN_PRIORITY } }
    private val prefetcher = Executors.newSingleThreadExecutor { r -> Thread(r, "proxy-read") }
    @Volatile private var wanted: List<Uri> = emptyList()
    /** Source-time ranges that need a cut-out, by clip file. */
    @Volatile private var needs: Map<Uri, List<LongRange>> = emptyMap()
    private val running = AtomicBoolean(false)
    @Volatile private var closed = false

    // Small caches of decoded proxies (shared by the render thread and the prefetcher).
    private val frameLru = object : LinkedHashMap<String, Bitmap>(32, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Bitmap>) = size > FRAME_CACHE
    }
    private val maskLru = object : LinkedHashMap<String, Bitmap>(16, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Bitmap>) = size > MASK_CACHE
    }

    fun key(uri: Uri): String = MessageDigest.getInstance("SHA-1").digest(uri.toString().toByteArray()).joinToString("") { "%02x".format(it) }.take(20)
    private fun dir(key: String) = File(root, key)
    private fun frameFile(key: String, i: Int) = File(dir(key), "f%05d.jpg".format(i))
    private fun maskFile(key: String, m: Int) = File(dir(key), "c%05d.bin".format(m))

    /** Proxy frame index for a time inside the source file. */
    private fun index(sourceMs: Long) = (sourceMs * FPS / 1000.0).roundToInt().coerceAtLeast(0)

    /**
     * Prepares the clips in [uris] in the background: frames for all of them, cut-outs only inside [cutouts]
     * (source-time ranges by clip). Call again whenever the clips or the texts behind the subject change; it is
     * cheap when nothing new is needed.
     */
    fun ensure(uris: List<Uri>, cutouts: Map<Uri, List<LongRange>>) {
        if (closed) return
        // Clips that need cut-outs get their frames first, so text behind the subject works soonest.
        wanted = uris.distinct().sortedBy { if (cutouts.containsKey(it)) 0 else 1 }
        needs = cutouts
        uris.forEach { loadMarkers(key(it)) }
        if (missingMasks().isEmpty() && wanted.all { File(dir(key(it)), "frames.done").exists() }) return
        if (running.compareAndSet(false, true)) worker.execute { try { buildAll() } finally { running.set(false); _status.value = null } }
    }

    private fun loadMarkers(key: String) {
        if (framesReady.containsKey(key)) return
        File(dir(key), "frames.done").takeIf { it.exists() }?.readText()?.trim()?.toIntOrNull()?.let { framesReady[key] = it }
        // Cut-outs are made piecemeal (only where needed), so find the ones already on disk. Older whole-clip
        // cut-outs (m*.bin, smaller) are dropped: the new ones are the export's size.
        dir(key).listFiles { f -> (f.name.startsWith("m") && f.name.endsWith(".bin")) || f.name == "masks.done" }?.forEach { it.delete() }
        val have = java.util.BitSet()
        dir(key).listFiles { f -> f.name.startsWith("c") && f.name.endsWith(".bin") }?.forEach { f -> f.name.substring(1, 6).toIntOrNull()?.let { have.set(it) } }
        masksHave[key] = have
    }

    /** Cut-out indices still to make, by clip (only clips whose frames are ready). */
    private fun missingMasks(): Map<Uri, List<Int>> {
        val out = HashMap<Uri, List<Int>>()
        needs.forEach { (uri, ranges) ->
            val key = key(uri)
            val n = framesReady[key] ?: return@forEach
            if (!File(dir(key), "frames.done").exists()) return@forEach
            val have = masksHave.getOrPut(key) { java.util.BitSet() }
            val count = (n + MASK_EVERY - 1) / MASK_EVERY
            val idx = java.util.TreeSet<Int>()
            ranges.forEach { r ->
                val a = (index(r.first) / MASK_EVERY).coerceIn(0, count - 1)
                val b = ((index(r.last) + MASK_EVERY - 1) / MASK_EVERY).coerceIn(0, count - 1)
                for (m in a..b) if (synchronized(have) { !have[m] }) idx += m
            }
            if (idx.isNotEmpty()) out[uri] = idx.toList()
        }
        return out
    }

    private fun buildAll() {
        // Frames for every clip first (smooth playback soon), then cut-outs only where something is behind the subject.
        var stuck = 0
        while (!closed) {
            val list = wanted
            val next = list.firstOrNull { !File(dir(key(it)), "frames.done").exists() }
            if (next != null) { buildFrames(next, list.indexOf(next), list.size); continue }
            val missing = missingMasks()
            if (missing.isEmpty()) break
            val total = missing.values.sumOf { it.size }
            val (uri, todo) = missing.entries.first()
            if (buildMasks(uri, todo, total) == 0 && ++stuck > 2) break // unreadable frames: don't spin
        }
    }

    private fun stillWanted(uri: Uri) = !closed && uri in wanted

    private fun buildFrames(uri: Uri, pos: Int, of: Int) {
        val key = key(uri)
        val d = dir(key).apply { mkdirs() }
        framesReady[key] = 0
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(app, uri)
            val durMs = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: return
            val srcCount = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toIntOrNull() ?: 0
            val w0 = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 1920
            val h0 = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 1080
            val n = max(1, ceil(durMs * FPS / 1000.0).toInt())
            // Big sources decode fewer frames per batch so a batch stays under ~32 MB.
            val batch = (32_000_000L / (w0.toLong() * h0 * 2)).toInt().coerceIn(1, 8)
            val params = MediaMetadataRetriever.BitmapParams().apply { preferredConfig = Bitmap.Config.RGB_565 }
            var held = -1 to emptyList<Bitmap>() // first source index of the decoded batch, its frames
            for (i in 0 until n) {
                if (!stillWanted(uri)) return
                val bmp: Bitmap? = if (srcCount > 0) {
                    val s = (i * srcCount.toDouble() / n).toInt().coerceIn(0, srcCount - 1)
                    if (s !in held.first until held.first + held.second.size) {
                        held.second.forEach { it.recycle() }
                        val got = runCatching { r.getFramesAtIndex(s, min(batch, srcCount - s), params) }.getOrNull() ?: emptyList()
                        held = s to got
                    }
                    held.second.getOrNull(s - held.first)
                } else null
                val frame = bmp ?: r.getScaledFrameAtTime(i * 1_000_000L / FPS, MediaMetadataRetriever.OPTION_CLOSEST, scaledW(w0, h0), scaledH(w0, h0))
                if (frame != null) {
                    val small = scaleTo(frame, FRAME_LONG)
                    frameFile(key, i).outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 82, it) }
                    if (small !== frame) small.recycle()
                    if (frame !== bmp) frame.recycle()
                } else if (i > 0) frameFile(key, i - 1).copyTo(frameFile(key, i), overwrite = true)
                framesReady[key] = i + 1
                if (i % 6 == 0) _status.value = Status(if (of > 1) "Preparing smooth preview ${pos + 1}/$of" else "Preparing smooth preview", (i + 1f) / n)
            }
            held.second.forEach { it.recycle() }
            File(d, "frames.done").writeText(n.toString())
        } catch (e: Exception) {
            Log.w("ProxyStore", "frames failed: ${e.message}")
        } finally { runCatching { r.release() } }
    }

    /** Makes the cut-outs [todo] of [uri] ([total] = all still missing, for the badge). Returns how many it made. */
    private fun buildMasks(uri: Uri, todo: List<Int>, total: Int): Int {
        val key = key(uri)
        val have = masksHave.getOrPut(key) { java.util.BitSet() }
        // Coarse to fine: every 4th cut-out first, then every 2nd, then the rest. After the first pass (a
        // quarter of the work) the whole range already has a cut-out near every frame, so playback can use
        // stored ones instead of running segmentation live.
        val order = todo.sortedBy { m -> if (m % 4 == 0) 0 else if (m % 2 == 0) 1 else 2 }
        var made = 0
        PeopleMask().use { seg ->
            for (m in order) {
                if (!stillWanted(uri)) return made
                if (synchronized(have) { have[m] }) continue
                // Stop when the text behind the subject was moved away from here (ensure() changed the needs).
                if (made % 8 == 7 && missingMasks()[uri]?.contains(m) != true) return made
                val f = BitmapFactory.decodeFile(frameFile(key, m * MASK_EVERY).path)
                val res = if (f != null) seg.alpha(f, MASK_LONG.toFloat()) else null
                f?.recycle()
                val tmp = File(dir(key), "c%05d.tmp".format(m))
                DataOutputStream(tmp.outputStream().buffered()).use { o ->
                    if (res == null) { o.writeInt(0); o.writeInt(0) } else { o.writeInt(res.first); o.writeInt(res.second); o.write(res.third) }
                }
                tmp.renameTo(maskFile(key, m)) // whole files only, so a half-written cut-out is never read
                synchronized(have) { have.set(m) }
                made++
                if (made % 3 == 0) _status.value = Status("Preparing text behind subject", made.toFloat() / total)
            }
        }
        return made
    }

    /**
     * The stored cut-out for [sourceMs] for the export: alpha bytes (width, height, one byte per pixel; 0x0 = nobody
     * found), or null when none was made within one frame of it. Any thread.
     */
    fun cut(uri: Uri, sourceMs: Long): Triple<Int, Int, ByteArray>? {
        val key = key(uri)
        val have = masksHave[key] ?: return null
        val m = (index(sourceMs) + MASK_EVERY / 2) / MASK_EVERY
        if (!synchronized(have) { have[m] }) return null
        return runCatching {
            DataInputStream(maskFile(key, m).inputStream().buffered()).use { i ->
                val w = i.readInt(); val h = i.readInt()
                Triple(w, h, ByteArray(w * h).also { i.readFully(it) })
            }
        }.getOrNull()
    }

    /** The proxy frame nearest [sourceMs], or null when that part isn't prepared yet. Fast; any thread. */
    fun frame(uri: Uri, sourceMs: Long): Bitmap? {
        val key = key(uri)
        val ready = framesReady[key] ?: return null
        if (ready <= 0) return null
        val want = index(sourceMs)
        // Past the end of a finished clip: its last frame. Past the prepared part of one in progress: not yet.
        if (want >= ready && !File(dir(key), "frames.done").exists()) return null
        val i = want.coerceAtMost(ready - 1)
        val b = readFrame(key, i)
        // Read the next few ahead on another thread, so playback never waits on the disk.
        prefetcher.execute { for (k in 1..PREFETCH) if (i + k < ready) readFrame(key, i + k) }
        return b
    }

    private fun readFrame(key: String, i: Int): Bitmap? {
        val id = "$key/$i"
        synchronized(frameLru) { frameLru[id]?.let { return it } }
        val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }
        val b = BitmapFactory.decodeFile(frameFile(key, i).path, opts) ?: return null
        synchronized(frameLru) { frameLru[id] = b } // evicted bitmaps are left to the GC: one may still be on screen
        return b
    }

    /** The stored people cut-out (white = person) nearest [sourceMs], or null when not prepared. */
    fun mask(uri: Uri, sourceMs: Long): Bitmap? {
        val key = key(uri)
        val have = masksHave[key] ?: return null
        val want = ((index(sourceMs) + MASK_EVERY / 2) / MASK_EVERY)
        // The stored cut-out for this moment, or while the rest is still being made the nearest one
        // (at most NEAREST apart, about a quarter second); none near: null, and the renderer works it out live.
        val m = synchronized(have) {
            (0..NEAREST).firstNotNullOfOrNull { d -> listOf(want - d, want + d).firstOrNull { it >= 0 && have[it] } }
        } ?: return null
        val id = "$key/$m"
        synchronized(maskLru) { maskLru[id]?.let { return it } }
        val bmp = runCatching {
            DataInputStream(maskFile(key, m).inputStream().buffered()).use { i ->
                val w = i.readInt(); val h = i.readInt()
                if (w <= 0 || h <= 0) return@use EMPTY
                val bytes = ByteArray(w * h); i.readFully(bytes)
                val px = IntArray(w * h) { (bytes[it].toInt() and 0xFF shl 24) or 0x00FFFFFF }
                Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
            }
        }.getOrNull() ?: return null
        synchronized(maskLru) { maskLru[id] = bmp }
        return bmp
    }

    /** Deletes prepared clips no longer used, keeping [keep]. */
    fun prune(keep: List<Uri>) {
        val keys = keep.map { key(it) }.toSet()
        root.listFiles()?.filter { it.name !in keys }?.forEach { it.deleteRecursively() }
    }

    override fun close() { closed = true; worker.shutdown(); prefetcher.shutdown() }

    private fun scaledW(w: Int, h: Int) = (w * min(1f, FRAME_LONG.toFloat() / max(w, h))).toInt().coerceAtLeast(2)
    private fun scaledH(w: Int, h: Int) = (h * min(1f, FRAME_LONG.toFloat() / max(w, h))).toInt().coerceAtLeast(2)

    companion object {
        const val FPS = 30
        const val FRAME_LONG = 640
        /** Same as the export's own cut-out size ([PeopleMask.WORK]), so the export can reuse them as they are. */
        const val MASK_LONG = 384
        const val MASK_EVERY = 2
        private const val NEAREST = 4
        private const val FRAME_CACHE = 24
        private const val MASK_CACHE = 12
        private const val PREFETCH = 4
        /** Stands for "segmentation found nobody" (cached so it isn't read again). */
        val EMPTY: Bitmap by lazy { Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888) }

        fun scaleTo(b: Bitmap, long: Int): Bitmap {
            val s = long.toFloat() / max(b.width, b.height)
            if (s >= 1f) return b
            return Bitmap.createScaledBitmap(b, (b.width * s).toInt().coerceAtLeast(2), (b.height * s).toInt().coerceAtLeast(2), true)
        }
    }
}
