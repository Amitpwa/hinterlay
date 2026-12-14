package com.hinterlay.app.ui.video

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hinterlay.app.audio.Music
import com.hinterlay.app.editor.FontChoice
import com.hinterlay.app.editor.TextMaterial
import com.hinterlay.app.export.Exporter
import com.hinterlay.app.render.Compositor
import com.hinterlay.app.ui.components.Chip
import com.hinterlay.app.ui.components.EmptyState
import com.hinterlay.app.ui.components.HairlineProgress
import com.hinterlay.app.ui.components.LabeledSlider
import com.hinterlay.app.ui.components.PrimaryButton
import com.hinterlay.app.ui.components.SecondaryButton
import com.hinterlay.app.ui.components.SubtleButton
import com.hinterlay.app.ui.components.SwitchRow
import com.hinterlay.app.ui.findActivity
import com.hinterlay.app.ui.safeStart
import com.hinterlay.app.video.Easing
import com.hinterlay.app.video.KEY_SNAP_MS
import com.hinterlay.app.video.PathShape
import com.hinterlay.app.video.TextAnim
import com.hinterlay.app.video.Transition
import com.hinterlay.app.video.VideoClip
import com.hinterlay.app.video.VideoExport
import com.hinterlay.app.video.VideoRatio
import com.hinterlay.app.video.VideoText

private enum class Panel { NONE, TEXT, STYLE, MOTION, KEYS, BEND, SPEED, VOLUME, TRANSITION, RATIO, MUSIC }

/**
 * The video editor. Text behind people is the heart of it: every text sits behind the people in the
 * video by default (switch per text), and can be animated with keyframes on position (along a curved
 * or straight path), size, rotation, opacity, bend and spacing, each key with its own easing, plus
 * one-tap enter / exit motions. Clips can be trimmed, split, sped up, reordered and joined with
 * transitions; music and the clips' own sound are mixed into the export.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoEditorScreen(draftId: String?, onBack: () -> Unit) {
    // The editor lives only while this screen is shown: leaving it saves the draft and frees the preview,
    // and the next visit (a new video, or another draft) starts clean.
    val owner = remember { object : androidx.lifecycle.ViewModelStoreOwner { override val viewModelStore = androidx.lifecycle.ViewModelStore() } }
    androidx.compose.runtime.DisposableEffect(owner) { onDispose { owner.viewModelStore.clear() } }
    val app = LocalContext.current.applicationContext as android.app.Application
    val vm: VideoEditorViewModel = viewModel(viewModelStoreOwner = owner, factory = videoEditorFactory(app, draftId))
    androidx.compose.runtime.CompositionLocalProvider(androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner provides owner) {
        VideoEditorContent(vm, onBack)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VideoEditorContent(vm: VideoEditorViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val project by vm.project.collectAsState()
    val playhead by vm.playhead.collectAsState()
    val playing by vm.playing.collectAsState()
    val selection by vm.selection.collectAsState()
    val frame by vm.frame.collectAsState()
    @Suppress("UNUSED_VARIABLE") val frameVersion by vm.frameVersion.collectAsState() // redraw on every new frame
    val canUndo by vm.canUndo.collectAsState()
    val canRedo by vm.canRedo.collectAsState()
    val exportState by vm.export.collectAsState()
    val busy by vm.busy.collectAsState()
    var panel by remember { mutableStateOf(Panel.NONE) }
    var msPerDp by remember { mutableFloatStateOf(16f) }
    var showExportSheet by remember { mutableStateOf(false) }

    BackHandler {
        when {
            panel != Panel.NONE -> panel = Panel.NONE
            selection != Selection.None -> vm.select(Selection.None)
            else -> { vm.pause(); onBack() }
        }
    }

    val clipPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { uris: List<Uri> -> if (uris.isNotEmpty()) vm.addClips(uris) }
    val pickClips = { clipPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) }
    // A new video starts by choosing its clips.
    var askedForClips by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) { if (vm.isNew && !askedForClips && project.clips.isEmpty()) { askedForClips = true; pickClips() } }
    val musicPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.pickedMusic(uri, "Your song")
    }
    // Read from the live project so panels refresh after every edit.
    val selText = (selection as? Selection.Text)?.let { s -> project.texts.firstOrNull { it.id == s.id } }
    val selClip = (selection as? Selection.Clip)?.let { s -> project.clips.firstOrNull { it.id == s.id } }
    if (selection == Selection.None && panel !in setOf(Panel.RATIO, Panel.MUSIC, Panel.NONE)) panel = Panel.NONE

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Video", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = { IconButton(onClick = { vm.pause(); onBack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    IconButton(onClick = vm::undo, enabled = canUndo) { Icon(Icons.AutoMirrored.Filled.Undo, "Undo") }
                    IconButton(onClick = vm::redo, enabled = canRedo) { Icon(Icons.AutoMirrored.Filled.Redo, "Redo") }
                    PrimaryButton(text = "Export", enabled = project.clips.isNotEmpty(), onClick = { vm.pause(); showExportSheet = true }, modifier = Modifier.padding(end = 12.dp))
                },
            )
        },
    ) { padding ->
        if (project.clips.isEmpty()) {
            EmptyState(
                title = "Make a video",
                body = "Add your clips, then put words behind the people in them. Animate the text with keyframes, add transitions and music.",
                modifier = Modifier.padding(padding),
                actionLabel = busy ?: "Add clips",
                actionIcon = Icons.Outlined.VideoLibrary,
                onAction = pickClips,
            )
            return@Scaffold
        }
        Column(Modifier.padding(padding).fillMaxSize().navigationBarsPadding()) {
            // ---- Preview ----
            Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.aspectRatio(project.ratio.w / project.ratio.h.toFloat()).clip(RoundedCornerShape(14.dp))
                        .background(Color.Black).border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp)),
                ) {
                    frame?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
                    PreviewGestures(vm, project.texts, selText, playhead)
                    selText?.let { MotionPathOverlay(it, playhead) }
                    ProxyBadge(vm, Modifier.align(Alignment.BottomStart).padding(8.dp))
                }
            }
            // ---- Transport ----
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${fmtTime(playhead)} / ${fmtTime(project.durationMs)}", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(start = 8.dp).width(112.dp))
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { vm.seek(0) }) { Icon(Icons.Outlined.SkipPrevious, "To start") }
                Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface).clickable { vm.togglePlay() }, contentAlignment = Alignment.Center) {
                    Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (playing) "Pause" else "Play", tint = MaterialTheme.colorScheme.surface)
                }
                IconButton(onClick = { vm.seek(project.durationMs - 1) }) { Icon(Icons.Outlined.SkipNext, "To end") }
                Spacer(Modifier.weight(1f))
                if (selText != null) KeyframeButton(vm, selText, playhead) else Spacer(Modifier.width(48.dp))
                IconButton(onClick = { msPerDp = (msPerDp * 1.5f).coerceAtMost(80f) }) { Icon(Icons.Outlined.ZoomOut, "Zoom out timeline") }
                IconButton(onClick = { msPerDp = (msPerDp / 1.5f).coerceAtLeast(3f) }) { Icon(Icons.Outlined.ZoomIn, "Zoom in timeline") }
            }
            // ---- Timeline ----
            Box(Modifier.fillMaxWidth().heightIn(max = 150.dp).verticalScroll(rememberScrollState())) {
                VideoTimeline(vm, project, playhead, playing, selection, msPerDp, onTransitionTap = { c -> vm.select(Selection.Clip(c.id)); panel = Panel.TRANSITION })
            }
            // ---- Panel + toolbar ----
            AnimatedVisibility(panel != Panel.NONE) {
                // Capped and scrollable so the preview always stays big enough to work on.
                Box(Modifier.fillMaxWidth().heightIn(max = 210.dp).background(MaterialTheme.colorScheme.surfaceContainerLow).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp)) {
                    PanelContent(panel, vm, selText, selClip, playhead, onPickMusic = { musicPicker.launch(arrayOf("audio/*")) })
                }
            }
            Toolbar(selection, selText, selClip, panel, onPanel = { panel = if (panel == it) Panel.NONE else it }, vm = vm, onAddClips = pickClips)
        }
    }

    if (showExportSheet) ExportSheet(onDismiss = { showExportSheet = false }) { quality ->
        showExportSheet = false
        val activity = context.findActivity()
        // Same revenue rule as photos: a full-screen ad at export (capped), the render runs right after.
        if (activity == null || !com.hinterlay.app.ads.AdsManager.showExportInterstitial(activity) { vm.exportVideo(quality) }) vm.exportVideo(quality)
    }
    ExportDialog(exportState, onDismiss = vm::dismissExport)
}

// ---------------------------------------------------------------------------------------------------------

/** Tap a text to select it; drag to move, pinch to resize, twist to rotate. Edits key the playhead when the text is animated. */
@Composable
private fun PreviewGestures(vm: VideoEditorViewModel, texts: List<VideoText>, selected: VideoText?, playhead: Long) {
    var lastGesture by remember { mutableStateOf(0L) }
    Box(
        Modifier.fillMaxSize()
            .pointerInput(texts, playhead) {
                detectTapGestures { pos ->
                    val layers = texts.mapNotNull { it.layerAt(playhead) }
                    val hit = Compositor.hitTest(layers, size.width, size.height, pos.x, pos.y)
                    vm.select(if (hit != null) Selection.Text(hit) else Selection.None)
                }
            }
            .pointerInput(selected?.id, playhead) {
                val id = selected?.id ?: return@pointerInput
                detectTransformGestures { _, pan, zoom, rotation ->
                    val now = System.currentTimeMillis()
                    val first = now - lastGesture > 400
                    if (first) vm.beginGesture()
                    lastGesture = now
                    val t = vm.text(id) ?: return@detectTransformGestures
                    val (x, y) = t.position.at(playhead)
                    vm.moveText(id, x + pan.x / size.width, y + pan.y / size.height, record = false)
                    if (zoom != 1f) vm.scaleText(id, t.scale.at(playhead) * zoom, record = false)
                    if (rotation != 0f) vm.rotateText(id, t.rotation.at(playhead) + rotation, record = false)
                }
            },
    )
}

/** The text's motion path (dashed) with its keyframe dots, and where it is now. */
@Composable
private fun MotionPathOverlay(t: VideoText, playhead: Long) {
    val ink = Color.White
    Canvas(Modifier.fillMaxSize()) {
        val pts = t.position.samples()
        if (pts.size > 1) {
            for (i in 1 until pts.size) drawLine(ink.copy(alpha = 0.8f), Offset(pts[i - 1].first * size.width, pts[i - 1].second * size.height), Offset(pts[i].first * size.width, pts[i].second * size.height), 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
            t.position.keys.forEach { k ->
                val c = Offset(k.x * size.width, k.y * size.height)
                drawCircle(Color.Black.copy(alpha = 0.5f), 7.dp.toPx(), c); drawCircle(ink, 5.dp.toPx(), c)
            }
        }
        if (t.isActive(playhead)) {
            val (x, y) = t.position.at(playhead)
            val centre = Offset(x * size.width, y * size.height)
            // Selection box, so the text can be found and grabbed even when it sits fully behind a person.
            t.layerAt(playhead)?.let { layer ->
                com.hinterlay.app.render.Compositor.measure(layer, size.width.toInt())?.let { m ->
                    val pad = 6.dp.toPx()
                    val w = m.width + pad * 2; val h = m.height + pad * 2
                    val c = Offset(layer.x * size.width, layer.y * size.height)
                    rotate(layer.rotation, pivot = c) {
                        drawRect(Color.Black.copy(alpha = 0.35f), Offset(c.x - w / 2, c.y - h / 2), Size(w, h), style = Stroke(3.dp.toPx()))
                        drawRect(ink, Offset(c.x - w / 2, c.y - h / 2), Size(w, h), style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f))))
                    }
                }
            }
            drawCircle(ink, 10.dp.toPx(), centre, style = Stroke(2.dp.toPx()))
        }
    }
}

/** ◆: filled when a keyframe sits at the playhead. Tap to add (all properties) or remove. */
@Composable
private fun KeyframeButton(vm: VideoEditorViewModel, t: VideoText, playhead: Long) {
    val onKey = t.keyTimes.any { kotlin.math.abs(it - playhead) <= KEY_SNAP_MS }
    val ink = MaterialTheme.colorScheme.onSurface
    IconButton(onClick = { vm.toggleKeyframe(t.id) }, enabled = t.isActive(playhead)) {
        Canvas(Modifier.size(20.dp)) {
            val r = size.minDimension / 2
            val p = androidx.compose.ui.graphics.Path().apply { moveTo(r, 0f); lineTo(2 * r, r); lineTo(r, 2 * r); lineTo(0f, r); close() }
            if (onKey) drawPath(p, ink) else drawPath(p, ink, style = Stroke(2.dp.toPx()))
        }
    }
}

@Composable
private fun Toolbar(selection: Selection, selText: VideoText?, selClip: VideoClip?, panel: Panel, onPanel: (Panel) -> Unit, vm: VideoEditorViewModel, onAddClips: () -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        when {
            selText != null -> {
                Tool("Edit", Icons.Outlined.Edit, panel == Panel.TEXT) { onPanel(Panel.TEXT) }
                Tool("Style", Icons.Outlined.Palette, panel == Panel.STYLE) { onPanel(Panel.STYLE) }
                Tool("Keyframes", Icons.Outlined.Timeline, panel == Panel.KEYS) { onPanel(Panel.KEYS) }
                Tool("Bend", Icons.Outlined.Gesture, panel == Panel.BEND) { onPanel(Panel.BEND) }
                Tool("In / out", Icons.Outlined.AutoAwesome, panel == Panel.MOTION) { onPanel(Panel.MOTION) }
                Tool(if (selText.style.behindSubject) "Behind" else "In front", Icons.Outlined.PersonOutline, selText.style.behindSubject) {
                    vm.updateText(selText.id) { it.copy(style = it.style.copy(behindSubject = !it.style.behindSubject)) }
                }
                Tool("Copy", Icons.Outlined.ContentCopy, false) { vm.duplicateSelected() }
                Tool("Delete", Icons.Outlined.Delete, false) { vm.deleteSelected() }
            }
            selClip != null -> {
                Tool("Split", Icons.Outlined.ContentCut, false) { vm.splitAtPlayhead() }
                Tool("Speed", Icons.Outlined.Speed, panel == Panel.SPEED) { onPanel(Panel.SPEED) }
                Tool("Volume", Icons.Outlined.VolumeUp, panel == Panel.VOLUME) { onPanel(Panel.VOLUME) }
                Tool("Transition", Icons.Outlined.CompareArrows, panel == Panel.TRANSITION) { onPanel(Panel.TRANSITION) }
                Tool("Earlier", Icons.AutoMirrored.Filled.Undo, false) { vm.moveClip(selClip.id, -1) }
                Tool("Later", Icons.AutoMirrored.Filled.Redo, false) { vm.moveClip(selClip.id, 1) }
                Tool("Copy", Icons.Outlined.ContentCopy, false) { vm.duplicateSelected() }
                Tool("Delete", Icons.Outlined.Delete, false) { vm.deleteSelected() }
            }
            else -> {
                Tool("Text", Icons.Outlined.TextFields, false) { vm.addText() }
                Tool("Clips", Icons.Outlined.VideoLibrary, false) { onAddClips() }
                Tool("Music", Icons.Outlined.MusicNote, panel == Panel.MUSIC) { onPanel(Panel.MUSIC) }
                Tool("Frame", Icons.Outlined.AspectRatio, panel == Panel.RATIO) { onPanel(Panel.RATIO) }
            }
        }
    }
    @Suppress("UNUSED_EXPRESSION") selection
}

@Composable
private fun Tool(label: String, icon: ImageVector, active: Boolean, onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    Column(
        Modifier.width(72.dp).clip(RoundedCornerShape(14.dp)).background(if (active) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent)
            .clickable(onClick = onClick).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = ink)
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

@Composable
private fun PanelContent(panel: Panel, vm: VideoEditorViewModel, t: VideoText?, c: VideoClip?, playhead: Long, onPickMusic: () -> Unit) {
    val project by vm.project.collectAsState()
    val clock = rememberIconClock()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (panel) {
            Panel.TEXT -> if (t != null) {
                OutlinedTextField(
                    value = t.style.text, onValueChange = { s -> vm.updateText(t.id, record = false) { it.copy(style = it.style.copy(text = s)) } },
                    label = { Text("Text") }, singleLine = false, maxLines = 3, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions.Default,
                )
                Text("Shows ${fmtTime(t.startMs)} – ${fmtTime(t.endMs)}. Drag the bar on the timeline to move it, its ends to change when it starts and stops.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Panel.STYLE -> if (t != null) {
                Text("Font", style = MaterialTheme.typography.labelLarge)
                ChipRow { FontChoice.picker.forEach { f -> Chip(t.style.font == f, { vm.updateText(t.id) { it.copy(style = it.style.copy(font = f)) } }, { Text(f.label) }) } }
                Text("Colour", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(0xFFFFFFFF, 0xFF111111, 0xFFFFD60A, 0xFFFF375F, 0xFF64D2FF, 0xFF30D158, 0xFFFF9F0A, 0xFF8E8E93).forEach { col ->
                        val cc = col.toInt()
                        Box(Modifier.size(30.dp).clip(CircleShape).background(Color(cc)).border(if (t.style.color == cc) 3.dp else 1.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                            .clickable { vm.updateText(t.id) { it.copy(style = it.style.copy(color = cc, material = TextMaterial.NONE)) } })
                    }
                }
                Text("3D look", style = MaterialTheme.typography.labelLarge)
                ChipRow { TextMaterial.entries.forEach { m -> Chip(t.style.material == m, { vm.updateText(t.id) { it.copy(style = it.style.copy(material = m)) } }, { Text(m.name.lowercase().replaceFirstChar { it.uppercase() }) }) } }
                SwitchRow("Outline", t.style.strokeWidth > 0f, { on -> vm.updateText(t.id) { it.copy(style = it.style.copy(strokeWidth = if (on) 0.04f else 0f)) } })
                SwitchRow("Shadow", t.style.shadow, { on -> vm.updateText(t.id) { it.copy(style = it.style.copy(shadow = on)) } })
            }
            Panel.KEYS -> if (t != null) {
                val onKey = t.keyTimes.any { kotlin.math.abs(it - playhead) <= KEY_SNAP_MS }
                Text(
                    if (t.hasKeys) "Move the playhead, then drag, pinch or change a value: a keyframe is added there automatically. ◆ removes the one at the playhead."
                    else "Tap ◆ to add a keyframe at the playhead, move the playhead, then change the text. It animates between the keyframes.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PrimaryButton(if (onKey) "Remove keyframe" else "Add keyframe", { vm.toggleKeyframe(t.id) }, enabled = t.isActive(playhead))
                    Spacer(Modifier.width(8.dp))
                    Text("${t.keyTimes.size} keyframe${if (t.keyTimes.size == 1) "" else "s"}", style = MaterialTheme.typography.bodySmall)
                }
                Text(if (onKey) "Easing from this keyframe · tap to see it play" else "Easing · move the playhead onto a keyframe ◆ to choose", style = MaterialTheme.typography.labelLarge)
                val current = t.position.keyAt(playhead)?.easing ?: t.scale.keyAt(playhead)?.easing
                TileRow {
                    Easing.entries.forEach { e ->
                        EasingTile(e, current == e, onKey, clock) {
                            vm.setEasingAtPlayhead(t.id, e)
                            // Play from this keyframe to the next one, so the easing can be seen.
                            val next = t.keyTimes.firstOrNull { it > playhead + KEY_SNAP_MS }
                            if (next != null) vm.previewRange(playhead, next + 250)
                        }
                    }
                }
                Text("Path between positions", style = MaterialTheme.typography.labelLarge)
                TileRow {
                    PathShape.entries.forEach { s ->
                        PathTile(s, t.position.path == s, clock) {
                            vm.setPath(t.id, s)
                            val keys = t.position.keys
                            if (keys.size > 1) vm.previewRange(keys.first().timeMs, keys.last().timeMs + 250)
                        }
                    }
                }
                LabeledSlider("Size", t.scale.at(playhead), 0.2f..4f, "%.2f×".format(t.scale.at(playhead))) { vm.scaleText(t.id, it, record = false) }
                LabeledSlider("Rotation", t.rotation.at(playhead), -180f..180f, "%.0f°".format(t.rotation.at(playhead))) { vm.rotateText(t.id, it, record = false) }
                LabeledSlider("Opacity", t.opacity.at(playhead), 0f..1f, "%.0f%%".format(t.opacity.at(playhead) * 100)) { vm.opacityText(t.id, it, record = false) }
                LabeledSlider("Spacing", t.spacing.at(playhead), -0.1f..0.8f, "%.2f".format(t.spacing.at(playhead))) { vm.spacingText(t.id, it, record = false) }
            }
            Panel.BEND -> if (t != null) {
                Text("Bend the words into an arch (right) or a smile (left). With keyframes the bend animates too.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LabeledSlider("Bend", t.bend.at(playhead), -1f..1f, "%.0f%%".format(t.bend.at(playhead) * 100)) { vm.bendText(t.id, it, record = false) }
                TileRow {
                    listOf("Straight" to 0f, "Arch" to 0.7f, "Big arch" to 1f, "Smile" to -0.7f, "Big smile" to -1f).forEach { (n, v) ->
                        BendTile(n, v, kotlin.math.abs(t.bend.at(playhead) - v) < 0.02f) { vm.bendText(t.id, v, record = true) }
                    }
                }
            }
            Panel.MOTION -> if (t != null) {
                Text("Enter · tap to see it play", style = MaterialTheme.typography.labelLarge)
                TileRow {
                    TextAnim.entries.forEach { a ->
                        TextAnimTile(a, leaving = false, selected = t.enter == a, clock = clock) {
                            vm.setAnims(t.id, enter = a); vm.previewRange(t.startMs, t.startMs + t.enterMs + 700)
                        }
                    }
                }
                Text("Exit", style = MaterialTheme.typography.labelLarge)
                TileRow {
                    TextAnim.entries.forEach { a ->
                        TextAnimTile(a, leaving = true, selected = t.exit == a, clock = clock) {
                            vm.setAnims(t.id, exit = a); vm.previewRange(t.endMs - t.exitMs - 700, t.endMs + 200)
                        }
                    }
                }
            }
            Panel.SPEED -> if (c != null) {
                ChipRow {
                    listOf(0.25f, 0.5f, 0.75f, 1f, 1.5f, 2f, 3f, 4f).forEach { s ->
                        Chip(c.speed == s, {
                            vm.updateClip(c.id) { it.copy(speed = s) }
                            val p = vm.project.value; val i = p.clips.indexOfFirst { it.id == c.id }
                            if (i >= 0) { val start = p.clipStarts()[i]; vm.previewRange(start, start + minOf(p.clips[i].playedMs, 3000L)) }
                        }, { Text("${s}×") })
                    }
                }
                Text("Speed changes the clip's length and the pitch of its sound.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Panel.VOLUME -> if (c != null) {
                LabeledSlider("Clip sound", c.volume, 0f..2f, "%.0f%%".format(c.volume * 100)) { v -> vm.updateClip(c.id, record = false) { it.copy(volume = v) } }
            }
            Panel.TRANSITION -> if (c != null) {
                val idx = project.clips.indexOfFirst { it.id == c.id }
                if (idx <= 0) Text("Transitions play where this clip starts, so the first clip has none. Select a later clip.", style = MaterialTheme.typography.bodySmall)
                else {
                    val start = project.clipStarts()[idx]
                    val playIt = { ms: Long -> vm.previewRange(start - 700, start + ms + 600) }
                    TileRow {
                        Transition.entries.forEach { tr ->
                            TransitionTile(tr, c.transition == tr, clock) {
                                vm.updateClip(c.id) { it.copy(transition = tr) }
                                if (tr != Transition.NONE) playIt(c.transitionMs)
                            }
                        }
                    }
                    // Always laid out (dimmed for None) so picking None doesn't shrink the panel and shift the timeline under the finger.
                    val on = c.transition != Transition.NONE
                    Box(Modifier.alpha(if (on) 1f else 0.38f)) {
                        LabeledSlider("Length", c.transitionMs / 1000f, 0.2f..2f, if (on) "%.1f s".format(c.transitionMs / 1000f) else "Off") { v ->
                            if (on) vm.updateClip(c.id, record = false) { it.copy(transitionMs = (v * 1000).toLong().coerceAtMost(it.playedMs)) }
                        }
                    }
                    SecondaryButton("Play transition", { playIt(c.transitionMs) }, enabled = on, icon = Icons.Filled.PlayArrow)
                }
            }
            Panel.RATIO -> {
                TileRow { VideoRatio.entries.forEach { r -> RatioTile(r, project.ratio == r) { vm.setRatio(r) } } }
                SwitchRow("Fill the frame", project.fill, { vm.setFill(it) }, subtitle = "Off shows the whole clip on soft blurred bars")
            }
            Panel.MUSIC -> {
                ChipRow {
                    Chip(project.music == null, { vm.setMusic(null) }, { Text("None") })
                    Music.Track.entries.forEach { tr -> Chip(project.music?.builtIn == tr, { vm.builtInMusic(tr) }, { Text(tr.label) }) }
                    Chip(project.music?.uri != null, onPickMusic, { Text(project.music?.uri?.let { project.music?.name ?: "My song" } ?: "My song…") })
                }
                // Always laid out (dimmed with no music) so choosing a track doesn't push the chips up under the finger.
                val m = project.music
                Box(Modifier.alpha(if (m != null) 1f else 0.38f)) {
                    LabeledSlider("Music volume", m?.volume ?: 1f, 0f..1.5f, m?.let { "%.0f%%".format(it.volume * 100) } ?: "Off") { v -> m?.let { vm.setMusic(it.copy(volume = v)) } }
                }
            }
            Panel.NONE -> Unit
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExportSheet(onDismiss: () -> Unit, onExport: (VideoExport.Quality) -> Unit) {
    var q by remember { mutableStateOf(VideoExport.Quality.FULL_HD) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 0.dp) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Export video", style = MaterialTheme.typography.titleLarge)
            ChipRow { VideoExport.Quality.entries.forEach { e -> Chip(q == e, { q = e }, { Text(e.label) }) } }
            Text("Text behind people is worked out for every frame, so longer videos take a little while. A short full-screen ad plays first.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            PrimaryButton("Export", { onExport(q) }, Modifier.fillMaxWidth(), icon = Icons.Outlined.Share)
        }
    }
}

@Composable
private fun ExportDialog(state: ExportUi, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var showRate by remember { mutableStateOf(false) }
    if (showRate) com.hinterlay.app.data.RateDialog(onDismiss = { showRate = false })
    when (state) {
        ExportUi.Idle -> Unit
        is ExportUi.Running -> AlertDialog(
            onDismissRequest = {}, confirmButton = {},
            title = { Text("Making your video") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    HairlineProgress(state.progress)
                    Text("${(state.progress * 100).toInt()}% · keep the app open", style = MaterialTheme.typography.bodySmall)
                }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        )
        is ExportUi.Done -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Ready to share") },
            text = { Text(if (state.saved) "Saved to Movies/Hinterlay" else "Couldn't save to the gallery, but you can still share it.") },
            confirmButton = {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton("Share to Story", { context.safeStart(Exporter.storyIntent(context, state.file, video = true)) }, Modifier.fillMaxWidth())
                    SecondaryButton("Share", { context.safeStart(Exporter.shareVideoIntent(context, state.file)) }, Modifier.fillMaxWidth(), icon = Icons.Outlined.Share)
                    SubtleButton("Done", {
                        onDismiss()
                        if (com.hinterlay.app.data.RatePrompt.onExported(context)) { com.hinterlay.app.data.RatePrompt.markShown(); showRate = true }
                    })
                }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        )
        ExportUi.Failed -> AlertDialog(
            onDismissRequest = onDismiss, title = { Text("Export failed") },
            text = { Text("The video couldn't be made. Try 720p, or a shorter video.") },
            confirmButton = { SubtleButton("OK", onDismiss) },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        )
    }
}

/** "Preparing smooth preview 40%" while clips are being readied in the background; gone when ready. */
@Composable
private fun ProxyBadge(vm: VideoEditorViewModel, modifier: Modifier) {
    val st by vm.proxyStatus.collectAsState()
    val s = st ?: return
    Column(
        modifier.clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 10.dp, vertical = 6.dp).width(190.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text("${(s.progress * 100).toInt()}% · ${s.label}", style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1)
        Box(Modifier.fillMaxWidth().height(2.dp).background(Color.White.copy(alpha = 0.25f))) {
            Box(Modifier.fillMaxWidth(s.progress.coerceIn(0f, 1f)).height(2.dp).background(Color.White))
        }
    }
}
