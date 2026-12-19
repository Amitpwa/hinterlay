package com.hinterlay.app.video

import android.content.Context
import android.graphics.Bitmap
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
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Stored subject cut-outs, made in the background ONLY where a text or picture sits behind the subject
 * ([VideoProject.cutoutNeeds]). The video itself needs no preparing: preview and export read it straight from the
 * hardware decoder ([FrameStream]). Playback uses a stored cut-out instead of running segmentation live, and the
 * export reuses them (same size as its own), so the slow part is done once, and only for those seconds.
 *
 * Files live in cacheDir/vproxy/<key>/: c00006.bin cut-outs ([MASK_EVERY] frames apart at 30 fps).
 */
class ProxyStore(context: Context) : Closeable {
    private val app = context.applicationContext
    private val root = File(app.cacheDir, "vproxy").apply { mkdirs() }

    /** Which stored cut-outs exist, by clip key (built coarse to fine, so not contiguous). Guarded by itself. */
    private val masksHave = ConcurrentHashMap<String, java.util.BitSet>()

    private val _status = MutableStateFlow<Status?>(null)
    /** What is being prepared now, for the small badge on the preview. Null when everything is ready. */
    val status: StateFlow<Status?> = _status.asStateFlow()
    data class Status(val label: String, val progress: Float)

    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "proxy-build").apply { priority = Thread.MIN_PRIORITY } }
    @Volatile private var wanted: List<Uri> = emptyList()
    /** Source-time ranges that need a cut-out, by clip file. */
    @Volatile private var needs: Map<Uri, List<LongRange>> = emptyMap()
    private val running = AtomicBoolean(false)
    @Volatile private var closed = false
    /** Set while a video is exported: the builder stops and closes its decoder so the export has the phone's codecs. */
    @Volatile private var paused = false

    // Small cache of read cut-outs (the render thread).
    private val maskLru = object : LinkedHashMap<String, Bitmap>(16, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Bitmap>) = size > MASK_CACHE
    }

    fun key(uri: Uri): String = MessageDigest.getInstance("SHA-1").digest(uri.toString().toByteArray()).joinToString("") { "%02x".format(it) }.take(20)
    private fun dir(key: String) = File(root, key)
    private fun maskFile(key: String, m: Int) = File(dir(key), "c%05d.bin".format(m))

    /** Proxy frame index for a time inside the source file. */
    private fun index(sourceMs: Long) = (sourceMs * FPS / 1000.0).roundToInt().coerceAtLeast(0)

    /**
     * Makes the cut-outs inside [cutouts] (source-time ranges by clip of [uris]) in the background. Call again
     * whenever the clips or the texts behind the subject change; it is cheap when nothing new is needed.
     */
    fun ensure(uris: List<Uri>, cutouts: Map<Uri, List<LongRange>>) {
        if (closed) return
        wanted = uris.distinct()
        needs = cutouts
        uris.forEach { loadMarkers(key(it)) }
        if (paused || missingMasks().isEmpty()) return
        if (running.compareAndSet(false, true)) worker.execute { try { buildAll() } catch (e: Exception) { Log.w("ProxyStore", "cut-outs failed: ${e.message}") } finally { running.set(false); _status.value = null } }
    }

    private fun loadMarkers(key: String) {
        if (masksHave.containsKey(key)) return
        // Cut-outs are made piecemeal (only where needed), so find the ones already on disk. Leftovers of older
        // versions (JPEG preview frames, smaller whole-clip cut-outs) are dropped.
        dir(key).listFiles { f -> f.name.endsWith(".jpg") || (f.name.startsWith("m") && f.name.endsWith(".bin")) || f.name.endsWith(".done") }?.forEach { it.delete() }
        val have = java.util.BitSet()
        dir(key).listFiles { f -> f.name.startsWith("c") && f.name.endsWith(".bin") }?.forEach { f -> f.name.substring(1, 6).toIntOrNull()?.let { have.set(it) } }
        masksHave[key] = have
    }

    /** Cut-out indices still to make, by clip. */
    private fun missingMasks(): Map<Uri, List<Int>> {
        val out = HashMap<Uri, List<Int>>()
        needs.forEach { (uri, ranges) ->
            val key = key(uri)
            val have = masksHave.getOrPut(key) { java.util.BitSet() }
            val idx = java.util.TreeSet<Int>()
            ranges.forEach { r ->
                val a = index(r.first.coerceAtLeast(0)) / MASK_EVERY
                val b = (index(r.last.coerceAtLeast(0)) + MASK_EVERY - 1) / MASK_EVERY
                for (m in a..b) if (synchronized(have) { !have[m] }) idx += m
            }
            if (idx.isNotEmpty()) out[uri] = idx.toList()
        }
        return out
    }

    private fun buildAll() {
        var stuck = 0
        while (!closed && !paused) {
            val missing = missingMasks()
            if (missing.isEmpty()) break
            val total = missing.values.sumOf { it.size }
            val (uri, todo) = missing.entries.first()
            if (buildMasks(uri, todo, total) == 0 && ++stuck > 2) break // unreadable video: don't spin
        }
    }

    private fun stillWanted(uri: Uri) = !closed && !paused && uri in wanted

    /**
     * Stops making cut-outs (the one in progress finishes) and waits up to [waitMs] for the builder to close its video
     * decoder. Phones allow only so many hardware codecs at once, and a 1080p export needs several of its own.
     */
    fun pause(waitMs: Long = 3_000) {
        paused = true
        val end = android.os.SystemClock.elapsedRealtime() + waitMs
        while (running.get() && android.os.SystemClock.elapsedRealtime() < end) Thread.sleep(20)
    }

    /** Carries on with the cut-outs [pause] stopped. */
    fun resume() { paused = false; ensure(wanted, needs) }

    /** Makes the cut-outs [todo] of [uri] ([total] = all still missing, for the badge). Returns how many it made. */
    private fun buildMasks(uri: Uri, todo: List<Int>, total: Int): Int {
        val key = key(uri)
        val have = masksHave.getOrPut(key) { java.util.BitSet() }
        // Coarse to fine: every 4th cut-out first, then every 2nd, then the rest (each pass reads the video
        // forward). After the first pass (a quarter of the work) the whole range already has a cut-out near every
        // frame, so playback can use stored ones instead of running segmentation live.
        val order = todo.sortedWith(compareBy({ m -> if (m % 4 == 0) 0 else if (m % 2 == 0) 1 else 2 }, { it }))
        var made = 0
        dir(key).mkdirs()
        val video = ClipFrames(app, uri, MASK_LONG)
        _status.value = Status("Preparing text behind subject", 0f)
        video.use { PeopleMask().use { seg ->
            for (m in order) {
                if (!stillWanted(uri)) return made
                if (synchronized(have) { have[m] }) continue
                // Stop when the text behind the subject was moved away from here (ensure() changed the needs).
                if (made % 8 == 7 && missingMasks()[uri]?.contains(m) != true) return made
                val f = video.frameAt(m * MASK_EVERY * 1000L / FPS)
                val res = if (f != null) seg.alpha(f, MASK_LONG.toFloat()) else null
                val tmp = File(dir(key), "c%05d.tmp".format(m))
                DataOutputStream(tmp.outputStream().buffered()).use { o ->
                    if (res == null) { o.writeInt(0); o.writeInt(0) } else { o.writeInt(res.first); o.writeInt(res.second); o.write(res.third) }
                }
                tmp.renameTo(maskFile(key, m)) // whole files only, so a half-written cut-out is never read
                synchronized(have) { have.set(m) }
                made++
                if (made % 3 == 0) _status.value = Status("Preparing text behind subject", made.toFloat() / total)
            }
        } }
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

    override fun close() { closed = true; worker.shutdown() }

    companion object {
        const val FPS = 30
        /** Same as the export's own cut-out size ([PeopleMask.WORK]), so the export can reuse them as they are. */
        const val MASK_LONG = 384
        const val MASK_EVERY = 2
        private const val NEAREST = 4
        private const val MASK_CACHE = 12
        /** Stands for "segmentation found nobody" (cached so it isn't read again). */
        val EMPTY: Bitmap by lazy { Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888) }

    }
}
