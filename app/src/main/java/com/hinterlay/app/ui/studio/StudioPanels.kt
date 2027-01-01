package com.hinterlay.app.ui.studio

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.AlignHorizontalLeft
import androidx.compose.material.icons.automirrored.outlined.AlignHorizontalRight
import androidx.compose.material.icons.outlined.AlignHorizontalCenter
import androidx.compose.material.icons.outlined.AlignVerticalBottom
import androidx.compose.material.icons.outlined.AlignVerticalCenter
import androidx.compose.material.icons.outlined.AlignVerticalTop
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Hexagon
import androidx.compose.material.icons.outlined.HorizontalRule
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.hinterlay.app.cloud.privatePhoto
import com.hinterlay.app.studio.Align
import com.hinterlay.app.studio.BoolOp
import com.hinterlay.app.studio.Effect
import com.hinterlay.app.studio.EffectKind
import com.hinterlay.app.studio.Fill
import com.hinterlay.app.studio.FillKind
import com.hinterlay.app.studio.Frame
import com.hinterlay.app.studio.FramePreset
import com.hinterlay.app.studio.Node
import com.hinterlay.app.studio.NodeKind
import com.hinterlay.app.studio.Stroke
import com.hinterlay.app.studio.StrokeAlign
import com.hinterlay.app.studio.StudioViewModel
import com.hinterlay.app.studio.TextAlign
import com.hinterlay.app.ui.components.Chip
import com.hinterlay.app.ui.findActivity
import com.hinterlay.app.ui.components.LabeledSlider
import com.hinterlay.app.ui.components.PrimaryButton
import com.hinterlay.app.ui.components.SecondaryButton
import com.hinterlay.app.ui.components.SwitchRow
import com.hinterlay.app.ui.components.TonalButton
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun ToolPanel(tool: Tool, vm: StudioViewModel, sel: List<Node>, frame: Frame, onDone: () -> Unit, onTool: (Tool) -> Unit) {
    val n = sel.firstOrNull()
    val key = tool.name + sel.joinToString { it.id.toString() }
    val used = remember(frame) { frame.nodes.flatMap { it.flatten() }.flatMap { it.fills }.filter { it.kind == FillKind.Solid }.map { it.color } }
    val pickImage = pictureLauncher(vm)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (tool) {
            Tool.Add -> AddPanel(vm, onDone, pickImage)
            Tool.Frame -> FramePanel(vm, frame, used)
            Tool.Text -> if (n != null) OutlinedTextField(
                value = n.text, onValueChange = { t -> vm.tweak(key) { vm.fitText(it.copy(text = t)) } },
                label = { Text("Words") }, modifier = Modifier.fillMaxWidth().privatePhoto(), minLines = 1, maxLines = 4,
            ).also {
                LabeledSlider("Size", n.fontSize, 8f..600f, "${n.fontSize.roundToInt()}") { v -> vm.tweak("$key-size") { vm.fitText(it.copy(fontSize = v)) } }
                LabeledSlider("Letter spacing", n.spacing, -0.1f..0.5f, "%.2f".format(n.spacing)) { v -> vm.tweak("$key-sp") { vm.fitText(it.copy(spacing = v)) } }
                LabeledSlider("Line height", n.lineHeight, 0.7f..2.2f, "%.2f".format(n.lineHeight)) { v -> vm.tweak("$key-lh") { vm.fitText(it.copy(lineHeight = v)) } }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextAlign.entries.forEach { a -> Chip(n.align == a, { vm.editSelected { it.copy(align = a) } }, { Text(a.name) }) }
                    listOf(400 to "Regular", 700 to "Bold", 900 to "Black").forEach { (w, l) -> Chip(n.weight == w, { vm.editSelected { vm.fitText(it.copy(weight = w)) } }, { Text(l) }) }
                }
            }
            Tool.Font -> if (n != null) com.hinterlay.app.ui.components.FontPicker(n.font, n.text.lineSequence().firstOrNull().orEmpty().take(14).ifBlank { "Aa" }, onPick = { f -> vm.editSelected { vm.fitText(it.copy(font = f)) } })
            Tool.Fill -> if (n != null) FillPanel(n, key, vm, used, pickImage)
            Tool.Picture -> {
                Text("Put a picture inside this shape. It fills the shape and is cut to its outline.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton("Choose picture", onClick = { pickImage(PickTarget.IntoShape) })
                    SecondaryButton("Subject only", onClick = { pickImage(PickTarget.IntoShapeCutOut) })
                }
            }
            Tool.Stroke -> if (n != null) StrokePanel(n, key, vm, used)
            Tool.Corners -> if (n != null) CornersPanel(n, key, vm)
            Tool.Shape -> if (n != null) ShapePanel(n, key, vm)
            Tool.Effects -> if (n != null) EffectsPanel(n, key, vm)
            Tool.Opacity -> if (n != null) LabeledSlider("Opacity", n.opacity, 0f..1f, "${(n.opacity * 100).roundToInt()}%") { v -> vm.tweak(key) { it.copy(opacity = v) } }
            Tool.Position -> if (n != null) PositionPanel(n, vm)
            Tool.Arrange -> ArrangePanel(vm, sel)
            Tool.Align -> AlignPanel(vm, sel.size)
            Tool.Combine -> CombinePanel(vm, null, onDone)
            Tool.Boolean -> if (n != null) CombinePanel(vm, n, onDone)
            else -> {}
        }
    }
}

enum class PickTarget { New, NewCutOut, IntoShape, IntoShapeCutOut }

/** One photo picker for the whole Studio; the target says where the picture goes. */
@Composable
private fun pictureLauncher(vm: StudioViewModel): (PickTarget) -> Unit {
    var target by remember { mutableStateOf(PickTarget.New) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.addImage(uri, cutOut = target == PickTarget.NewCutOut || target == PickTarget.IntoShapeCutOut,
            intoSelected = target == PickTarget.IntoShape || target == PickTarget.IntoShapeCutOut)
    }
    return { t -> target = t; launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddPanel(vm: StudioViewModel, onDone: () -> Unit, pick: (PickTarget) -> Unit) {
    val items = listOf<Triple<String, ImageVector, () -> Unit>>(
        Triple("Rectangle", Icons.Outlined.CheckBoxOutlineBlank) { vm.addShape(NodeKind.Rect) },
        Triple("Circle", Icons.Outlined.Circle) { vm.addShape(NodeKind.Ellipse) },
        Triple("Line", Icons.Outlined.HorizontalRule) { vm.addShape(NodeKind.Line) },
        Triple("Polygon", Icons.Outlined.Hexagon) { vm.addShape(NodeKind.Polygon) },
        Triple("Star", Icons.Outlined.StarOutline) { vm.addShape(NodeKind.Star) },
        Triple("Text", Icons.Outlined.TextFields) { vm.addText() },
        Triple("Picture", Icons.Outlined.Image) { pick(PickTarget.New) },
        Triple("Subject cut-out", Icons.Outlined.ContentCut) { pick(PickTarget.NewCutOut) },
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.forEach { (label, icon, act) -> Tile(label, icon) { act(); onDone() } }
    }
    Text("Start from", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 14.dp, bottom = 8.dp))
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        com.hinterlay.app.studio.Starters.Kind.entries.forEach { k -> StarterTile(k) { vm.addStarter(k); onDone() } }
    }
}

/** A ready-made design, drawn small with the real renderer so the tile shows exactly what gets added. */
@Composable
private fun StarterTile(kind: com.hinterlay.app.studio.Starters.Kind, onClick: () -> Unit) {
    val preview = remember(kind) {
        val frame = com.hinterlay.app.studio.Starters.build(kind, 1L).first
        com.hinterlay.app.studio.StudioRender.renderFrame(frame, 180f / maxOf(frame.w, frame.h)).asImageBitmap()
    }
    Column(Modifier.width(104.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(104.dp).clip(RoundedCornerShape(12.dp)).checker().border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)).padding(6.dp), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.Image(preview, kind.label, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Fit)
        }
        Text(kind.label, style = MaterialTheme.typography.labelMedium, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun Tile(label: String, icon: ImageVector, onClick: () -> Unit) {
    Column(
        Modifier.width(76.dp).border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, Modifier.size(26.dp))
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FramePanel(vm: StudioViewModel, frame: Frame, used: List<Int>) {
    Text("This frame is one design. Its name is how you find it in your videos and photos.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text("Size", style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FramePreset.entries.forEach { p -> Chip(frame.w == p.w && frame.h == p.h, { vm.resizeFrame(p) }, { Text(p.label) }) }
    }
    Text("Background", style = MaterialTheme.typography.labelLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip(frame.background != null, { if (frame.background == null) vm.setBackground(Fill(color = 0xFFFFFFFF.toInt())) }, { Text("Colour") })
        Chip(frame.background == null, { vm.setBackground(null) }, { Text("See-through") })
    }
    frame.background?.let { bg -> ColorPicker(bg.color, used) { c -> vm.tweakFrame("bg") { it.copy(background = bg.copy(color = c)) } } }
    Text("New frame", style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FramePreset.entries.forEach { p -> Chip(false, { vm.addFrame(p) }, { Text("+ ${p.label}") }) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TonalButton("Duplicate frame", onClick = vm::duplicateFrame)
        SecondaryButton("Delete frame", onClick = vm::deleteFrame, enabled = vm.ui.value.doc.frames.size > 1)
    }
}

@Composable
private fun FillPanel(n: Node, key: String, vm: StudioViewModel, used: List<Int>, pick: (PickTarget) -> Unit) {
    val f = n.fills.firstOrNull()
    var editing by remember { mutableIntStateOf(0) } // gradient: 0 = first colour, 1 = second
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip(f == null, { vm.editSelected { it.copy(fills = emptyList()) } }, { Text("None") })
        Chip(f?.kind == FillKind.Solid, { vm.editSelected { it.copy(fills = listOf((f ?: Fill()).copy(kind = FillKind.Solid, image = null))) } }, { Text("Colour") })
        Chip(f?.kind == FillKind.Linear, { vm.editSelected { it.copy(fills = listOf((f ?: Fill()).copy(kind = FillKind.Linear, image = null))) } }, { Text("Gradient") })
        Chip(f?.kind == FillKind.Radial, { vm.editSelected { it.copy(fills = listOf((f ?: Fill()).copy(kind = FillKind.Radial, image = null))) } }, { Text("Radial") })
        Chip(f?.kind == FillKind.Image, { pick(PickTarget.IntoShape) }, { Text("Picture") })
    }
    if (f == null || f.kind == FillKind.Image) return
    if (f.kind != FillKind.Solid) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Colours", style = MaterialTheme.typography.labelLarge)
            Swatch(f.color, editing == 0, 34) { editing = 0 }
            Swatch(f.color2, editing == 1, 34) { editing = 1 }
        }
        if (f.kind == FillKind.Linear) LabeledSlider("Direction", f.angle, 0f..360f, "${f.angle.roundToInt()}°") { v -> vm.tweak("$key-ang") { it.copy(fills = listOf(f.copy(angle = v))) } }
    }
    val c = if (f.kind != FillKind.Solid && editing == 1) f.color2 else f.color
    ColorPicker(c, used) { nc -> vm.tweak("$key-col$editing") { it.copy(fills = listOf(if (f.kind != FillKind.Solid && editing == 1) f.copy(color2 = nc) else f.copy(color = nc))) } }
}

@Composable
private fun StrokePanel(n: Node, key: String, vm: StudioViewModel, used: List<Int>) {
    val s = n.stroke
    SwitchRow("Outline", s != null, { on -> vm.editSelected { it.copy(stroke = if (on) Stroke(color = 0xFF111111.toInt(), width = 6f) else null) } })
    if (s == null) return
    LabeledSlider("Width", s.width, 0.5f..80f, "${s.width.roundToInt()} px") { v -> vm.tweak("$key-w") { it.copy(stroke = s.copy(width = v)) } }
    if (n.kind != NodeKind.Line) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StrokeAlign.entries.forEach { a -> Chip(s.align == a, { vm.editSelected { it.copy(stroke = s.copy(align = a)) } }, { Text(a.name) }) }
    }
    LabeledSlider("Dashes", s.dash, 0f..80f, if (s.dash <= 0f) "Solid" else "${s.dash.roundToInt()}") { v -> vm.tweak("$key-d") { it.copy(stroke = s.copy(dash = v)) } }
    SwitchRow("Round ends", s.round, { r -> vm.editSelected { it.copy(stroke = s.copy(round = r)) } })
    ColorPicker(s.color, used) { c -> vm.tweak("$key-c") { it.copy(stroke = s.copy(color = c)) } }
}

@Composable
private fun CornersPanel(n: Node, key: String, vm: StudioViewModel) {
    var each by remember { mutableStateOf(n.radii.distinct().size > 1) }
    val max = minOf(n.w, n.h) / 2f
    SwitchRow("Each corner on its own", each, { each = it })
    if (!each) LabeledSlider("Corners", n.radii[0], 0f..max, "${n.radii[0].roundToInt()}") { v -> vm.tweak("$key-all") { it.copy(radii = List(4) { v }) } }
    else listOf("Top left", "Top right", "Bottom right", "Bottom left").forEachIndexed { i, l ->
        LabeledSlider(l, n.radii[i], 0f..max, "${n.radii[i].roundToInt()}", icon = null) { v -> vm.tweak("$key-$i") { it.copy(radii = it.radii.toMutableList().also { r -> r[i] = v }) } }
    }
}

@Composable
private fun ShapePanel(n: Node, key: String, vm: StudioViewModel) {
    when (n.kind) {
        NodeKind.Polygon -> LabeledSlider("Sides", n.sides.toFloat(), 3f..12f, "${n.sides}") { v -> vm.tweak(key) { it.copy(sides = v.roundToInt()) } }
        NodeKind.Star -> {
            LabeledSlider("Points", n.sides.toFloat(), 3f..16f, "${n.sides}") { v -> vm.tweak(key) { it.copy(sides = v.roundToInt()) } }
            LabeledSlider("Inner size", n.inner, 0.1f..0.95f, "${(n.inner * 100).roundToInt()}%") { v -> vm.tweak("$key-in") { it.copy(inner = v) } }
        }
        NodeKind.Line -> SwitchRow("Arrow at the end", n.arrowEnd, { a -> vm.editSelected { it.copy(arrowEnd = a) } })
        else -> {}
    }
}

@Composable
private fun EffectsPanel(n: Node, key: String, vm: StudioViewModel) {
    fun has(k: EffectKind) = n.effects.firstOrNull { it.kind == k }
    fun toggle(k: EffectKind, on: Boolean, make: () -> Effect) =
        vm.editSelected { it.copy(effects = it.effects.filterNot { e -> e.kind == k } + if (on) listOf(make()) else emptyList()) }
    fun change(k: EffectKind, tag: String, f: (Effect) -> Effect) =
        vm.tweak("$key-$tag") { it.copy(effects = it.effects.map { e -> if (e.kind == k) f(e) else e }) }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TonalButton("Glass", onClick = vm::makeGlass)
        SecondaryButton("Glow", onClick = { toggle(EffectKind.Shadow, true) { Effect(EffectKind.Shadow, color = 0xCCFFFFFF.toInt(), dx = 0f, dy = 0f, radius = 40f) } })
        SecondaryButton("Soft shadow", onClick = { toggle(EffectKind.Shadow, true) { Effect(EffectKind.Shadow) } })
    }
    val shadow = has(EffectKind.Shadow)
    SwitchRow("Shadow or glow", shadow != null, { on -> toggle(EffectKind.Shadow, on) { Effect(EffectKind.Shadow) } })
    if (shadow != null) {
        LabeledSlider("Softness", shadow.radius, 0f..120f, "${shadow.radius.roundToInt()}", icon = null) { v -> change(EffectKind.Shadow, "sr") { it.copy(radius = v) } }
        LabeledSlider("Across", shadow.dx, -80f..80f, "${shadow.dx.roundToInt()}", icon = null) { v -> change(EffectKind.Shadow, "sx") { it.copy(dx = v) } }
        LabeledSlider("Down", shadow.dy, -80f..80f, "${shadow.dy.roundToInt()}", icon = null) { v -> change(EffectKind.Shadow, "sy") { it.copy(dy = v) } }
        ColorPicker(shadow.color, emptyList()) { c -> change(EffectKind.Shadow, "sc") { it.copy(color = c) } }
    }
    val blur = has(EffectKind.Blur)
    SwitchRow("Blur", blur != null, { on -> toggle(EffectKind.Blur, on) { Effect(EffectKind.Blur, radius = 12f) } })
    if (blur != null) LabeledSlider("Blur amount", blur.radius, 0f..120f, "${blur.radius.roundToInt()}", icon = null) { v -> change(EffectKind.Blur, "b") { it.copy(radius = v) } }
    val bg = has(EffectKind.BackgroundBlur)
    SwitchRow("Blur what's behind", bg != null, { on -> toggle(EffectKind.BackgroundBlur, on) { Effect(EffectKind.BackgroundBlur, radius = 36f) } })
    if (bg != null) LabeledSlider("Frost", bg.radius, 0f..120f, "${bg.radius.roundToInt()}", icon = null) { v -> change(EffectKind.BackgroundBlur, "bb") { it.copy(radius = v) } }
    val noise = has(EffectKind.Noise)
    SwitchRow("Noise", noise != null, { on -> toggle(EffectKind.Noise, on) { Effect(EffectKind.Noise, amount = 0.2f) } })
    if (noise != null) LabeledSlider("Grain", noise.amount, 0f..1f, "${(noise.amount * 100).roundToInt()}%", icon = null) { v -> change(EffectKind.Noise, "n") { it.copy(amount = v) } }
}

@Composable
private fun PositionPanel(n: Node, vm: StudioViewModel) {
    @Composable
    fun Num(label: String, v: Float, mod: Modifier, set: (Float) -> Unit) {
        var text by remember(v) { mutableStateOf(v.roundToInt().toString()) }
        OutlinedTextField(text, { t -> text = t.filter { it.isDigit() || it == '-' }.take(6); text.toFloatOrNull()?.let(set) },
            label = { Text(label) }, singleLine = true, modifier = mod, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Num("X", n.x, Modifier.weight(1f)) { vm.setNodeRect(n.id, it, null, null, null) }
        Num("Y", n.y, Modifier.weight(1f)) { vm.setNodeRect(n.id, null, it, null, null) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Num("Width", n.w, Modifier.weight(1f)) { vm.setNodeRect(n.id, null, null, it, null) }
        Num("Height", n.h, Modifier.weight(1f)) { vm.setNodeRect(n.id, null, null, null, it) }
    }
    if (!n.isContainer) LabeledSlider("Rotation", n.rotation, 0f..360f, "${n.rotation.roundToInt()}°") { v -> vm.tweak("rot${n.id}") { it.copy(rotation = v) } }
    // Nudge pad: one pixel at a time, for the last bit of precision.
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Nudge", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(end = 8.dp))
        listOf("←" to (-1f to 0f), "→" to (1f to 0f), "↑" to (0f to -1f), "↓" to (0f to 1f)).forEach { (l, d) ->
            SecondaryButton(l, onClick = { vm.nudge(d.first, d.second) })
        }
    }
}

@Composable
private fun ArrangePanel(vm: StudioViewModel, sel: List<Node>) {
    val one = sel.singleOrNull()
    if (one != null) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TonalButton("To front", onClick = { vm.arrange(Int.MAX_VALUE) })
        SecondaryButton("Forward", onClick = { vm.arrange(1) })
        SecondaryButton("Backward", onClick = { vm.arrange(-1) })
        TonalButton("To back", onClick = { vm.arrange(Int.MIN_VALUE) })
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (sel.size > 1) TonalButton("Group", onClick = { vm.group() })
        if (one?.isContainer == true) TonalButton("Ungroup", onClick = vm::ungroup)
        SecondaryButton(if (sel.all { it.locked }) "Unlock" else "Lock", onClick = { val lock = !sel.all { it.locked }; vm.editSelected { it.copy(locked = lock) }; if (lock) vm.select(null) })
        SecondaryButton("Flip across", onClick = { vm.editSelected { it.copy(rotation = (360f - it.rotation) % 360f) } })
    }
    AlignPanel(vm, sel.size)
}

@Composable
private fun AlignPanel(vm: StudioViewModel, count: Int) {
    Text(if (count > 1) "Line up with each other" else "Line up with the frame", style = MaterialTheme.typography.labelLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(
            Icons.AutoMirrored.Outlined.AlignHorizontalLeft to Align.Left, Icons.Outlined.AlignHorizontalCenter to Align.CenterH,
            Icons.AutoMirrored.Outlined.AlignHorizontalRight to Align.Right, Icons.Outlined.AlignVerticalTop to Align.Top,
            Icons.Outlined.AlignVerticalCenter to Align.CenterV, Icons.Outlined.AlignVerticalBottom to Align.Bottom,
        ).forEach { (icon, a) -> IconButton(onClick = { vm.align(a) }) { Icon(icon, a.name) } }
    }
    if (count >= 3) SecondaryButton("Space evenly", onClick = vm::distribute)
}

/** The four ways to combine shapes, each with a small picture. [current] = the boolean being changed. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CombinePanel(vm: StudioViewModel, current: Node?, onDone: () -> Unit) {
    Text(if (current == null) "Make one shape from the selected ones. The pieces stay editable." else "How the pieces are combined", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BoolOp.entries.forEach { op ->
            val on = current?.op == op
            Column(
                Modifier.width(96.dp).border(if (on) 2.dp else 1.dp, if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                    .clickable { if (current == null) { vm.group(op); onDone() } else vm.edit(current.id) { it.copy(op = op, name = op.label) } }
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BoolPicture(op)
                Spacer(Modifier.height(4.dp))
                Text(op.label, style = MaterialTheme.typography.labelSmall, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Text(op.figma, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
    if (current != null) SecondaryButton("Take apart", onClick = { vm.ungroup(); onDone() })
    else TonalButton("Just group them", onClick = { vm.group(); onDone() })
}

/** Two overlapping circles drawn with the real path operation, so the picture always matches the result. */
@Composable
private fun BoolPicture(op: BoolOp) {
    val ink = MaterialTheme.colorScheme.onSurface
    Canvas(Modifier.size(40.dp)) {
        val r = size.minDimension * 0.3f
        val a = android.graphics.Path().apply { addCircle(size.width * 0.38f, size.height / 2f, r, android.graphics.Path.Direction.CW) }
        val b = android.graphics.Path().apply { addCircle(size.width * 0.62f, size.height / 2f, r, android.graphics.Path.Direction.CW) }
        val res = android.graphics.Path(a).apply {
            op(b, when (op) { BoolOp.Union -> android.graphics.Path.Op.UNION; BoolOp.Subtract -> android.graphics.Path.Op.DIFFERENCE; BoolOp.Intersect -> android.graphics.Path.Op.INTERSECT; BoolOp.Exclude -> android.graphics.Path.Op.XOR })
        }
        drawContext.canvas.nativeCanvas.apply {
            drawPath(a, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style = android.graphics.Paint.Style.STROKE; strokeWidth = 1.5f; color = ink.copy(alpha = 0.35f).toArgbInt() })
            drawPath(b, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style = android.graphics.Paint.Style.STROKE; strokeWidth = 1.5f; color = ink.copy(alpha = 0.35f).toArgbInt() })
            drawPath(res, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = ink.toArgbInt() })
        }
    }
}

private fun Color.toArgbInt(): Int = android.graphics.Color.argb((alpha * 255).roundToInt(), (red * 255).roundToInt(), (green * 255).roundToInt(), (blue * 255).roundToInt())

// ---- Layers ------------------------------------------------------------------------------------------------

/** Every layer, top first, with eye / lock, up / down, rename on long-press. Groups show their parts indented. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LayersSheet(vm: StudioViewModel, onDismiss: () -> Unit) {
    val ui by vm.ui.collectAsState()
    var renaming by remember { mutableStateOf<Node?>(null) }
    val rows = remember(ui.frame) {
        buildList {
            fun walk(list: List<Node>, depth: Int) { list.asReversed().forEach { n -> add(n to depth); if (n.isContainer) walk(n.children, depth + 1) } }
            walk(ui.frame.nodes, 0)
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 0.dp) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Text("Layers", style = MaterialTheme.typography.titleLarge)
            Text("Top of the list is in front. Tap to select, hold to rename.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            if (rows.isEmpty()) Text("Nothing here yet. Add a shape, text or picture.", style = MaterialTheme.typography.bodyMedium)
            LazyColumn(Modifier.height(380.dp)) {
                items(rows, key = { it.first.id }) { (n, depth) ->
                    val selected = n.id in ui.selection
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 2.dp)
                            .border(if (selected) 1.5.dp else 0.dp, if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent, RoundedCornerShape(12.dp))
                            .combinedClick(onClick = { vm.select(n.id) }, onLongClick = { renaming = n })
                            .padding(start = (12 + depth * 18).dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(kindIcon(n), null, Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(n.name.ifBlank { n.kind.name }, Modifier.weight(1f).privatePhoto(), maxLines = 1)
                        IconButton(onClick = { vm.edit(n.id) { it.copy(visible = !it.visible) } }) { Icon(if (n.visible) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff, "Show or hide") }
                        IconButton(onClick = { vm.edit(n.id) { it.copy(locked = !it.locked) } }) { Icon(if (n.locked) Icons.Outlined.Lock else Icons.Outlined.LockOpen, "Lock") }
                        IconButton(onClick = { vm.select(n.id); vm.arrange(1) }) { Icon(Icons.Outlined.ArrowUpward, "Up") }
                        IconButton(onClick = { vm.select(n.id); vm.arrange(-1) }) { Icon(Icons.Outlined.ArrowDownward, "Down") }
                    }
                }
            }
        }
    }
    renaming?.let { n -> RenameDialog(n.name) { name -> renaming = null; if (name != null) vm.rename(n.id, name) } }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun Modifier.combinedClick(onClick: () -> Unit, onLongClick: () -> Unit) =
    this.then(Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick))

private fun kindIcon(n: Node): ImageVector = when (n.kind) {
    NodeKind.Rect -> if (n.fills.firstOrNull()?.kind == FillKind.Image) Icons.Outlined.Image else Icons.Outlined.CheckBoxOutlineBlank
    NodeKind.Ellipse -> Icons.Outlined.Circle
    NodeKind.Line -> Icons.Outlined.HorizontalRule
    NodeKind.Polygon -> Icons.Outlined.Hexagon
    NodeKind.Star -> Icons.Outlined.StarOutline
    NodeKind.Text -> Icons.Outlined.TextFields
    NodeKind.Group -> Tool.Arrange.icon
    NodeKind.Boolean -> Tool.Boolean.icon
}

@Composable
fun RenameDialog(current: String, onDone: (String?) -> Unit) {
    var text by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(current, androidx.compose.ui.text.TextRange(0, current.length))) }
    com.hinterlay.app.ui.components.AlertDialog(
        onDismissRequest = { onDone(null) },
        title = { Text("Name") },
        text = { OutlinedTextField(text, { text = it }, singleLine = true, modifier = Modifier.fillMaxWidth().privatePhoto()) },
        confirmButton = { PrimaryButton("Save", onClick = { onDone(text.text) }) },
        dismissButton = { com.hinterlay.app.ui.components.SubtleButton("Cancel", onClick = { onDone(null) }) },
    )
}

// ---- Export --------------------------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportSheet(vm: StudioViewModel, frame: Frame, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var format by remember { mutableStateOf(if (frame.background == null) com.hinterlay.app.studio.ExportFormat.PNG else com.hinterlay.app.studio.ExportFormat.JPG) }
    var scale by remember { mutableStateOf(2f) }
    var busy by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf<String?>(null) }
    val svg = format == com.hinterlay.app.studio.ExportFormat.SVG
    val (mark, setMark) = com.hinterlay.app.ui.components.rememberMarkToggle()
    fun run(share: Boolean) {
        val go = {
            busy = true
            scope.launch {
                val file = vm.export(scale, format, mark)
                if (file == null) { busy = false; done = "Couldn't make the file. Please try again."; return@launch }
                if (share) context.startActivity(vm.shareIntent(file, format))
                else done = vm.saveOut(file, format)?.let { "Saved to $it." } ?: "Couldn't save the file."
                busy = false
            }
        }
        val activity = context.findActivity()
        if (activity == null || !com.hinterlay.app.ads.AdsManager.showExportInterstitial(activity) { go() }) go()
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 0.dp) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Export ${frame.name}", style = MaterialTheme.typography.titleLarge, modifier = Modifier.privatePhoto())
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                com.hinterlay.app.studio.ExportFormat.entries.forEach { f -> Chip(format == f, { format = f; done = null }, { Text(f.label) }) }
            }
            if (svg) Text(
                "Sharp at any size. Opens in Figma, Illustrator, Inkscape and browsers. Text is kept as outlines, so it looks the same everywhere but can't be retyped there.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            ) else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1f, 2f, 3f, 4f).forEach { k -> Chip(scale == k, { scale = k }, { Text("${k.roundToInt()}x") }) }
                }
                Text("${(frame.w * scale).roundToInt()} × ${(frame.h * scale).roundToInt()} px", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            com.hinterlay.app.ui.components.SwitchRow(
                title = "Made with Hinterlay mark",
                subtitle = "A small corner mark that helps friends find the app",
                checked = mark,
                onCheckedChange = setMark,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton(if (busy) "Making…" else if (svg) "Save to Downloads" else "Save to gallery", onClick = { run(false) }, enabled = !busy)
                SecondaryButton("Share", onClick = { run(true) }, enabled = !busy)
            }
            done?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}
