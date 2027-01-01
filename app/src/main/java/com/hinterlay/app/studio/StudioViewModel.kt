package com.hinterlay.app.studio

import android.app.Application
import android.graphics.Bitmap
import android.graphics.RectF
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hinterlay.app.render.PictureImport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.min

data class StudioUi(
    val doc: StudioDoc,
    val frameId: Long,
    val selection: Set<Long> = emptySet(),
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
) {
    val frame: Frame get() = doc.frames.firstOrNull { it.id == frameId } ?: doc.frames.first()
}

enum class Align { Left, CenterH, Right, Top, CenterV, Bottom }

class StudioViewModel(app: Application) : AndroidViewModel(app) {

    private val ctx get() = getApplication<Application>()

    private val _ui = MutableStateFlow(
        (StudioStore.last(app) ?: StudioStore.newDoc()).let { StudioUi(it, it.frames.first().id) },
    )
    val ui: StateFlow<StudioUi> = _ui.asStateFlow()

    private val undo = ArrayDeque<StudioDoc>()
    private val redo = ArrayDeque<StudioDoc>()

    // ---- History -------------------------------------------------------------------------------------

    /** Changes the document as one undo step. */
    private fun commit(change: (StudioDoc) -> StudioDoc) {
        val before = _ui.value.doc
        val after = change(before)
        if (after == before) return
        push(before)
        set(after)
    }

    private fun push(before: StudioDoc) {
        undo.addLast(before); if (undo.size > 80) undo.removeFirst()
        redo.clear()
    }

    private fun set(doc: StudioDoc) {
        val d = doc.copy(updatedAt = System.currentTimeMillis())
        _ui.update { u ->
            val frameId = if (d.frames.any { it.id == u.frameId }) u.frameId else d.frames.first().id
            val ids = d.frames.first { it.id == frameId }.nodes.flatMap { it.flatten() }.map { it.id }.toSet()
            u.copy(doc = d, frameId = frameId, selection = u.selection.filter { it in ids }.toSet(), canUndo = undo.isNotEmpty(), canRedo = redo.isNotEmpty())
        }
        scheduleSave()
    }

    fun undo() { val d = undo.removeLastOrNull() ?: return; redo.addLast(_ui.value.doc); set(d) }
    fun redo() { val d = redo.removeLastOrNull() ?: return; undo.addLast(_ui.value.doc); set(d) }

    /** A drag or pinch starts: remember the document once, so the whole gesture is one undo step. */
    fun beginGesture() = push(_ui.value.doc)

    /** Applies a live change during a gesture (no new undo step). */
    private fun live(change: (StudioDoc) -> StudioDoc) = set(change(_ui.value.doc))

    private var tweakKey: String? = null
    private var tweakAt = 0L

    /**
     * A slider, colour or typing change: repeated changes of the same [key] within 700 ms become one undo
     * step, so dragging a slider or typing a word undoes in one go.
     */
    fun tweak(key: String, f: (Node) -> Node) {
        val now = System.currentTimeMillis()
        if (key != tweakKey || now - tweakAt > 700) push(_ui.value.doc)
        tweakKey = key; tweakAt = now
        editSelectedLive(f)
    }

    /** The same for frame settings (background colour while dragging the colour sliders). */
    fun tweakFrame(key: String, f: (Frame) -> Frame) {
        val now = System.currentTimeMillis()
        if (key != tweakKey || now - tweakAt > 700) push(_ui.value.doc)
        tweakKey = key; tweakAt = now
        val id = _ui.value.frameId
        live { d -> d.copy(frames = d.frames.map { if (it.id == id) f(it) else it }) }
    }

    // ---- Saving --------------------------------------------------------------------------------------

    private var saveJob: Job? = null
    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = viewModelScope.launch(Dispatchers.IO) {
            delay(700)
            saveNow(_ui.value.doc)
        }
    }

    /** The document and a thumbnail per frame (the thumbnails are what My designs and Library show). */
    private fun saveNow(d: StudioDoc) {
        StudioStore.save(ctx, d)
        d.frames.forEach { f ->
            runCatching { StudioStore.saveThumb(ctx, d.id, f.id, StudioRender.renderFrame(f, 360f / max(f.w, f.h))) }
        }
    }

    /** Switches to another saved document (from Library), keeping the one open now. */
    /** Opens a design from the Library. [ref] is "docId" or "docId/frameId" (the frame that was tapped). */
    fun open(ref: String) {
        val docId = ref.substringBefore('/')
        val frameId = ref.substringAfter('/', "").toLongOrNull()
        if (docId != _ui.value.doc.id) {
            val d = StudioStore.load(ctx, docId) ?: return
            saveJob?.cancel()
            saveNow(_ui.value.doc)
            undo.clear(); redo.clear()
            _ui.value = StudioUi(d, d.frames.first().id)
        }
        if (frameId != null && _ui.value.doc.frames.any { it.id == frameId }) selectFrame(frameId)
    }

    override fun onCleared() {
        // Save right away when leaving, so nothing typed in the last moment is lost.
        saveJob?.cancel()
        saveNow(_ui.value.doc)
    }

    // ---- Frames --------------------------------------------------------------------------------------

    fun selectFrame(id: Long) = _ui.update { it.copy(frameId = id, selection = emptySet()) }

    fun addFrame(p: FramePreset) {
        var newId = 0L
        commit { d ->
            newId = d.nextId
            d.copy(frames = d.frames + Frame(newId, "Design ${d.frames.size + 1}", p.w, p.h, background = if (p == FramePreset.Sticker) null else Fill(color = 0xFFFFFFFF.toInt())), nextId = d.nextId + 1)
        }
        selectFrame(newId)
    }

    /** A new frame made from a ready-made design (every part stays editable). */
    fun addStarter(kind: Starters.Kind) {
        var newId = 0L
        commit { d ->
            newId = d.nextId
            val (frame, next) = Starters.build(kind, d.nextId)
            d.copy(frames = d.frames + frame, nextId = next)
        }
        selectFrame(newId)
        com.hinterlay.app.cloud.Track.event("starter_used", "kind" to kind.name)
    }

    private fun updateFrame(f: (Frame) -> Frame) = commit { d ->
        val id = _ui.value.frameId
        d.copy(frames = d.frames.map { if (it.id == id) f(it) else it })
    }

    fun renameFrame(name: String) = updateFrame { it.copy(name = name.take(40).ifBlank { it.name }) }
    fun resizeFrame(p: FramePreset) = updateFrame { f ->
        // Keep the design in the middle of the new size.
        val dx = (p.w - f.w) / 2f; val dy = (p.h - f.h) / 2f
        f.copy(w = p.w, h = p.h, nodes = f.nodes.map { it.moved(dx, dy) })
    }
    fun setBackground(fill: Fill?) = updateFrame { it.copy(background = fill) }

    fun deleteFrame() = commit { d ->
        if (d.frames.size <= 1) d else d.copy(frames = d.frames.filterNot { it.id == _ui.value.frameId })
    }

    fun duplicateFrame() {
        var newId = 0L
        commit { d ->
            val f = _ui.value.frame
            var next = d.nextId + 1
            fun renum(n: Node): Node = n.copy(id = next++, children = n.children.map(::renum))
            newId = d.nextId
            val copy = f.copy(id = newId, name = "${f.name} copy", nodes = f.nodes.map(::renum))
            d.copy(frames = d.frames + copy, nextId = next)
        }
        selectFrame(newId)
    }

    // ---- Tree helpers ---------------------------------------------------------------------------------

    private fun mapNodes(list: List<Node>, id: Long, f: (Node) -> Node): List<Node> =
        list.map { if (it.id == id) f(it) else if (it.children.isEmpty()) it else it.copy(children = mapNodes(it.children, id, f)) }

    private fun updateNodes(f: (List<Node>) -> List<Node>) = { d: StudioDoc ->
        val id = _ui.value.frameId
        d.copy(frames = d.frames.map { if (it.id == id) it.copy(nodes = f(it.nodes)) else it })
    }

    fun node(id: Long): Node? = _ui.value.frame.nodes.flatMap { it.flatten() }.firstOrNull { it.id == id }

    /** The list a node sits in (the frame, or a group's children). */
    private fun siblingsOf(list: List<Node>, id: Long): List<Node>? {
        if (list.any { it.id == id }) return list
        list.forEach { n -> siblingsOf(n.children, id)?.let { return it } }
        return null
    }

    fun parentOf(id: Long): Node? = _ui.value.frame.nodes.flatMap { it.flatten() }.firstOrNull { p -> p.children.any { it.id == id } }

    /** Changes one node as one undo step. */
    fun edit(id: Long, f: (Node) -> Node) = commit(updateNodes { mapNodes(it, id, f) })

    /** Changes every selected node as one undo step. */
    fun editSelected(f: (Node) -> Node) = commit(updateNodes { list -> _ui.value.selection.fold(list) { acc, id -> mapNodes(acc, id, f) } })

    /** The same, during a slider drag: call [beginGesture] first. */
    fun editSelectedLive(f: (Node) -> Node) = live(updateNodes { list -> _ui.value.selection.fold(list) { acc, id -> mapNodes(acc, id, f) } })

    // ---- Selection -----------------------------------------------------------------------------------

    fun select(id: Long?, add: Boolean = false) = _ui.update { u ->
        u.copy(selection = when {
            id == null -> emptySet()
            add -> if (id in u.selection) u.selection - id else u.selection + id
            else -> setOf(id)
        })
    }

    fun selectAll() = _ui.update { it.copy(selection = it.frame.nodes.filter { n -> !n.locked }.map { n -> n.id }.toSet()) }

    /** Topmost node under the point. Inside the selected group, picks its child (tap again to go deeper). */
    fun pick(x: Float, y: Float, slop: Float): Long? {
        val u = _ui.value
        val sel = u.selection.singleOrNull()?.let(::node)
        if (sel != null && sel.isContainer) sel.children.asReversed().firstOrNull { it.visible && StudioRender.hit(it, x, y, slop) }?.let { return it.id }
        // Inside a group already: stay at that level first.
        val parent = sel?.let { parentOf(it.id) }
        if (parent != null) parent.children.asReversed().firstOrNull { it.visible && !it.locked && StudioRender.hit(it, x, y, slop) }?.let { return it.id }
        return u.frame.nodes.asReversed().firstOrNull { it.visible && !it.locked && StudioRender.hit(it, x, y, slop) }?.id
    }

    /** Bounds of the selection in frame px, or null when nothing is selected. */
    fun selectionBounds(): RectF? {
        val ns = _ui.value.selection.mapNotNull(::node)
        if (ns.isEmpty()) return null
        return ns.map { StudioRender.bounds(it) }.reduce { a, b -> RectF(a).apply { union(b) } }
    }

    // ---- Moving and sizing ---------------------------------------------------------------------------

    fun moveSelectedLive(dx: Float, dy: Float) = editSelectedLive { it.moved(dx, dy) }

    /** During a drag: puts each node where it was when the drag began, moved by (dx, dy). No drift, snapping stays exact. */
    fun moveFromLive(original: Map<Long, Node>, dx: Float, dy: Float) =
        live(updateNodes { list -> original.entries.fold(list) { acc, (id, n) -> mapNodes(acc, id) { n.moved(dx, dy) } } })

    /** Sets one node's box exactly (the X / Y / W / H fields). */
    fun setNodeRect(id: Long, x: Float?, y: Float?, w: Float?, h: Float?) = edit(id) { n ->
        var m = n
        if (w != null && w > 0f && w != n.w) m = m.scaled(w / n.w, 1f, n.x, n.y)
        if (h != null && h > 0f && h != n.h) m = m.scaled(1f, h / m.h, m.x, m.y)
        m.moved((x ?: m.x) - m.x, (y ?: m.y) - m.y)
    }

    /** Scales the selection from the handle opposite the one being dragged; [b] = bounds at gesture start. */
    fun scaleSelectedLive(b0: RectF, original: Map<Long, Node>, sx: Float, sy: Float, ox: Float, oy: Float) =
        live(updateNodes { list -> original.entries.fold(list) { acc, (id, n) -> mapNodes(acc, id) { n.scaled(sx, sy, ox, oy) } } })

    fun rotateSelectedLive(original: Map<Long, Node>, deg: Float) =
        live(updateNodes { list -> original.entries.fold(list) { acc, (id, n) -> mapNodes(acc, id) { rotated(n, deg) } } })

    private fun rotated(n: Node, deg: Float): Node =
        if (n.isContainer) n.copy(children = n.children.map { rotated(it, deg) }) else n.copy(rotation = ((n.rotation + deg) % 360f + 360f) % 360f)

    fun nudge(dx: Float, dy: Float) = editSelected { it.moved(dx, dy) }

    fun align(a: Align) {
        val sel = _ui.value.selection.mapNotNull(::node)
        if (sel.isEmpty()) return
        val f = _ui.value.frame
        // One thing: line it up with the frame. Several: with each other.
        val to = if (sel.size == 1) RectF(0f, 0f, f.w.toFloat(), f.h.toFloat()) else selectionBounds()!!
        editSelected { n ->
            val b = StudioRender.bounds(n)
            when (a) {
                Align.Left -> n.moved(to.left - b.left, 0f)
                Align.CenterH -> n.moved(to.centerX() - b.centerX(), 0f)
                Align.Right -> n.moved(to.right - b.right, 0f)
                Align.Top -> n.moved(0f, to.top - b.top)
                Align.CenterV -> n.moved(0f, to.centerY() - b.centerY())
                Align.Bottom -> n.moved(0f, to.bottom - b.bottom)
            }
        }
    }

    /** Spreads 3+ selected items evenly, across or down (whichever way they are more spread out). */
    fun distribute() {
        val sel = _ui.value.selection.mapNotNull(::node).map { it to StudioRender.bounds(it) }
        if (sel.size < 3) return
        val across = sel.maxOf { it.second.centerX() } - sel.minOf { it.second.centerX() } >= sel.maxOf { it.second.centerY() } - sel.minOf { it.second.centerY() }
        val sorted = sel.sortedBy { if (across) it.second.centerX() else it.second.centerY() }
        val first = sorted.first().second; val last = sorted.last().second
        val step = if (across) (last.centerX() - first.centerX()) / (sorted.size - 1) else (last.centerY() - first.centerY()) / (sorted.size - 1)
        val moves = sorted.mapIndexed { i, (n, b) ->
            n.id to if (across) first.centerX() + step * i - b.centerX() else first.centerY() + step * i - b.centerY()
        }.toMap()
        editSelected { n -> val m = moves[n.id] ?: 0f; if (across) n.moved(m, 0f) else n.moved(0f, m) }
    }

    // ---- Adding --------------------------------------------------------------------------------------

    private fun add(make: (id: Long, f: Frame) -> Node) {
        var newId = 0L
        commit { d ->
            newId = d.nextId
            val f = _ui.value.frame
            updateNodes { it + make(newId, f) }(d).copy(nextId = d.nextId + 1)
        }
        select(newId)
    }

    private fun countOf(kind: NodeKind) = _ui.value.frame.nodes.flatMap { it.flatten() }.count { it.kind == kind } + 1

    fun addShape(kind: NodeKind) = add { id, f ->
        val s = min(f.w, f.h) * 0.4f
        val base = Node(id, kind, "", f.w / 2f - s / 2f, f.h / 2f - s / 2f, s, s, fills = listOf(Fill(color = 0xFF111111.toInt())))
        when (kind) {
            NodeKind.Rect -> base.copy(name = "Rectangle ${countOf(kind)}", radii = List(4) { s * 0.08f })
            NodeKind.Ellipse -> base.copy(name = "Circle ${countOf(kind)}")
            NodeKind.Polygon -> base.copy(name = "Polygon ${countOf(kind)}", sides = 6)
            NodeKind.Star -> base.copy(name = "Star ${countOf(kind)}", sides = 5)
            NodeKind.Line -> base.copy(name = "Line ${countOf(kind)}", y = f.h / 2f - 20f, h = 40f, fills = emptyList(),
                stroke = Stroke(color = 0xFF111111.toInt(), width = max(4f, f.w / 180f)))
            else -> base
        }
    }

    fun addText(text: String = "Your text") = add { id, f ->
        val n = Node(id, NodeKind.Text, "Text ${countOf(NodeKind.Text)}", 0f, 0f, 10f, 10f, text = text, fontSize = f.w * 0.09f)
        val (w, h) = StudioRender.measureText(n)
        n.copy(x = f.w / 2f - w / 2f, y = f.h / 2f - h / 2f, w = w, h = h)
    }

    /** Re-fits a text box around its words after the text, font or size changed (keeps its centre). */
    fun fitText(n: Node): Node {
        if (n.kind != NodeKind.Text) return n
        val (w, h) = StudioRender.measureText(n)
        return n.copy(x = n.cx - w / 2f, y = n.cy - h / 2f, w = w, h = h)
    }

    /** Adds a picture from the phone as a rectangle filled with it (or fills the selected shape with it). */
    fun addImage(uri: Uri, cutOut: Boolean, intoSelected: Boolean) = viewModelScope.launch {
        val (file, aspect) = withContext(Dispatchers.IO) { PictureImport.prepare(ctx, uri, null, cutOut, StudioStore.MEDIA) } ?: return@launch
        val target = _ui.value.selection.singleOrNull()?.let(::node)?.takeIf { intoSelected && !it.isContainer && it.kind != NodeKind.Line }
        if (target != null) {
            edit(target.id) { it.copy(fills = listOf(Fill(kind = FillKind.Image, image = file.path))) }
            return@launch
        }
        add { id, f ->
            val w = min(f.w * 0.6f, f.h * 0.6f / aspect)
            val h = w * aspect
            Node(id, NodeKind.Rect, "Picture ${countOf(NodeKind.Rect)}", f.w / 2f - w / 2f, f.h / 2f - h / 2f, w, h,
                fills = listOf(Fill(kind = FillKind.Image, image = file.path)))
        }
    }

    // ---- Arranging -----------------------------------------------------------------------------------

    fun deleteSelected() {
        val ids = _ui.value.selection
        fun drop(list: List<Node>): List<Node> = list.filterNot { it.id in ids }.map { if (it.children.isEmpty()) it else it.copy(children = drop(it.children)) }
            .filterNot { it.isContainer && it.children.isEmpty() }
        commit(updateNodes(::drop))
        select(null)
    }

    fun duplicateSelected() {
        val ids = _ui.value.selection
        val made = mutableListOf<Long>()
        commit { d ->
            var next = d.nextId
            fun renum(n: Node): Node = n.copy(id = next++, children = n.children.map(::renum))
            fun dup(list: List<Node>): List<Node> = list.flatMap { n ->
                if (n.id in ids) listOf(n, renum(n.moved(24f, 24f)).also { made += it.id; }.let { it.copy(name = n.name + " copy") })
                else listOf(if (n.children.isEmpty()) n else n.copy(children = dup(n.children)))
            }
            updateNodes(::dup)(d).copy(nextId = next)
        }
        _ui.update { it.copy(selection = made.toSet()) }
    }

    /** Moves the selected item one step up (+1) or down (-1) in its list, or to the very top / bottom. */
    fun arrange(step: Int) {
        val id = _ui.value.selection.singleOrNull() ?: return
        fun move(list: List<Node>): List<Node> {
            val i = list.indexOfFirst { it.id == id }
            if (i < 0) return list.map { if (it.children.isEmpty()) it else it.copy(children = move(it.children)) }
            val to = when (step) { Int.MAX_VALUE -> list.lastIndex; Int.MIN_VALUE -> 0; else -> (i + step).coerceIn(0, list.lastIndex) }
            return list.toMutableList().apply { add(to, removeAt(i)) }
        }
        commit(updateNodes(::move))
    }

    /** Puts a node at [index] of its list (layers sheet drag). */
    fun moveTo(id: Long, index: Int) = commit(updateNodes { list ->
        fun move(l: List<Node>): List<Node> {
            val i = l.indexOfFirst { it.id == id }
            if (i < 0) return l.map { if (it.children.isEmpty()) it else it.copy(children = move(it.children)) }
            return l.toMutableList().apply { val n = removeAt(i); add(index.coerceIn(0, size), n) }
        }
        move(list)
    })

    /** Wraps the selected items of one list into a group (or a boolean group with [op]). */
    fun group(op: BoolOp? = null) {
        val ids = _ui.value.selection
        if (ids.size < 2) return
        var newId = 0L
        commit { d ->
            newId = d.nextId
            updateNodes { list ->
                val sib = siblingsOf(list, ids.first()) ?: return@updateNodes list
                val parts = sib.filter { it.id in ids }
                if (parts.size < 2) return@updateNodes list
                val b = parts.map { StudioRender.bounds(it) }.reduce { a, c -> RectF(a).apply { union(c) } }
                val g = if (op == null) Node(newId, NodeKind.Group, "Group ${countOf(NodeKind.Group)}", b.left, b.top, b.width(), b.height(), fills = emptyList(), children = parts)
                else Node(newId, NodeKind.Boolean, op.label, b.left, b.top, b.width(), b.height(), op = op, children = parts,
                    fills = parts.first().fills.ifEmpty { listOf(Fill()) }, stroke = parts.first().stroke, effects = parts.first().effects)
                fun put(l: List<Node>): List<Node> {
                    if (l === sib || l.any { it.id in ids }) {
                        val at = l.indexOfLast { it.id in ids }
                        return l.mapIndexedNotNull { i, n -> if (i == at) g else if (n.id in ids) null else n }
                    }
                    return l.map { if (it.children.isEmpty()) it else it.copy(children = put(it.children)) }
                }
                put(list)
            }(d).copy(nextId = d.nextId + 1)
        }
        select(newId)
    }

    /** Takes a group or boolean apart into its pieces. */
    fun ungroup() {
        val g = _ui.value.selection.singleOrNull()?.let(::node)?.takeIf { it.isContainer } ?: return
        commit(updateNodes { list ->
            fun open(l: List<Node>): List<Node> = l.flatMap { n -> if (n.id == g.id) n.children else listOf(if (n.children.isEmpty()) n else n.copy(children = open(n.children))) }
            open(list)
        })
        _ui.update { it.copy(selection = g.children.map { c -> c.id }.toSet()) }
    }

    fun rename(id: Long, name: String) = edit(id) { it.copy(name = name.take(40).ifBlank { it.name }) }

    /** Glass in one tap: background blur, a thin white fill, a light edge and a little grain. */
    fun makeGlass() = editSelected { n ->
        n.copy(
            fills = listOf(Fill(color = 0x33FFFFFF)),
            stroke = Stroke(color = 0x66FFFFFF, width = 2f, align = StrokeAlign.Inside),
            effects = n.effects.filterNot { it.kind == EffectKind.BackgroundBlur || it.kind == EffectKind.Noise } +
                Effect(EffectKind.BackgroundBlur, radius = 36f) + Effect(EffectKind.Noise, amount = 0.08f),
        )
    }

    // ---- Export --------------------------------------------------------------------------------------

    /** Renders the current frame into a file in the cache: PNG keeps see-through parts, JPG is on white, SVG stays vector. */
    suspend fun export(scale: Float, format: ExportFormat, mark: Boolean = false): File? = withContext(Dispatchers.Default) {
        runCatching {
            val f = _ui.value.frame
            val dir = File(ctx.cacheDir, "exports").apply { mkdirs() }
            val safe = f.name.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().ifEmpty { "Design" }.replace(' ', '_')
            val out = File(dir, "${safe}_${System.currentTimeMillis()}.${format.ext}")
            if (format == ExportFormat.SVG) StudioSvg.save(f, out, if (mark) ctx else null)
            else {
                val drawn = StudioRender.renderFrame(f, scale)
                val bmp = if (mark) com.hinterlay.app.render.ExportMark.apply(ctx, drawn) else drawn
                out.outputStream().use {
                    if (format == ExportFormat.PNG) bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
                    else {
                        // JPG has no see-through: put it on white.
                        val flat = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
                        android.graphics.Canvas(flat).apply { drawColor(android.graphics.Color.WHITE); drawBitmap(bmp, 0f, 0f, null) }
                        flat.compress(Bitmap.CompressFormat.JPEG, 95, it)
                    }
                }
            }
            com.hinterlay.app.cloud.Track.event("design_exported", "format" to format.ext, "scale" to scale.toString(), "mark" to mark.toString())
            out
        }.getOrNull()
    }

    /**
     * Puts an exported file where people look for it: pictures in Pictures/Hinterlay (shown in the gallery),
     * SVG in Download/Hinterlay (galleries don't show SVG). Returns the folder name for the message, or null.
     */
    suspend fun saveOut(file: File, format: ExportFormat): String? = withContext(Dispatchers.IO) {
        val r = ctx.contentResolver
        val svg = format == ExportFormat.SVG
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, file.name)
            put(android.provider.MediaStore.MediaColumns.MIME_TYPE, format.mime)
            put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, (if (svg) android.os.Environment.DIRECTORY_DOWNLOADS else android.os.Environment.DIRECTORY_PICTURES) + "/Hinterlay")
            put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val collection = if (svg) android.provider.MediaStore.Downloads.getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY)
        else android.provider.MediaStore.Images.Media.getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = r.insert(collection, values) ?: return@withContext null
        try {
            r.openOutputStream(uri)?.use { o -> file.inputStream().use { it.copyTo(o) } } ?: error("no stream")
            values.clear(); values.put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0)
            r.update(uri, values, null, null)
            if (svg) "Download/Hinterlay" else "Pictures/Hinterlay"
        } catch (e: Exception) {
            r.delete(uri, null, null); null
        }
    }

    fun shareIntent(file: File, format: ExportFormat): android.content.Intent {
        val uri = com.hinterlay.app.export.Exporter.contentUri(ctx, file)
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = format.mime
            putExtra(android.content.Intent.EXTRA_STREAM, uri)
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return android.content.Intent.createChooser(send, "Share design")
    }
}

enum class ExportFormat(val label: String, val ext: String, val mime: String) {
    PNG("PNG · see-through", "png", "image/png"),
    JPG("JPG · smaller", "jpg", "image/jpeg"),
    SVG("SVG · vector", "svg", "image/svg+xml"),
}
