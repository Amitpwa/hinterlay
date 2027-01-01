package com.hinterlay.app.ui.studio

import android.graphics.RectF
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BorderStyle
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CropSquare
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FormatColorFill
import androidx.compose.material.icons.outlined.FormatShapes
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Opacity
import androidx.compose.material.icons.outlined.OpenWith
import androidx.compose.material.icons.outlined.RoundedCorner
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.ViewQuilt
import androidx.compose.material.icons.outlined.Workspaces
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hinterlay.app.cloud.privatePhoto
import com.hinterlay.app.fx.rememberFeedback
import com.hinterlay.app.studio.Node
import com.hinterlay.app.studio.NodeKind
import com.hinterlay.app.studio.Snap
import com.hinterlay.app.studio.StudioRender
import com.hinterlay.app.studio.StudioViewModel
import com.hinterlay.app.ui.components.Chip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** The tools the bottom bar can open. Which ones show depends on the selection. */
enum class Tool(val label: String, val icon: ImageVector) {
    Add("Add", Icons.Outlined.Add),
    Frame("Frame", Icons.Outlined.CropSquare),
    Layers("Layers", Icons.Outlined.Layers),
    Text("Text", Icons.Outlined.TextFields),
    Font("Font", Icons.Outlined.Edit),
    Fill("Fill", Icons.Outlined.FormatColorFill),
    Stroke("Stroke", Icons.Outlined.BorderStyle),
    Corners("Corners", Icons.Outlined.RoundedCorner),
    Shape("Shape", Icons.Outlined.Category),
    Picture("Picture", Icons.Outlined.Image),
    Effects("Effects", Icons.Outlined.AutoAwesome),
    Opacity("Opacity", Icons.Outlined.Opacity),
    Position("Position", Icons.Outlined.OpenWith),
    Arrange("Arrange", Icons.Outlined.ViewQuilt),
    Combine("Combine", Icons.Outlined.Workspaces),
    Align("Align", Icons.Outlined.GridView),
    Boolean("Cut / join", Icons.Outlined.FormatShapes),
    Duplicate("Duplicate", Icons.Outlined.ContentCopy),
    Delete("Delete", Icons.Outlined.Delete),
    SelectAll("Select all", Icons.Outlined.SelectAll),
}

private fun toolsFor(sel: List<Node>): List<Tool> = when {
    sel.isEmpty() -> listOf(Tool.Add, Tool.Frame, Tool.Layers, Tool.SelectAll)
    sel.size > 1 -> listOf(Tool.Combine, Tool.Align, Tool.Arrange, Tool.Duplicate, Tool.Delete, Tool.Layers)
    else -> when (sel.first().kind) {
        NodeKind.Text -> listOf(Tool.Text, Tool.Font, Tool.Fill, Tool.Stroke, Tool.Effects, Tool.Opacity, Tool.Position, Tool.Arrange, Tool.Layers)
        NodeKind.Group -> listOf(Tool.Effects, Tool.Opacity, Tool.Position, Tool.Arrange, Tool.Layers)
        NodeKind.Boolean -> listOf(Tool.Boolean, Tool.Fill, Tool.Stroke, Tool.Effects, Tool.Opacity, Tool.Position, Tool.Arrange, Tool.Layers)
        NodeKind.Line -> listOf(Tool.Stroke, Tool.Shape, Tool.Effects, Tool.Opacity, Tool.Position, Tool.Arrange, Tool.Layers)
        NodeKind.Rect -> listOf(Tool.Fill, Tool.Picture, Tool.Corners, Tool.Stroke, Tool.Effects, Tool.Opacity, Tool.Position, Tool.Arrange, Tool.Layers)
        NodeKind.Polygon, NodeKind.Star -> listOf(Tool.Fill, Tool.Picture, Tool.Shape, Tool.Stroke, Tool.Effects, Tool.Opacity, Tool.Position, Tool.Arrange, Tool.Layers)
        NodeKind.Ellipse -> listOf(Tool.Fill, Tool.Picture, Tool.Stroke, Tool.Effects, Tool.Opacity, Tool.Position, Tool.Arrange, Tool.Layers)
    }
}

private enum class Drag { None, Move, Scale, Rotate, Pan, Pinch }

@Composable
fun StudioScreen(onBack: () -> Unit, docId: String? = null) {
    val vm: StudioViewModel = viewModel()
    LaunchedEffect(docId) { if (docId != null) vm.open(docId) }
    val ui by vm.ui.collectAsState()
    val frame = ui.frame
    val selected = ui.selection.mapNotNull { vm.node(it) }
    var tool by remember { mutableStateOf<Tool?>(null) }
    var showExport by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    val fb = rememberFeedback()

    // A new selection closes a panel that doesn't fit it any more.
    LaunchedEffect(ui.selection) { if (tool != null && tool !in toolsFor(selected) && tool != Tool.Layers) tool = null }
    BackHandler { if (tool != null) tool = null else if (ui.selection.isNotEmpty()) vm.select(null) else onBack() }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).statusBarsPadding().navigationBarsPadding()) {
        // Top bar: back, the frame's name (tap to rename), undo, redo, export.
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") }
            Text(
                frame.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 4.dp).privatePhoto()
                    .pointerInput(Unit) { detectTapGestures { renaming = true } },
            )
            IconButton(onClick = vm::undo, enabled = ui.canUndo) { Icon(Icons.AutoMirrored.Outlined.Undo, "Undo") }
            IconButton(onClick = vm::redo, enabled = ui.canRedo) { Icon(Icons.AutoMirrored.Outlined.Redo, "Redo") }
            com.hinterlay.app.ui.components.PrimaryButton("Export", onClick = { showExport = true }, modifier = Modifier.padding(end = 8.dp))
        }
        com.hinterlay.app.ads.EditorBanner()

        // Frames: each one is a design. Tap to switch, + to add.
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            ui.doc.frames.forEach { f ->
                Chip(selected = f.id == frame.id, onClick = { vm.selectFrame(f.id) }, label = { Text(f.name, maxLines = 1, modifier = Modifier.privatePhoto()) })
            }
            Chip(selected = false, onClick = { tool = Tool.Frame; vm.select(null) }, label = { Text("New frame") },
                leadingIcon = { Icon(Icons.Outlined.Add, null, Modifier.size(18.dp)) })
        }

        Board(vm, Modifier.weight(1f).fillMaxWidth())

        // The panel of the chosen tool, above the bar.
        AnimatedVisibility(tool != null && tool != Tool.Layers) {
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)) {
                Column(Modifier.fillMaxWidth().heightIn(max = 320.dp).verticalScroll(rememberScrollState()).padding(16.dp)) {
                    tool?.let { ToolPanel(it, vm, selected, frame, onDone = { tool = null }, onTool = { t -> tool = t }) }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        // The bar: only what fits what is selected.
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 6.dp)) {
            toolsFor(selected).forEach { t ->
                ToolButton(t, active = tool == t) {
                    fb.select()
                    when (t) {
                        Tool.Duplicate -> vm.duplicateSelected()
                        Tool.Delete -> vm.deleteSelected()
                        Tool.SelectAll -> vm.selectAll()
                        else -> tool = if (tool == t) null else t
                    }
                }
            }
        }
    }

    if (tool == Tool.Layers) LayersSheet(vm, onDismiss = { tool = null })
    if (showExport) ExportSheet(vm, frame, onDismiss = { showExport = false })
    if (renaming) RenameDialog(frame.name, onDone = { name -> renaming = false; if (name != null) vm.renameFrame(name) })
}

@Composable
private fun ToolButton(t: Tool, active: Boolean, onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    Column(
        Modifier.width(68.dp).padding(vertical = 2.dp)
            .background(if (active) ink.copy(alpha = 0.08f) else Color.Transparent, RoundedCornerShape(14.dp))
            .pointerInput(t) { detectTapGestures { onClick() } }
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(t.icon, null, Modifier.size(22.dp), tint = ink)
        Spacer(Modifier.size(2.dp))
        Text(t.label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

/**
 * The board: the current frame drawn by [StudioRender], with the selection box, handles and guides on top.
 * One finger edits (tap selects, drag moves, handles resize and rotate). Two fingers always pan and zoom.
 */
@Composable
private fun Board(vm: StudioViewModel, modifier: Modifier) {
    val ui by vm.ui.collectAsState()
    val frame = ui.frame
    val density = androidx.compose.ui.platform.LocalDensity.current
    val slop = LocalViewConfiguration.current.touchSlop
    val fb = rememberFeedback()
    var size by remember { mutableStateOf(IntSize.Zero) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var guides by remember { mutableStateOf<Snap.Result?>(null) }
    LaunchedEffect(frame.id) { zoom = 1f; pan = Offset.Zero }

    val pad = with(density) { 24.dp.toPx() }
    val fit = if (size.width == 0) 1f else min((size.width - pad * 2) / frame.w, (size.height - pad * 2) / frame.h)
    val s = fit * zoom
    val origin = Offset(size.width / 2f - frame.w * s / 2f + pan.x, size.height / 2f - frame.h * s / 2f + pan.y)
    fun toFrame(p: Offset) = Offset((p.x - origin.x) / s, (p.y - origin.y) / s)
    fun toScreen(x: Float, y: Float) = Offset(origin.x + x * s, origin.y + y * s)

    // Draw the frame at screen resolution (re-drawn when the design or the zoom changes).
    val renderScale = (s * 1f).coerceIn(0.05f, 3f)
    var bitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(frame, (renderScale * 20).roundToInt()) {
        if (size.width == 0) return@LaunchedEffect
        bitmap = withContext(Dispatchers.Default) { runCatching { StudioRender.renderFrame(frame, renderScale).asImageBitmap() }.getOrNull() } ?: bitmap
    }

    val selBounds = vm.selectionBounds()
    val handleR = with(density) { 22.dp.toPx() }
    val rotateGap = with(density) { 36.dp.toPx() }
    val latest by rememberUpdatedState(Triple(s, origin, selBounds))

    Box(
        modifier.clipToBounds().background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .onSizeChanged { size = it }
            .pointerInput(frame.id) {
                var lastTap = 0L
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val (sc, org, b0) = latest
                    fun fr(p: Offset) = Offset((p.x - org.x) / sc, (p.y - org.y) / sc)
                    // What is under the finger: a handle of the selection, or an item.
                    val corners = b0?.let { b -> listOf(Offset(b.left, b.top), Offset(b.right, b.top), Offset(b.right, b.bottom), Offset(b.left, b.bottom)) }
                    val cornerHit = corners?.indexOfFirst { c -> (Offset(org.x + c.x * sc, org.y + c.y * sc) - down.position).getDistance() < handleR } ?: -1
                    val rotHit = b0 != null && (Offset(org.x + b0.centerX() * sc, org.y + b0.top * sc - rotateGap) - down.position).getDistance() < handleR
                    val startF = fr(down.position)
                    val hitId = if (cornerHit < 0 && !rotHit) vm.pick(startF.x, startF.y, 14f / sc) else null
                    var mode = Drag.None
                    var moved = false
                    var original: Map<Long, com.hinterlay.app.studio.Node> = emptyMap()
                    var startBounds: RectF? = null
                    var others: List<RectF> = emptyList()
                    var lastSnapped = false
                    do {
                        val ev = awaitPointerEvent()
                        val pressed = ev.changes.filter { it.pressed }
                        if (pressed.size >= 2) {
                            // Two fingers: always move and zoom the view, never the design.
                            if (mode == Drag.Move || mode == Drag.Scale || mode == Drag.Rotate) vm.undo() // the one-finger start was not meant
                            mode = Drag.Pinch
                            val z = ev.calculateZoom(); val p = ev.calculatePan(); val c = ev.calculateCentroid()
                            val nz = (zoom * z).coerceIn(0.5f, 12f)
                            val k = nz / zoom
                            // Zoom around the fingers.
                            val cx = c.x - size.width / 2f; val cy = c.y - size.height / 2f
                            pan = Offset(cx - (cx - pan.x) * k, cy - (cy - pan.y) * k) + p
                            zoom = nz
                            ev.changes.forEach { it.consume() }
                            continue
                        }
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (mode == Drag.Pinch) { ch.consume(); continue }
                        if (!moved && (ch.position - down.position).getDistance() > slop) {
                            moved = true
                            mode = when {
                                cornerHit >= 0 -> Drag.Scale
                                rotHit -> Drag.Rotate
                                hitId != null -> Drag.Move
                                else -> Drag.Pan
                            }
                            if (mode == Drag.Move && hitId !in vm.ui.value.selection) vm.select(hitId)
                            if (mode != Drag.Pan) {
                                vm.beginGesture()
                                original = vm.ui.value.selection.mapNotNull { id -> vm.node(id)?.let { id to it } }.toMap()
                                startBounds = vm.selectionBounds()
                                val ids = original.keys
                                others = vm.ui.value.frame.nodes.filter { it.visible && it.id !in ids && it.flatten().none { n -> n.id in ids } }.map { StudioRender.bounds(it) }
                            }
                        }
                        if (moved) {
                            val f = fr(ch.position)
                            when (mode) {
                                Drag.Pan -> pan += ch.positionChange()
                                Drag.Move -> {
                                    var dx = f.x - startF.x; var dy = f.y - startF.y
                                    val b = startBounds
                                    if (b != null) {
                                        val r = Snap.snap(RectF(b).apply { offset(dx, dy) }, others, vm.ui.value.frame.w.toFloat(), vm.ui.value.frame.h.toFloat(), 10f / sc)
                                        dx += r.dx; dy += r.dy
                                        val snapped = r.guidesX.isNotEmpty() || r.guidesY.isNotEmpty()
                                        if (snapped && !lastSnapped) fb.select() // a soft tick when it locks on
                                        lastSnapped = snapped
                                        guides = r.takeIf { snapped }
                                    }
                                    vm.moveFromLive(original, dx, dy)
                                }
                                Drag.Scale -> {
                                    val b = startBounds!!
                                    val anchor = corners!![(cornerHit + 2) % 4]
                                    val c0 = corners[cornerHit]
                                    val v0 = c0 - anchor; val v1 = f - anchor
                                    // One scale for both sides (keeps proportions), from the corner opposite the finger.
                                    val k = ((v1.x * v0.x + v1.y * v0.y) / (v0.x * v0.x + v0.y * v0.y)).coerceAtLeast(0.02f)
                                    vm.scaleSelectedLive(b, original, k, k, anchor.x, anchor.y)
                                }
                                Drag.Rotate -> {
                                    val b = startBounds!!
                                    val a0 = Math.toDegrees(atan2((startF.y - b.centerY()).toDouble(), (startF.x - b.centerX()).toDouble()))
                                    val a1 = Math.toDegrees(atan2((f.y - b.centerY()).toDouble(), (f.x - b.centerX()).toDouble()))
                                    var d = (a1 - a0).toFloat()
                                    // Sticks to straight angles (every 15°) when close.
                                    val near = (d / 15f).roundToInt() * 15f
                                    if (kotlin.math.abs(d - near) < 3f) d = near
                                    vm.rotateSelectedLive(original, d)
                                }
                                else -> {}
                            }
                            ch.consume()
                        }
                    } while (ev.changes.any { it.pressed })
                    guides = null
                    if (!moved && mode != Drag.Pinch) {
                        // A tap: select what is under the finger (inside the selected group, its part), or nothing.
                        val now = System.currentTimeMillis()
                        vm.select(hitId)
                        lastTap = now
                    }
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val fw = frame.w * s; val fh = frame.h * s
            // The frame: a checkerboard when it has no background, so see-through parts are visible.
            if (frame.background == null) {
                val cell = 12.dp.toPx()
                val cols = (fw / cell).toInt() + 1; val rows = (fh / cell).toInt() + 1
                drawRect(Color.White, origin, Size(fw, fh))
                for (r in 0 until rows) for (c in 0 until cols) if ((r + c) % 2 == 0) {
                    val x = origin.x + c * cell; val y = origin.y + r * cell
                    drawRect(Color(0xFFE6E6E6), Offset(x, y), Size(min(cell, origin.x + fw - x), min(cell, origin.y + fh - y)))
                }
            }
        }
        bitmap?.let { bmp ->
            androidx.compose.foundation.Image(
                bmp, "Design", contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
                modifier = Modifier
                    .offset { IntOffset(origin.x.roundToInt(), origin.y.roundToInt()) }
                    .then(with(density) { Modifier.size((frame.w * s).toDp(), (frame.h * s).toDp()) })
                    .privatePhoto(),
            )
        }
        Canvas(Modifier.fillMaxSize()) {
            // Frame edge.
            drawRect(Color(0x33000000), origin, Size(frame.w * s, frame.h * s), style = Stroke(1.dp.toPx()))
            // Guides while something snaps.
            guides?.let { g ->
                val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
                g.guidesX.forEach { x -> val p = toScreen(x, 0f).x; drawLine(Color(0xFF111111), Offset(p, 0f), Offset(p, size.height.toFloat()), 1.5f, pathEffect = dash) }
                g.guidesY.forEach { y -> val p = toScreen(0f, y).y; drawLine(Color(0xFF111111), Offset(0f, p), Offset(size.width.toFloat(), p), 1.5f, pathEffect = dash) }
            }
            // The selection: a box readable on any colour (white line over a dark one), round handles, rotate knob.
            selBounds?.let { b ->
                val tl = toScreen(b.left, b.top); val br = toScreen(b.right, b.bottom)
                drawRect(Color(0xCC000000), tl, Size(br.x - tl.x, br.y - tl.y), style = Stroke(3.dp.toPx()))
                drawRect(Color.White, tl, Size(br.x - tl.x, br.y - tl.y), style = Stroke(1.5.dp.toPx()))
                val top = Offset((tl.x + br.x) / 2f, tl.y)
                val knob = Offset(top.x, top.y - rotateGap)
                drawLine(Color.White, top, knob, 1.5.dp.toPx())
                listOf(tl, Offset(br.x, tl.y), br, Offset(tl.x, br.y), knob).forEach { p ->
                    drawCircle(Color(0xCC000000), 8.dp.toPx(), p)
                    drawCircle(Color.White, 6.5.dp.toPx(), p)
                }
            }
        }
    }
}
