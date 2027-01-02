package com.hinterlay.app.ui.video

import com.hinterlay.app.cloud.privatePhoto
import androidx.compose.runtime.produceState
import kotlinx.coroutines.launch
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Loop
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Link
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.runtime.mutableIntStateOf
import kotlin.math.roundToInt
import com.hinterlay.app.video.VideoRenderer
import com.hinterlay.app.video.VideoProject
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
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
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
import androidx.compose.material.icons.outlined.West
import androidx.compose.material.icons.outlined.East
import androidx.compose.material.icons.outlined.South
import androidx.compose.material.icons.outlined.North
import androidx.compose.material.icons.outlined.CropSquare
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.SlowMotionVideo
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.MusicOff
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Hd
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.GridView
import com.hinterlay.app.ui.components.chipIcon
import com.hinterlay.app.ui.components.chipIconFor
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoAwesomeMosaic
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
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.Layers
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
import androidx.compose.runtime.LaunchedEffect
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
import com.hinterlay.app.video.VoiceOver
import com.hinterlay.app.video.NoiseReduction
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.SettingsBackupRestore
import androidx.compose.material.icons.outlined.PauseCircle

private enum class Panel { NONE, TEXT, STYLE, WRAP, MOTION, KEYS, BEND, BLEND, SPEED, VOLUME, TRANSITION, RATIO, MUSIC, REVERSE, VOICE, ADD, FILTER, PHOTO, FX, FX_ADD, FREEZE }

/** The photo editor's perspective starting shapes (corner offsets, see TextLayer.perspective). */
private val PerspectiveShapes = listOf(
    "Flat" to null,
    "Left wall" to listOf(0f, 0.18f, 0f, 0.02f, 0f, -0.02f, 0f, -0.18f),
    "Right wall" to listOf(0f, 0.02f, 0f, 0.18f, 0f, -0.18f, 0f, -0.02f),
    "Floor" to listOf(0.28f, 0.1f, -0.28f, 0.1f, 0f, 0f, 0f, 0f),
    "Ceiling" to listOf(0f, 0f, 0f, 0f, -0.28f, -0.1f, 0.28f, -0.1f),
    "Billboard" to listOf(0.08f, 0.04f, -0.08f, 0.04f, 0f, 0f, 0f, 0f),
    "Poster" to listOf(0f, 0f, -0.12f, 0.08f, -0.12f, -0.08f, 0f, 0f),
)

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
    val bin = remember { ClipBinState() }
    androidx.compose.runtime.CompositionLocalProvider(androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner provides owner, LocalClipBin provides bin) {
        Box(Modifier.fillMaxSize()) {
            VideoEditorContent(vm, onBack)
            ClipBinOverlay(bin)
        }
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
    var holdClip by remember { mutableStateOf<Long?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val srtPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val n = vm.importSubtitles(uri)
            android.widget.Toast.makeText(context, when {
                n == null -> "Couldn't read that file"
                n == 0 -> "No subtitles found in that file (it should be an .srt)"
                else -> "Added $n caption${if (n == 1) "" else "s"}"
            }, android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    var showCover by remember { mutableStateOf(false) }
    var fullScreen by remember { mutableStateOf(false) }
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? -> uri?.let { vm.setCoverImage(it); showCover = false } }
    var msPerDp by remember { mutableFloatStateOf(16f) }
    // Timeline height, set by dragging the handle above it (kept for next time); at most ~55% of the screen.
    val sizePrefs = remember { context.getSharedPreferences("video_editor", android.content.Context.MODE_PRIVATE) }
    val maxTimeline = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.55f).dp
    var timelineH by remember { mutableStateOf(sizePrefs.getFloat("timeline_dp", 196f).dp) }
    LaunchedEffect(timelineH) { sizePrefs.edit().putFloat("timeline_dp", timelineH.value).apply() }
    var showExportSheet by remember { mutableStateOf(false) }

    BackHandler {
        when {
            panel != Panel.NONE -> panel = Panel.NONE
            selection != Selection.None -> vm.select(Selection.None)
            else -> { vm.pause(); onBack() }
        }
    }

    val clipPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { uris: List<Uri> -> if (uris.isNotEmpty()) vm.addClips(uris) }
    val pickClips = { clipPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) }
    // Story: pick photos first, then the look sheet shows them in every look.
    var storyUris by remember { mutableStateOf<List<Uri>?>(null) }
    val storyPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(com.hinterlay.app.video.StoryLooks.MAX_PHOTOS)) { uris: List<Uri> ->
        if (uris.isNotEmpty()) storyUris = uris
    }
    val pickStory = { storyPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    storyUris?.let { u -> StorySheet(vm, u, onPickAgain = { storyUris = null; pickStory() }, onDismiss = { storyUris = null }) }
    // A new video starts by choosing its clips.
    var askedForClips by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) { if (vm.isNew && !askedForClips && project.clips.isEmpty()) { askedForClips = true; pickClips() } }
    val musicPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.pickedMusic(uri, "Your song")
    }
    // Read from the live project so panels refresh after every edit.
    val selText = (selection as? Selection.Text)?.let { s -> project.texts.firstOrNull { it.id == s.id } }
    val selClip = (selection as? Selection.Clip)?.let { s -> project.clips.firstOrNull { it.id == s.id } }
    val selVoice = (selection as? Selection.Voice)?.let { s -> project.voices.firstOrNull { it.id == s.id } }
    val selFx = (selection as? Selection.Fx)?.let { s -> project.fx.firstOrNull { it.id == s.id } }
    if (selFx != null && panel != Panel.FX) panel = Panel.FX
    if (selFx == null && panel == Panel.FX) panel = Panel.NONE
    if (selection == Selection.None && panel !in setOf(Panel.RATIO, Panel.MUSIC, Panel.ADD, Panel.FX_ADD, Panel.NONE)) panel = Panel.NONE
    if (selVoice != null && panel != Panel.VOICE) panel = Panel.VOICE
    if (selVoice == null && panel == Panel.VOICE) panel = Panel.NONE
    if (selClip == null && (panel == Panel.REVERSE || panel == Panel.FILTER || panel == Panel.PHOTO)) panel = Panel.NONE
    // Freeze is for video clips; once the new still is selected the panel closes.
    if (panel == Panel.FREEZE && (selClip == null || selClip.photo)) panel = Panel.NONE
    val recording by vm.recording.collectAsState()
    // Pictures: picked from the gallery, either whole or cut out like a sticker.
    var cutOutPick by remember { mutableStateOf(true) }
    val picturePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) { vm.addPicture(uri, null, cutOutPick, if (cutOutPick) "Sticker" else "Picture"); panel = Panel.NONE }
    }
    var showStickers by remember { mutableStateOf(false) }
    var showDesigns by remember { mutableStateOf(false) }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) { if (!vm.startVoice()) android.widget.Toast.makeText(context, "The microphone is busy", android.widget.Toast.LENGTH_SHORT).show() }
        else android.widget.Toast.makeText(context, "Allow the microphone to record a voice-over", android.widget.Toast.LENGTH_SHORT).show()
    }
    var showVoiceChoice by remember { mutableStateOf(false) }
    var showSpeech by remember { mutableStateOf(false) }
    val startRecording = {
        if (androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            if (!vm.startVoice()) android.widget.Toast.makeText(context, "The microphone is busy", android.widget.Toast.LENGTH_SHORT).show()
        } else micPermission.launch(android.Manifest.permission.RECORD_AUDIO)
    }
    // Voice: while recording it stops the take; otherwise it asks mic or text to speech.
    val recordVoice = { if (recording) vm.stopVoice() else showVoiceChoice = true }
    if (showVoiceChoice) VoiceChoiceSheet(
        onDismiss = { showVoiceChoice = false },
        onRecord = { showVoiceChoice = false; startRecording() },
        onSpeech = { showVoiceChoice = false; showSpeech = true },
    )
    if (showCover) CoverSheet(vm, project, playhead, onPickPhoto = {
        coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }, onDismiss = { showCover = false })
    if (fullScreen) FullScreenPreview(vm, project, onClose = { fullScreen = false })
    holdClip?.let { id ->
        val c = project.clips.firstOrNull { it.id == id }
        if (c == null) holdClip = null else ClipSoundSheet(vm, c, onDismiss = { holdClip = null })
    }
    if (showSpeech) SpeechSheet(vm, onDismiss = { showSpeech = false })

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
                body = "Add your clips, then put words behind the subject. Animate the text with keyframes, add transitions and music.",
                modifier = Modifier.padding(padding),
                actionLabel = busy ?: "Add clips",
                actionIcon = Icons.Outlined.VideoLibrary,
                onAction = pickClips,
                secondaryLabel = "Make a story from photos",
                secondaryIcon = Icons.Outlined.AutoAwesome,
                onSecondary = pickStory,
            )
            return@Scaffold
        }
        // While typing, the whole editor sits above the keyboard: the preview shrinks but stays in view (on the
        // text being edited), the timeline gets shorter, and the toolbar steps aside.
        val typing = keyboardOpen()
        LaunchedEffect(panel, selText?.id) {
            val t = selText
            // Show the moment where the text is fully there (not before it, nor mid fade-in): its middle.
            if (panel == Panel.TEXT && t != null && (t.layerAt(playhead)?.opacity ?: 0f) < 0.9f) vm.seek((t.startMs + t.endMs) / 2)
        }
        Column(Modifier.padding(padding).consumeWindowInsets(padding).fillMaxSize().navigationBarsPadding().imePadding()) {
            com.hinterlay.app.ads.EditorBanner()
            LaunchedEffect(Unit) { com.hinterlay.app.ads.AdsManager.warmUpExportAds() }
            // ---- Preview ----
            Box(Modifier.weight(1f).fillMaxWidth().clipToBounds().padding(horizontal = 16.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.aspectRatio(project.ratio.w / project.ratio.h.toFloat()).clip(RoundedCornerShape(14.dp))
                        .background(Color.Black).border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp)),
                ) {
                    frame?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
                    PreviewGestures(vm, project.texts, selText, playhead, corners = panel == Panel.BEND && selText != null && selText.bend.base == 0f && selText.bend.keys.isEmpty())
                    val cornerMode = panel == Panel.BEND && selText != null && selText.bend.base == 0f && selText.bend.keys.isEmpty()
                    selText?.let { MotionPathOverlay(it, playhead, corners = cornerMode) }
                    ProxyBadge(vm, Modifier.align(Alignment.BottomStart).padding(8.dp))
                    if (recording) RecordingBadge(vm, Modifier.align(Alignment.TopCenter).padding(10.dp))
                }
                // Drop a clip here to delete it (shows while a clip is held in the timeline).
                LocalClipBin.current?.let { DeleteBin(it, Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp)) }
            }
            // ---- Transport ----
            if (!typing) Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${fmtTime(playhead)} / ${fmtTime(project.durationMs)}", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(start = 8.dp).width(112.dp))
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { vm.seek(0) }) { Icon(Icons.Outlined.SkipPrevious, "To start") }
                Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface).clickable { vm.togglePlay() }, contentAlignment = Alignment.Center) {
                    Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (playing) "Pause" else "Play", tint = MaterialTheme.colorScheme.surface)
                }
                IconButton(onClick = { vm.seek(project.durationMs - 1) }) { Icon(Icons.Outlined.SkipNext, "To end") }
                Spacer(Modifier.weight(1f))
                if (selText != null) KeyframeButton(vm, selText, playhead) else Spacer(Modifier.width(48.dp))
                Spacer(Modifier.width(48.dp)) // (pinch the timeline to zoom it)
                IconButton(onClick = { fullScreen = true }) { Icon(Icons.Outlined.Fullscreen, "Full screen") }
            }
            // Drag this handle up to give the timeline more room (the preview gets smaller), down for a bigger preview.
            if (!typing) ResizeHandle { dy -> timelineH = (timelineH - dy).coerceIn(140.dp, maxTimeline) }
            // ---- Timeline ----
            Box(Modifier.fillMaxWidth().then(when {
                typing -> Modifier.heightIn(max = 112.dp)
                // A tool panel needs room too: the timeline gives back what it took, so the preview stays visible.
                panel != Panel.NONE -> Modifier.heightIn(max = minOf(timelineH, 196.dp))
                else -> Modifier.height(timelineH)
            }).verticalScroll(rememberScrollState())) {
                VideoTimeline(
                    vm, project, playhead, playing, selection, msPerDp,
                    onTransitionTap = { c -> vm.select(Selection.Clip(c.id)); panel = Panel.TRANSITION },
                    onAddMusic = { vm.select(Selection.None); panel = Panel.MUSIC },
                    onAddText = { vm.addText() },
                    onAddPicture = { vm.select(Selection.None); panel = Panel.ADD },
                    onAddDesign = { showDesigns = true },
                    onAddClips = pickClips,
                    onAddVoice = recordVoice,
                    onZoom = { z -> msPerDp = (msPerDp / z).coerceIn(3f, 80f) },
                    onClipHold = { c -> holdClip = c.id },
                    onCover = { showCover = true },
                    onAddFx = { vm.select(Selection.None); panel = Panel.FX_ADD },
                )
            }
            // ---- Panel + toolbar ----
            AnimatedVisibility(panel != Panel.NONE) {
                // Capped and scrollable so the preview always stays big enough to work on.
                Box(Modifier.fillMaxWidth().heightIn(max = if (typing) 128.dp else 210.dp).background(MaterialTheme.colorScheme.surfaceContainerLow).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp)) {
                    if (panel == Panel.FX || panel == Panel.FX_ADD) FxPanel(vm, selFx, playhead)
                    else PanelContent(panel, vm, selText, selClip, selVoice, playhead, onPickMusic = { musicPicker.launch(arrayOf("audio/*")) },
                        onPickPicture = { cut -> cutOutPick = cut; picturePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        onStickers = { showStickers = true }, onDesigns = { showDesigns = true })
                }
            }
            if (recording) RecordingBar(vm)
            else if (!typing) Toolbar(selection, selText, selClip, selVoice, panel, onPanel = { panel = if (panel == it) Panel.NONE else it }, vm = vm, onAddClips = pickClips, onStory = pickStory, onRecord = recordVoice, onSubtitles = { srtPicker.launch(arrayOf("application/x-subrip", "text/plain", "application/octet-stream", "*/*")) })
        }
    }

    if (showDesigns) com.hinterlay.app.ui.studio.DesignSheet(onDismiss = { showDesigns = false }) { f, item ->
        showDesigns = false; panel = Panel.NONE
        vm.addPicture(null, f, cutOut = false, label = item.name, design = item.ref)
        com.hinterlay.app.cloud.Track.event("design_used_in_video")
    }
    if (showStickers) StickerSheet(onDismiss = { showStickers = false }) { f ->
        showStickers = false; panel = Panel.NONE
        vm.addPicture(null, f, cutOut = false, label = "Sticker")
    }
    if (showExportSheet) ExportSheet(project, onDismiss = { showExportSheet = false }) { quality ->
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
private fun PreviewGestures(vm: VideoEditorViewModel, texts: List<VideoText>, selected: VideoText?, playhead: Long, corners: Boolean = false) {
    var lastGesture by remember { mutableStateOf(0L) }
    Box(
        Modifier.fillMaxSize()
            // Shape mode: a finger that lands on one of the four corner dots drags that corner (perspective, like
            // the photo editor). Taken first (Initial pass) and consumed, so it doesn't also move the text.
            .pointerInput(selected?.id, playhead, corners) {
                val id = selected?.id ?: return@pointerInput
                if (!corners) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                    val t = vm.text(id) ?: return@awaitEachGesture
                    val layer = t.layerAt(playhead) ?: return@awaitEachGesture
                    val q = cornerPoints(t, layer, size.width.toFloat(), size.height.toFloat()) ?: return@awaitEachGesture
                    val k = q.indices.minByOrNull { (q[it] - down.position).getDistance() } ?: return@awaitEachGesture
                    if ((q[k] - down.position).getDistance() > 28.dp.toPx()) return@awaitEachGesture
                    down.consume()
                    vm.beginGesture()
                    while (true) {
                        val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) { ch.consume(); break }
                        ch.consume()
                        val cur = vm.text(id) ?: break
                        val l = cur.layerAt(playhead) ?: break
                        perspectiveFor(cur, l, k, ch.position, size.width.toFloat(), size.height.toFloat())?.let { vm.setPerspective(id, it, record = false) }
                    }
                }
            }
            .pointerInput(texts, playhead) {
                detectTapGestures { pos ->
                    val layers = texts.filterNot { it.isImage }.mapNotNull { it.layerAt(playhead) }
                    // Pictures and stickers: their own box (front ones first), then the words.
                    val img = texts.filter { it.isImage }.mapNotNull { t -> t.layerAt(playhead)?.let { t to it } }
                        .sortedBy { if (it.second.behindSubject) 1 else 0 }
                        .lastOrNull { (t, l) -> imageHit(t, l, size.width.toFloat(), size.height.toFloat(), pos.x, pos.y) }?.first?.id
                    val hit = img ?: Compositor.hitTest(layers, size.width, size.height, pos.x, pos.y)
                    // A text or picture: select it. Anywhere else: play / pause (and let go of the selection).
                    if (hit != null) vm.select(Selection.Text(hit)) else { vm.select(Selection.None); vm.togglePlay() }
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

/** The size of an item's box in the preview (pictures: their width and aspect; words: as measured), before warping. */
private fun itemBox(t: VideoText, l: com.hinterlay.app.editor.TextLayer, w: Float): Size? =
    if (t.isImage) Size(l.sizeRel * w, l.sizeRel * w * t.imageAspect)
    else com.hinterlay.app.render.Compositor.measure(l, w.toInt())?.let { Size(it.width.toFloat(), it.height.toFloat()) }

/** The four warped corners (TL, TR, BR, BL) of an item in preview pixels: its box, the perspective offsets, then its rotation. */
private fun cornerPoints(t: VideoText, l: com.hinterlay.app.editor.TextLayer, w: Float, h: Float): List<Offset>? {
    val m = itemBox(t, l, w) ?: return null
    val p = l.perspective ?: List(8) { 0f }
    val c = Offset(l.x * w, l.y * h)
    val rad = Math.toRadians(l.rotation.toDouble()); val cs = kotlin.math.cos(rad).toFloat(); val sn = kotlin.math.sin(rad).toFloat()
    return (0 until 4).map { i ->
        val lx = (if (i == 0 || i == 3) -m.width / 2 else m.width / 2) + p[i * 2] * m.width
        val ly = (if (i < 2) -m.height / 2 else m.height / 2) + p[i * 2 + 1] * m.height
        Offset(c.x + lx * cs - ly * sn, c.y + lx * sn + ly * cs)
    }
}

/** The perspective offsets with corner [k] moved under the finger at [f] (the inverse of [cornerPoints]). */
private fun perspectiveFor(t: VideoText, l: com.hinterlay.app.editor.TextLayer, k: Int, f: Offset, w: Float, h: Float): List<Float>? {
    val m = itemBox(t, l, w)?.takeIf { it.width > 1f && it.height > 1f } ?: return null
    val dx = f.x - l.x * w; val dy = f.y - l.y * h
    val rad = Math.toRadians(-l.rotation.toDouble()); val cs = kotlin.math.cos(rad).toFloat(); val sn = kotlin.math.sin(rad).toFloat()
    val lx = dx * cs - dy * sn; val ly = dx * sn + dy * cs
    val p = (l.perspective ?: List(8) { 0f }).toMutableList()
    p[k * 2] = ((lx - (if (k == 0 || k == 3) -m.width / 2 else m.width / 2)) / m.width).coerceIn(-1.5f, 1.5f)
    p[k * 2 + 1] = ((ly - (if (k < 2) -m.height / 2 else m.height / 2)) / m.height).coerceIn(-1.5f, 1.5f)
    return p
}

/** Whether (px, py) falls inside a picture layer's rotated box. */
private fun imageHit(t: VideoText, l: com.hinterlay.app.editor.TextLayer, w: Float, h: Float, px: Float, py: Float): Boolean {
    val bw = l.sizeRel * w; val bh = bw * t.imageAspect
    val dx = px - l.x * w; val dy = py - l.y * h
    val rad = Math.toRadians(-l.rotation.toDouble())
    val lx = dx * kotlin.math.cos(rad) - dy * kotlin.math.sin(rad); val ly = dx * kotlin.math.sin(rad) + dy * kotlin.math.cos(rad)
    return kotlin.math.abs(lx) <= bw / 2 + 12 && kotlin.math.abs(ly) <= bh / 2 + 12
}

/** The text's motion path (dashed) with its keyframe dots, and where it is now. */
@Composable
private fun MotionPathOverlay(t: VideoText, playhead: Long, corners: Boolean = false) {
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
                (if (t.isImage) Size(layer.sizeRel * size.width, layer.sizeRel * size.width * t.imageAspect)
                 else com.hinterlay.app.render.Compositor.measure(layer, size.width.toInt())?.let { Size(it.width.toFloat(), it.height.toFloat()) })?.let { m ->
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
            // Shape mode: the warped outline and its four corner dots to drag.
            if (corners) t.layerAt(playhead)?.let { layer -> cornerPoints(t, layer, size.width, size.height) }?.let { q ->
                for (i in 0 until 4) {
                    drawLine(Color.Black.copy(alpha = 0.4f), q[i], q[(i + 1) % 4], 3.dp.toPx())
                    drawLine(ink, q[i], q[(i + 1) % 4], 1.5.dp.toPx())
                }
                q.forEach { c -> drawCircle(Color.Black.copy(alpha = 0.45f), 11.dp.toPx(), c); drawCircle(ink, 8.dp.toPx(), c) }
            }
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
private fun Toolbar(selection: Selection, selText: VideoText?, selClip: VideoClip?, selVoice: VoiceOver?, panel: Panel, onPanel: (Panel) -> Unit, vm: VideoEditorViewModel, onAddClips: () -> Unit, onStory: () -> Unit, onRecord: () -> Unit, onSubtitles: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        when {
            selText != null -> {
                if (!selText.isImage) {
                    Tool("Edit", Icons.Outlined.Edit, panel == Panel.TEXT) { onPanel(Panel.TEXT) }
                    Tool("Style", Icons.Outlined.Palette, panel == Panel.STYLE) { onPanel(Panel.STYLE) }
                    Tool("Wrap", Icons.Outlined.Loop, panel == Panel.WRAP || selText.style.isRing) {
                        if (!selText.style.isRing) vm.setWrap(selText.id, true)
                        onPanel(Panel.WRAP)
                    }
                }
                Tool("Keyframes", Icons.Outlined.Timeline, panel == Panel.KEYS) { onPanel(Panel.KEYS) }
                Tool("Shape", Icons.Outlined.Gesture, panel == Panel.BEND || selText.style.perspective != null) { onPanel(Panel.BEND) }
                Tool("Blend", Icons.Outlined.Layers, panel == Panel.BLEND || selText.mixesWithVideo) { onPanel(Panel.BLEND) }
                Tool("In / out", Icons.Outlined.AutoAwesome, panel == Panel.MOTION) { onPanel(Panel.MOTION) }
                Tool(if (selText.style.behindSubject) "Behind" else "In front", Icons.Outlined.PersonOutline, selText.style.behindSubject) {
                    vm.updateText(selText.id) { it.copy(style = it.style.copy(behindSubject = !it.style.behindSubject)) }
                }
                Tool("Copy", Icons.Outlined.ContentCopy, false) { vm.duplicateSelected() }
                Tool("Delete", Icons.Outlined.Delete, false) { vm.deleteSelected() }
            }
            selClip != null -> {
                Tool("Split", Icons.Outlined.ContentCut, false) { vm.splitAtPlayhead() }
                if (!selClip.photo) Tool("Freeze", Icons.Outlined.PauseCircle, panel == Panel.FREEZE) { onPanel(Panel.FREEZE) }
                Tool("Filter", Icons.Outlined.Tune, panel == Panel.FILTER || selClip.adjust != com.hinterlay.app.render.PhotoAdjust()) { onPanel(Panel.FILTER) }
                if (selClip.photo) Tool("Motion", Icons.Outlined.ZoomIn, panel == Panel.PHOTO) { onPanel(Panel.PHOTO) }
                else {
                    Tool("Speed", Icons.Outlined.Speed, panel == Panel.SPEED) { onPanel(Panel.SPEED) }
                    Tool("Volume", Icons.Outlined.VolumeUp, panel == Panel.VOLUME) { onPanel(Panel.VOLUME) }
                }
                Tool("Transition", Icons.Outlined.CompareArrows, panel == Panel.TRANSITION) { onPanel(Panel.TRANSITION) }
                if (!selClip.photo) Tool("Reverse", Icons.Outlined.SettingsBackupRestore, panel == Panel.REVERSE || selClip.reversed) { onPanel(Panel.REVERSE) }
                Tool("Earlier", Icons.AutoMirrored.Filled.Undo, false) { vm.moveClip(selClip.id, -1) }
                Tool("Later", Icons.AutoMirrored.Filled.Redo, false) { vm.moveClip(selClip.id, 1) }
                Tool("Copy", Icons.Outlined.ContentCopy, false) { vm.duplicateSelected() }
                Tool("Delete", Icons.Outlined.Delete, false) { vm.deleteSelected() }
            }
            // A voice-over: its own tools (the video's frame has nothing to do with sound).
            selection is Selection.Fx -> {
                Tool("Effect", Icons.Outlined.AutoAwesome, panel == Panel.FX) { onPanel(Panel.FX) }
                Tool("Delete", Icons.Outlined.Delete, false) { vm.deleteSelected() }
            }
            selVoice != null -> {
                Tool("Sound", Icons.Outlined.GraphicEq, panel == Panel.VOICE) { onPanel(Panel.VOICE) }
                Tool("Split", Icons.Outlined.ContentCut, false) { vm.splitVoiceAtPlayhead() }
                Tool("Record", Icons.Outlined.Mic, false) { onRecord() }
                Tool("Delete", Icons.Outlined.Delete, false) { vm.deleteSelected() }
            }
            else -> {
                Tool("Story", Icons.Outlined.AutoAwesomeMosaic, false) { onStory() }
                Tool("Text", Icons.Outlined.TextFields, false) { vm.addText() }
                Tool("Captions", Icons.Outlined.ClosedCaption, false) { onSubtitles() }
                Tool("Picture", Icons.Outlined.AddPhotoAlternate, panel == Panel.ADD) { onPanel(Panel.ADD) }
                Tool("Effects", Icons.Outlined.AutoAwesome, panel == Panel.FX_ADD) { onPanel(Panel.FX_ADD) }
                Tool("Voice", Icons.Outlined.Mic, false) { onRecord() }
                Tool("Clips", Icons.Outlined.VideoLibrary, false) { onAddClips() }
                Tool("Music", Icons.Outlined.MusicNote, panel == Panel.MUSIC) { onPanel(Panel.MUSIC) }
                Tool("Frame", Icons.Outlined.AspectRatio, panel == Panel.RATIO) { onPanel(Panel.RATIO) }
            }
        }
    }
    @Suppress("UNUSED_EXPRESSION") selection
}

/** The cover: a moment of the video or a photo from the phone; it becomes the first frame of the export. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CoverSheet(vm: VideoEditorViewModel, project: VideoProject, playhead: Long, onPickPhoto: () -> Unit, onDismiss: () -> Unit) {
    val pic by androidx.compose.runtime.produceState<android.graphics.Bitmap?>(null, project.coverMs, project.coverImage) { value = vm.coverThumb() }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 0.dp) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Cover", style = MaterialTheme.typography.titleLarge)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(72.dp).height(112.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                    pic?.let { Image(it.asImageBitmap(), "Cover", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                        ?: Icon(Icons.Outlined.Image, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    when {
                        project.coverImage != null -> "A photo from your phone."
                        project.coverMs != null -> "The frame at ${fmtTime(project.coverMs)}."
                        else -> "No cover yet."
                    } + " The cover is the first frame of the video, so galleries and apps show it.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 14.dp),
                )
            }
            PrimaryButton(text = "Use the frame at ${fmtTime(playhead)}", icon = Icons.Outlined.Movie, onClick = { vm.setCoverAt(playhead); onDismiss() }, modifier = Modifier.fillMaxWidth())
            Text("Move the timeline to the moment you like first.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SecondaryButton(text = "Pick a photo", icon = Icons.Outlined.Image, onClick = onPickPhoto, modifier = Modifier.fillMaxWidth())
            if (project.hasCover) SubtleButton(text = "Remove cover", onClick = { vm.clearCover(); onDismiss() })
        }
    }
}

/** The preview filling the screen: tap to play or pause; the system back or the cross closes it. */
@Composable
private fun FullScreenPreview(vm: VideoEditorViewModel, project: VideoProject, onClose: () -> Unit) {
    val frame by vm.frame.collectAsState()
    @Suppress("UNUSED_VARIABLE") val v by vm.frameVersion.collectAsState()
    val playing by vm.playing.collectAsState()
    val playhead by vm.playhead.collectAsState()
    androidx.compose.ui.window.Dialog(onDismissRequest = onClose, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black).clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { vm.togglePlay() }) {
            frame?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
            IconButton(onClick = onClose, modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(8.dp)) {
                Icon(Icons.Outlined.FullscreenExit, "Close full screen", tint = Color.White)
            }
            Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 20.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f))
                .padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, null, tint = Color.White)
                Text("  ${fmtTime(playhead)} / ${fmtTime(project.durationMs)}", style = MaterialTheme.typography.labelLarge, color = Color.White)
            }
        }
    }
}

/** Long-press menu of a clip: take its sound off into the voice lane, put it back, or mute it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ClipSoundSheet(vm: VideoEditorViewModel, clip: com.hinterlay.app.video.VideoClip, onDismiss: () -> Unit) {
    val back = vm.reattachable(clip.id)
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 0.dp) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Clip sound", style = MaterialTheme.typography.titleLarge)
            when {
                clip.photo -> Text("A photo has no sound.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                clip.audioDetached -> {
                    if (back != null) PrimaryButton(text = "Reattach audio", icon = Icons.Outlined.Link, onClick = { vm.reattachAudio(clip.id); onDismiss() }, modifier = Modifier.fillMaxWidth())
                    Text(if (back != null) "Puts the sound back on the clip and removes its item from the voice lane."
                        else "The sound was changed or split in the voice lane, so it stays there. Edit it in the voice lane.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                else -> {
                    PrimaryButton(text = "Detach audio", icon = Icons.Outlined.LinkOff, enabled = !clip.reversed, onClick = { vm.detachAudio(clip.id); onDismiss() }, modifier = Modifier.fillMaxWidth())
                    Text(if (clip.reversed) "A clip that plays backwards keeps its sound." else "Moves the sound to its own item in the voice lane, where you can move, split and clean it.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val muted = clip.volume < 0.01f
                    SecondaryButton(text = if (muted) "Unmute video" else "Mute video", icon = if (muted) Icons.Outlined.VolumeUp else Icons.Outlined.VolumeOff,
                        onClick = { vm.setClipMuted(clip.id, !muted); onDismiss() }, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

/** A short pill to drag: up gives the timeline more room, down gives it back to the preview. */
@Composable
private fun ResizeHandle(onDrag: (androidx.compose.ui.unit.Dp) -> Unit) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    Box(
        Modifier.fillMaxWidth().height(18.dp).pointerInput(Unit) {
            detectVerticalDragGestures { change, dy -> change.consume(); onDrag(with(density) { dy.toDp() }) }
        },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.width(40.dp).height(4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.outline))
    }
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
private fun PanelContent(panel: Panel, vm: VideoEditorViewModel, t: VideoText?, c: VideoClip?, v: VoiceOver?, playhead: Long, onPickMusic: () -> Unit, onPickPicture: (Boolean) -> Unit, onStickers: () -> Unit, onDesigns: () -> Unit) {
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
                com.hinterlay.app.ui.components.FontPicker(t.style.font, t.style.textCase.apply(t.style.text), { f -> vm.updateText(t.id) { it.copy(style = it.style.copy(font = f)) } })
                Text("Colour", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(0xFFFFFFFF, 0xFF111111, 0xFFFFD60A, 0xFFFF375F, 0xFF64D2FF, 0xFF30D158, 0xFFFF9F0A, 0xFF8E8E93).forEach { col ->
                        val cc = col.toInt()
                        Box(Modifier.size(30.dp).clip(CircleShape).background(Color(cc)).border(if (t.style.color == cc) 3.dp else 1.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                            .clickable { vm.updateText(t.id) { it.copy(style = it.style.copy(color = cc, material = TextMaterial.NONE)) } })
                    }
                }
                Text("3D look", style = MaterialTheme.typography.labelLarge)
                ChipRow { TextMaterial.entries.forEach { m -> Chip(t.style.material == m, { vm.updateText(t.id) { it.copy(style = it.style.copy(material = m)) } }, { Text(m.name.lowercase().replaceFirstChar { it.uppercase() }) }, leadingIcon = chipIconFor(m.label)) } }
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
            Panel.WRAP -> if (t != null) {
                SwitchRow("Wrap round the subject", t.style.isRing, { vm.setWrap(t.id, it) },
                    subtitle = "The words spin round the person: the far side passes behind them, the near side in front.")
                // Always laid out (dimmed while off), so the switch never jumps away from the finger.
                Column(Modifier.alpha(if (t.style.isRing) 1f else 0.4f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val play = { vm.previewRange(t.startMs, minOf(t.endMs, t.startMs + 4000)) }
                    val speed = kotlin.math.abs(t.spin)
                    ChipRow {
                        listOf("Still" to 0f, "Slow" to 45f, "Medium" to 90f, "Fast" to 180f, "Dizzy" to 360f).forEach { (name, s) ->
                            Chip(kotlin.math.abs(speed - s) < 1f, {
                                vm.updateText(t.id) { it.copy(spin = if (it.spin < 0f) -s else s) }; play()
                            }, { Text(name) }, leadingIcon = chipIcon(Icons.Outlined.Speed))
                        }
                    }
                    LabeledSlider("Speed", speed, 0f..360f, "%.2f turns a second".format(speed / 360f)) { v ->
                        vm.updateText(t.id, record = false) { it.copy(spin = if (it.spin < 0f) -v else v) }
                    }
                    SwitchRow("Spin the other way", t.spin < 0f, { vm.updateText(t.id) { it.copy(spin = -it.spin) }; play() })
                    LabeledSlider("Ring width", t.style.wrapWidth, 0.2f..1.2f, "%.0f%%".format(t.style.wrapWidth * 100)) { v ->
                        vm.updateText(t.id, record = false) { it.copy(style = it.style.copy(wrapWidth = v)) }
                    }
                    LabeledSlider("Tilt", t.style.wrapTilt, 0f..0.45f, "%.0f%%".format(t.style.wrapTilt / 0.45f * 100)) { v ->
                        vm.updateText(t.id, record = false) { it.copy(style = it.style.copy(wrapTilt = v)) }
                    }
                    LabeledSlider("Start turn", t.style.wrap ?: 0f, -180f..180f, "%.0f°".format(t.style.wrap ?: 0f)) { v ->
                        vm.updateText(t.id, record = false) { it.copy(style = it.style.copy(wrap = v)) }
                    }
                    Text("Drag the ring onto the person (waist, chest or head). Short words repeat round the ring; Size in Style sets the letter size.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Panel.BEND -> if (t != null) {
                Text("Perspective · drag the four corner dots on the video, or pick a shape", style = MaterialTheme.typography.labelLarge)
                ChipRow {
                    PerspectiveShapes.forEach { (name, corners) ->
                        Chip(t.style.perspective == corners, { vm.setPerspective(t.id, corners) }, { Text(name) }, leadingIcon = chipIcon(perspectiveIcon(name)))
                    }
                }
                // Stretch and skew are the same four corners (editor/Quad.kt), so they work with keyframed motion and export as-is.
                val q = t.style.perspective
                val sx = com.hinterlay.app.editor.Quad.stretchX(q); val sy = com.hinterlay.app.editor.Quad.stretchY(q); val aspect = remember(t.style) { com.hinterlay.app.editor.Quad.boxAspect(t.style) }; val sk = com.hinterlay.app.editor.Quad.lean(q, aspect)
                LabeledSlider("Stretch width", sx, 0.3f..3f, "%.0f%%".format(sx * 100)) { v -> vm.setPerspective(t.id, com.hinterlay.app.editor.Quad.withStretchX(t.style.perspective, v), record = false) }
                LabeledSlider("Stretch height", sy, 0.3f..3f, "%.0f%%".format(sy * 100)) { v -> vm.setPerspective(t.id, com.hinterlay.app.editor.Quad.withStretchY(t.style.perspective, v), record = false) }
                LabeledSlider("Lean", sk, -45f..45f, "%.0f°".format(sk)) { v -> vm.setPerspective(t.id, com.hinterlay.app.editor.Quad.withLean(t.style.perspective, v, aspect), record = false) }
                if (!t.isImage) Text("Bend the words into an arch (right) or a smile (left). With keyframes the bend animates too. Bending makes the text flat again.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (!t.isImage) LabeledSlider("Bend", t.bend.at(playhead), -1f..1f, "%.0f%%".format(t.bend.at(playhead) * 100)) { vm.bendText(t.id, it, record = false) }
                if (!t.isImage) TileRow {
                    listOf("Straight" to 0f, "Arch" to 0.7f, "Big arch" to 1f, "Smile" to -0.7f, "Big smile" to -1f).forEach { (n, v) ->
                        BendTile(n, v, kotlin.math.abs(t.bend.at(playhead) - v) < 0.02f) { vm.bendText(t.id, v, record = true) }
                    }
                }
            }
            Panel.BLEND -> if (t != null) {
                Text("Blend into the scene", style = MaterialTheme.typography.labelLarge)
                Text("Takes the texture and light of the video under it, so it looks painted on the wall or printed on the shirt.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LabeledSlider("Scene blend", t.sceneBlend, 0f..1f, "%.0f%%".format(t.sceneBlend * 100)) { v -> vm.updateText(t.id, record = false) { it.copy(sceneBlend = v) } }
                Text("Blend mode", style = MaterialTheme.typography.labelLarge)
                // Each mode drawn on this very frame, so it's clear what it does (and when a colour makes no change).
                val density = androidx.compose.ui.platform.LocalDensity.current
                val tw = with(density) { 68.dp.roundToPx() }; val th = with(density) { 56.dp.roundToPx() }
                val samples by androidx.compose.runtime.produceState(emptyMap<com.hinterlay.app.video.TextBlend, android.graphics.Bitmap>(),
                    t.id, t.style, t.sceneBlend, playhead / 200) { value = vm.blendSamples(t.id, tw, th) }
                TileRow {
                    com.hinterlay.app.video.TextBlend.entries.forEach { b ->
                        val img = samples[b]?.asImageBitmap()
                        OptionTile(b.label, t.blend == b, { vm.updateText(t.id) { it.copy(blend = b) } }) {
                            if (img != null) drawImage(img, dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt()))
                        }
                    }
                }
                if (samples.isEmpty()) Text("Move to a moment where the text is on screen to see each mode.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ChipRow {
                    // One-tap mixes that usually look right.
                    listOf(
                        "Painted wall" to (com.hinterlay.app.video.TextBlend.MULTIPLY to 0.7f),
                        "Neon glow" to (com.hinterlay.app.video.TextBlend.SCREEN to 0.3f),
                        "Print" to (com.hinterlay.app.video.TextBlend.OVERLAY to 0.5f),
                        "Clean" to (com.hinterlay.app.video.TextBlend.NORMAL to 0f),
                    ).forEach { (name, v) ->
                        SecondaryButton(name, { vm.updateText(t.id) { it.copy(blend = v.first, sceneBlend = v.second) } })
                    }
                }
                Text("Modes mix the letters' colour with the video: white letters vanish in Multiply, Darken and Burn and look plain in Screen, Lighten and Dodge; black ones the other way round. A colour in between (Style) shows every mode.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Panel.PHOTO -> if (c != null) {
                Text("Movement over the photo", style = MaterialTheme.typography.labelLarge)
                ChipRow {
                    com.hinterlay.app.video.PhotoMotion.entries.forEach { m ->
                        Chip(c.motion == m, {
                            vm.updateClip(c.id) { it.copy(motion = m) }
                            val p = vm.project.value; val i = p.clips.indexOfFirst { it.id == c.id }
                            if (i >= 0) { val start = p.clipStarts()[i]; vm.previewRange(start, start + p.clips[i].playedMs) }
                        }, { Text(m.label) }, leadingIcon = chipIcon(motionIcon(m)))
                    }
                }
                Text("Length", style = MaterialTheme.typography.labelLarge)
                ChipRow {
                    listOf(1500L, 2000L, 3000L, 5000L, 8000L, 10000L).forEach { ms ->
                        Chip(c.playedMs == ms, { vm.updateClip(c.id) { it.copy(trimStartMs = 0, trimEndMs = (ms * it.speed).toLong()) } }, { Text("%.1f s".format(ms / 1000f).replace(".0 s", " s")) }, leadingIcon = chipIcon(Icons.Outlined.Timer))
                    }
                }
                Text("Or drag the clip's right edge on the timeline (up to a minute).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Panel.FREEZE -> if (c != null && !c.photo) {
                var freezeMs by remember { mutableStateOf(com.hinterlay.app.video.FREEZE_DEFAULT_MS) }
                Text("Hold the picture at the playhead", style = MaterialTheme.typography.labelLarge)
                ChipRow {
                    listOf(1000L, 2000L, 3000L, 5000L).forEach { ms ->
                        Chip(freezeMs == ms, { freezeMs = ms }, { Text("${ms / 1000} s") }, leadingIcon = chipIcon(Icons.Outlined.Timer))
                    }
                }
                PrimaryButton(text = "Freeze here", icon = Icons.Outlined.PauseCircle, onClick = { vm.freezeAtPlayhead(freezeMs) },
                    modifier = Modifier.fillMaxWidth())
                Text("The frame becomes a still clip, then the video plays on. Text and effects after it move along with the video.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                        }, { Text("${s}×") }, leadingIcon = chipIcon(when { s < 1f -> Icons.Outlined.SlowMotionVideo; s == 1f -> Icons.Outlined.PlayCircleOutline; else -> Icons.Outlined.Speed }))
                    }
                }
                Text("Speed changes the clip's length and the pitch of its sound.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Panel.FILTER -> if (c != null) {
                val a = c.adjust
                val set = { f: (com.hinterlay.app.render.PhotoAdjust) -> com.hinterlay.app.render.PhotoAdjust, record: Boolean ->
                    vm.updateClip(c.id, record) { it.copy(adjust = f(it.adjust)) }
                }
                ChipRow {
                    com.hinterlay.app.render.Look.entries.forEach { look ->
                        Chip(a.look == look, { set({ it.copy(look = look) }, true) }, { Text(look.label) }, leadingIcon = chipIconFor(look.label))
                    }
                }
                LabeledSlider("Brightness", a.brightness, -1f..1f, "%+.0f".format(a.brightness * 100)) { v -> set({ it.copy(brightness = v) }, false) }
                LabeledSlider("Contrast", a.contrast, -1f..1f, "%+.0f".format(a.contrast * 100)) { v -> set({ it.copy(contrast = v) }, false) }
                LabeledSlider("Saturation", a.saturation, -1f..1f, "%+.0f".format(a.saturation * 100)) { v -> set({ it.copy(saturation = v) }, false) }
                LabeledSlider("Warmth", a.warmth, -1f..1f, "%+.0f".format(a.warmth * 100)) { v -> set({ it.copy(warmth = v) }, false) }
                LabeledSlider("Vignette", a.vignette, 0f..1f, "%.0f".format(a.vignette * 100)) { v -> set({ it.copy(vignette = v) }, false) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton("Use on all clips", { vm.edit { p -> p.copy(clips = p.clips.map { it.copy(adjust = a) }) } }, icon = Icons.Outlined.ContentCopy)
                    SecondaryButton("Reset", { set({ com.hinterlay.app.render.PhotoAdjust() }, true) }, icon = Icons.Outlined.SettingsBackupRestore)
                }
            }
            Panel.VOLUME -> if (c != null) {
                LabeledSlider("Clip sound", c.volume, 0f..2f, "%.0f%%".format(c.volume * 100)) { v -> vm.updateClip(c.id, record = false) { it.copy(volume = v) } }
                val start = project.clipStarts()[project.clips.indexOfFirst { it.id == c.id }.coerceAtLeast(0)]
                val hear = { vm.previewRange(start, start + minOf(c.playedMs, 6000)) }
                SpeechCleanUp(c.clean, c.boost,
                    onLevel = { n -> vm.updateClip(c.id) { it.copy(clean = n) }; hear() },
                    onBoost = { on -> vm.updateClip(c.id) { it.copy(boost = on) }; hear() },
                    forClip = true)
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
                    Chip(project.music == null, { vm.setMusic(null) }, { Text("None") }, leadingIcon = chipIcon(Icons.Outlined.MusicOff))
                    Music.Track.entries.forEach { tr -> Chip(project.music?.builtIn == tr, { vm.builtInMusic(tr) }, { Text(tr.label) }, leadingIcon = chipIcon(Icons.Outlined.MusicNote)) }
                    Chip(project.music?.uri != null, onPickMusic, { Text(project.music?.uri?.let { project.music?.name ?: "My song" } ?: "My song…") }, leadingIcon = chipIcon(Icons.Outlined.LibraryMusic))
                }
                // Always laid out (dimmed with no music) so choosing a track doesn't push the chips up under the finger.
                val m = project.music
                Box(Modifier.alpha(if (m != null) 1f else 0.38f)) {
                    LabeledSlider("Music volume", m?.volume ?: 1f, 0f..1.5f, m?.let { "%.0f%%".format(it.volume * 100) } ?: "Off") { v -> m?.let { vm.setMusic(it.copy(volume = v)) } }
                }
            }
            Panel.REVERSE -> if (c != null) ReversePanel(vm, c, playhead)
            Panel.VOICE -> if (v != null) {
                Text("${if (v.detached) "Detached sound" else "Voice-over"} · ${fmtTime(v.startMs)} – ${fmtTime(v.endMs)}", style = MaterialTheme.typography.labelLarge)
                val hear = { vm.previewRange(v.startMs, minOf(v.endMs, v.startMs + 6000)) }
                SpeechCleanUp(v.noise, v.boost,
                    onLevel = { n -> vm.updateVoice(v.id) { it.copy(noise = n) }; hear() },
                    onBoost = { on -> vm.updateVoice(v.id) { it.copy(boost = on) }; hear() })
                LabeledSlider("Voice volume", v.volume, 0f..2f, "%.0f%%".format(v.volume * 100)) { x -> vm.updateVoice(v.id, record = false) { it.copy(volume = x) } }
                SwitchRow("Lower the music while you speak", project.duckMusic, { vm.setDuckMusic(it) })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton("Play", { vm.previewRange(v.startMs, v.endMs) }, icon = Icons.Filled.PlayArrow)
                    SecondaryButton("Delete", { vm.deleteSelected() }, icon = Icons.Outlined.Delete)
                }
            }
            Panel.ADD -> {
                Text("Pictures and stickers sit behind the subject like text does, and move with keyframes.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton("Cut-out sticker", { onPickPicture(true) }, icon = Icons.Outlined.ContentCut)
                    SecondaryButton("Whole picture", { onPickPicture(false) }, icon = Icons.Outlined.Image)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton("My stickers", onStickers, icon = Icons.Outlined.EmojiEmotions)
                    SecondaryButton("My designs", onDesigns, icon = Icons.Outlined.Category)
                }
            }
            Panel.NONE, Panel.FX, Panel.FX_ADD -> Unit
        }
    }
}

/** Reverse the whole clip, or just a part of it (that part becomes its own backwards piece). */
@Composable
private fun ReversePanel(vm: VideoEditorViewModel, c: VideoClip, playhead: Long) {
    val project by vm.project.collectAsState()
    val idx = project.clips.indexOfFirst { it.id == c.id }
    val start = if (idx >= 0) project.clipStarts()[idx] else 0L
    val len = c.playedMs
    val here = (playhead - start).coerceIn(0, len)
    var from by remember(c.id) { mutableFloatStateOf((here.toFloat() / 1000f).coerceAtMost((len - 500).coerceAtLeast(0) / 1000f)) }
    var to by remember(c.id) { mutableFloatStateOf(minOf(len / 1000f, from + 1.5f)) }
    SwitchRow("Play the whole clip backwards", c.reversed, { vm.toggleReverse(c.id); vm.previewRange(start, start + minOf(len, 3000L)) }, subtitle = "Picture and sound")
    Text("Or reverse just a part", style = MaterialTheme.typography.labelLarge)
    LabeledSlider("From", from, 0f..(len / 1000f), "%.1f s".format(from)) { x -> from = x.coerceAtMost(to - 0.2f).coerceAtLeast(0f); vm.seek(start + (from * 1000).toLong()) }
    LabeledSlider("To", to, 0f..(len / 1000f), "%.1f s".format(to)) { x -> to = x.coerceAtLeast(from + 0.2f).coerceAtMost(len / 1000f); vm.seek(start + (to * 1000).toLong()) }
    SecondaryButton("Reverse this part", {
        vm.reversePart(c.id, (from * 1000).toLong(), (to * 1000).toLong())
        vm.previewRange(start + (from * 1000).toLong(), start + (to * 1000).toLong())
    }, enabled = to - from >= 0.2f, icon = Icons.Outlined.SettingsBackupRestore)
}

/** Shown on the preview while recording: a red dot, the time, and the microphone level. */
@Composable
private fun RecordingBadge(vm: VideoEditorViewModel, modifier: Modifier) {
    val level by vm.micLevel.collectAsState()
    val playhead by vm.playhead.collectAsState()
    Row(modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.error))
        Text("  ${fmtTime(playhead)}", style = MaterialTheme.typography.labelMedium, color = Color.White, maxLines = 1, softWrap = false)
        // A live wave: the last ~1 s of loudness scrolling left, the newest bar breathing with the voice right now.
        val take by vm.liveTake.collectAsState()
        val peaks = take?.peaks ?: FloatArray(0)
        val now by androidx.compose.animation.core.animateFloatAsState((level * 3f).coerceIn(0.05f, 1f), androidx.compose.animation.core.tween(80), label = "mic")
        androidx.compose.foundation.Canvas(Modifier.padding(start = 8.dp).width(56.dp).height(20.dp)) {
            val n = 18
            val step = size.width / n
            val mid = size.height / 2
            for (i in 0 until n) {
                val k = peaks.size - n + i
                val p = if (i == n - 1) now else if (k >= 0) (peaks[k] * 3f).coerceIn(0.05f, 1f) else 0.05f
                val h = p * (size.height / 2)
                drawLine(Color.White.copy(alpha = 0.45f + 0.55f * i / n), androidx.compose.ui.geometry.Offset(i * step + step / 2, mid - h),
                    androidx.compose.ui.geometry.Offset(i * step + step / 2, mid + h), strokeWidth = step * 0.55f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun RecordingBar(vm: VideoEditorViewModel) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Speak now. The video plays silently so only your voice is recorded.", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        PrimaryButton(text = "Stop", onClick = { vm.stopVoice() }, modifier = Modifier.padding(start = 12.dp))
    }
}

/** The stickers the user already made in Hinterlay (WhatsApp pack). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StickerSheet(onDismiss: () -> Unit, onPick: (java.io.File) -> Unit) {
    val context = LocalContext.current
    val files = remember { com.hinterlay.app.sticker.StickerStore.list(context) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 0.dp) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("My stickers", style = MaterialTheme.typography.titleLarge)
            if (files.isEmpty()) Text("No stickers yet. Make some in Stickers (from the centre button), or use a cut-out sticker from a photo.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else androidx.compose.foundation.lazy.grid.LazyVerticalGrid(androidx.compose.foundation.lazy.grid.GridCells.Fixed(4), Modifier.heightIn(max = 360.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(files.size) { i ->
                    val f = files[i]
                    val bmp = remember(f) { android.graphics.BitmapFactory.decodeFile(f.path)?.asImageBitmap() }
                    Box(Modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp)).border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)).clickable { onPick(f) }.padding(6.dp)) {
                        bmp?.let { Image(it, "Sticker", Modifier.fillMaxSize().privatePhoto()) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExportSheet(project: VideoProject, onDismiss: () -> Unit, onExport: (VideoExport.Settings) -> Unit) {
    val context = LocalContext.current
    // Manual choices are remembered for the next export.
    val prefs = remember { context.getSharedPreferences("video_export", android.content.Context.MODE_PRIVATE) }
    var manual by remember { mutableStateOf(prefs.getBoolean("manual", false)) }
    var side by remember { mutableIntStateOf(prefs.getInt("side", 1080)) }
    var fps by remember { mutableIntStateOf(prefs.getInt("fps", VideoExport.FPS)) }
    var mbps by remember { mutableFloatStateOf(prefs.getFloat("mbps", 0f)) } // 0 = picked from size and rate
    var audioOnly by remember { mutableStateOf(false) }
    // What this phone's encoder can make, for this video's shape.
    val sizeOk = remember(project.ratio) {
        VideoExport.SIZES.associate { (s, _) -> s to VideoRenderer.sizeFor(project.ratio, s).let { (w, h) -> VideoExport.encoderTakes(w, h, 30) } }
    }
    val rateOk = remember(project.ratio, side) {
        VideoExport.RATES.associateWith { r -> VideoRenderer.sizeFor(project.ratio, side).let { (w, h) -> VideoExport.encoderTakes(w, h, r) } }
    }
    LaunchedEffect(sizeOk, rateOk) {
        if (sizeOk[side] != true) side = 1080
        if (rateOk[fps] != true) fps = VideoExport.FPS
    }
    val (w, h) = VideoRenderer.sizeFor(project.ratio, if (manual) side else 1080)
    val auto = VideoExport.autoBitrate(w, h, if (manual) fps else VideoExport.FPS)
    val settings = when {
        audioOnly -> VideoExport.Settings(audioOnly = true)
        manual -> VideoExport.Settings(side, fps, if (mbps > 0f) (mbps * 1_000_000).toInt() else null)
        else -> VideoExport.Settings()
    }
    val sizeName = VideoExport.SIZES.firstOrNull { it.first == settings.shortSide }?.second ?: "${settings.shortSide}p"
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 0.dp) {
        Column(
            Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Export video", style = MaterialTheme.typography.titleLarge)
            com.hinterlay.app.ui.components.SwitchRow(
                title = "Export sound only",
                subtitle = "Saves the video's sound as an .m4a in Music",
                checked = audioOnly, onCheckedChange = { audioOnly = it },
            )
            if (!audioOnly) {
                ChipRow {
                    Chip(!manual, { manual = false; prefs.edit().putBoolean("manual", false).apply() }, { Text("Auto") }, leadingIcon = chipIcon(Icons.Outlined.AutoAwesome))
                    Chip(manual, { manual = true; prefs.edit().putBoolean("manual", true).apply() }, { Text("Manual") }, leadingIcon = chipIcon(Icons.Outlined.Tune))
                }
                if (!manual) Text("$sizeName · ${settings.fps} fps · best quality for its size", style = MaterialTheme.typography.bodyMedium)
                else {
                    Text("Resolution", style = MaterialTheme.typography.labelLarge)
                    ChipRow {
                        VideoExport.SIZES.forEach { (s, name) ->
                            Chip(side == s, { side = s; prefs.edit().putInt("side", s).apply() }, { Text(name) }, enabled = sizeOk[s] == true,
                                leadingIcon = chipIcon(if (s <= 720) Icons.Outlined.Hd else Icons.Outlined.HighQuality))
                        }
                    }
                    Text("Frame rate", style = MaterialTheme.typography.labelLarge)
                    ChipRow {
                        VideoExport.RATES.forEach { r ->
                            Chip(fps == r, { fps = r; prefs.edit().putInt("fps", r).apply() }, { Text("$r fps") }, enabled = rateOk[r] == true,
                                leadingIcon = chipIcon(Icons.Outlined.Speed))
                        }
                    }
                    LabeledSlider(
                        "Quality", if (mbps > 0f) mbps else auto / 1_000_000f, 1f..100f,
                        if (mbps > 0f) "%.1f Mbps".format(mbps) else "Auto · %.1f Mbps".format(auto / 1_000_000f),
                        icon = Icons.Outlined.HighQuality,
                    ) { mbps = (it * 2).roundToInt() / 2f; prefs.edit().putFloat("mbps", mbps).apply() }
                    if (mbps > 0f) SubtleButton("Back to auto quality", { mbps = 0f; prefs.edit().putFloat("mbps", 0f).apply() })
                    if (side > 1080 || fps > 30) Text("Bigger sizes and higher frame rates take longer to make.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            val bytes = VideoExport.estimateBytes(project, settings)
            Text("Estimated file size: ${android.text.format.Formatter.formatShortFileSize(context, bytes)}", style = MaterialTheme.typography.labelLarge)
            if (!audioOnly) {
                Text("Text behind the subject is worked out for every frame, so longer videos take a little while. A short full-screen ad plays first.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val (mark, setMark) = com.hinterlay.app.ui.components.rememberMarkToggle()
                com.hinterlay.app.ui.components.SwitchRow(
                    title = "Made with Hinterlay mark",
                    subtitle = "A small corner mark that helps friends find the app",
                    checked = mark,
                    onCheckedChange = setMark,
                )
            }
            PrimaryButton(if (audioOnly) "Export sound" else "Export", { onExport(settings) }, Modifier.fillMaxWidth(), icon = Icons.Outlined.Share)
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
                    com.hinterlay.app.ui.components.MonkeyProgress(state.progress)
                    Text("${(state.progress * 100).toInt()}% · keep the app open", style = MaterialTheme.typography.bodySmall)
                    // An ad under the progress while the video is made: it never covers the progress, and the
                    // export keeps running whether or not one loads.
                    com.hinterlay.app.ads.NativeAdCard(Modifier.fillMaxWidth())
                }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        )
        is ExportUi.Done -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Ready to share") },
            text = { Text(when {
                !state.saved -> "Couldn't save to your phone, but you can still share it."
                state.audio -> "Sound saved to Music/Hinterlay"
                else -> "Saved to Movies/Hinterlay"
            }) },
            confirmButton = {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.audio) PrimaryButton("Share", { context.safeStart(Exporter.shareAudioIntent(context, state.file)) }, Modifier.fillMaxWidth(), icon = Icons.Outlined.Share)
                    else {
                        PrimaryButton("Share to Story", { context.safeStart(Exporter.storyIntent(context, state.file, video = true)) }, Modifier.fillMaxWidth())
                        SecondaryButton("Share", { context.safeStart(Exporter.shareVideoIntent(context, state.file)) }, Modifier.fillMaxWidth(), icon = Icons.Outlined.Share)
                    }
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

/** True while the on-screen keyboard is showing. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun keyboardOpen(): Boolean = androidx.compose.foundation.layout.WindowInsets.isImeVisible

/** Voice clean-up level chips, what the chosen one does, and the speech boost switch (voice-overs and clip sound). */
@Composable
private fun SpeechCleanUp(level: NoiseReduction, boost: Boolean, onLevel: (NoiseReduction) -> Unit, onBoost: (Boolean) -> Unit, forClip: Boolean = false) {
    val context = LocalContext.current
    val ai = remember { com.hinterlay.app.audio.VoiceEnhance.aiAvailable(context) }
    Text(if (forClip) "Clean up speech in this clip" else "Voice clean-up", style = MaterialTheme.typography.labelLarge)
    ChipRow { NoiseReduction.entries.forEach { n -> Chip(level == n, { onLevel(n) }, { Text(n.label) }, leadingIcon = chipIcon(cleanIcon(n))) } }
    Text(
        when (level) {
            NoiseReduction.OFF -> if (forClip) "The clip's sound as recorded." else "Your voice as recorded."
            NoiseReduction.LIGHT -> "Softens the background and keeps the feel of the place."
            NoiseReduction.MEDIUM -> "Takes out traffic, fans, wind, hum, hiss and clicks, and keeps the voice natural."
            NoiseReduction.STRONG -> "Takes out more noise, quiets the pauses and softens faint voices in the background."
            NoiseReduction.STUDIO -> "The cleanest voice: silent pauses and quieter background voices. For very noisy places."
        } + if (level != NoiseReduction.OFF && !ai) " (Basic mode on this phone.)" else "",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    SwitchRow("Boost speech", boost, onBoost, subtitle = "Clearer, fuller voice at a steady, strong level")
}

private fun perspectiveIcon(name: String) = when (name) {
    "Left wall" -> Icons.Outlined.West
    "Right wall" -> Icons.Outlined.East
    "Floor" -> Icons.Outlined.South
    "Ceiling" -> Icons.Outlined.North
    else -> Icons.Outlined.CropSquare
}

private fun motionIcon(m: com.hinterlay.app.video.PhotoMotion) = when (m) {
    com.hinterlay.app.video.PhotoMotion.NONE -> Icons.Outlined.Image
    com.hinterlay.app.video.PhotoMotion.ZOOM_IN -> Icons.Outlined.ZoomIn
    com.hinterlay.app.video.PhotoMotion.ZOOM_OUT -> Icons.Outlined.ZoomOut
    com.hinterlay.app.video.PhotoMotion.PAN_LEFT -> Icons.Outlined.West
    com.hinterlay.app.video.PhotoMotion.PAN_RIGHT -> Icons.Outlined.East
}

private fun cleanIcon(n: NoiseReduction) = when (n) {
    NoiseReduction.OFF -> Icons.Outlined.Block
    NoiseReduction.LIGHT -> Icons.Outlined.Air
    NoiseReduction.MEDIUM -> Icons.Outlined.AutoAwesome
    NoiseReduction.STRONG -> Icons.Outlined.FilterAlt
    NoiseReduction.STUDIO -> Icons.Outlined.Mic
}

private fun fxGroupIcon(g: com.hinterlay.app.video.FxGroup) = when (g) {
    com.hinterlay.app.video.FxGroup.SUBJECT -> Icons.Outlined.Person
    com.hinterlay.app.video.FxGroup.CAMERA -> Icons.Outlined.Videocam
    com.hinterlay.app.video.FxGroup.LIGHT -> Icons.Outlined.WbSunny
    com.hinterlay.app.video.FxGroup.RETRO -> Icons.Outlined.Tv
    com.hinterlay.app.video.FxGroup.OVERLAY -> Icons.Outlined.AcUnit
    com.hinterlay.app.video.FxGroup.FRAME -> Icons.Outlined.GridView
}

/**
 * Effects: with nothing selected, the picker (tap a tile = add it at the playhead); with an effect selected, its
 * kind (tap to swap) and strength. Tiles are the effect drawn on the current frame.
 */
@Composable
private fun FxPanel(vm: VideoEditorViewModel, f: com.hinterlay.app.video.VideoFx?, playhead: Long) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val tw = with(density) { 68.dp.roundToPx() }; val th = with(density) { 56.dp.roundToPx() }
    // Tiles are drawn a group at a time (23 effects on every frame would be slow); the group follows the selection.
    var group by remember(f?.kind) { mutableStateOf(f?.kind?.group ?: com.hinterlay.app.video.FxGroup.SUBJECT) }
    val samples by produceState<Map<com.hinterlay.app.video.FxKind, android.graphics.Bitmap>>(emptyMap(), playhead / 500, group) { value = vm.fxSamples(tw, th, group) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            if (f == null) "Effects · tap one to add it at the playhead. Subject effects change only what is behind the subject."
            else "${f.kind.label} · ${fmtTime(f.startMs)} to ${fmtTime(f.endMs)}. Drag its ends on the Effects lane to change when it runs.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ChipRow {
            com.hinterlay.app.video.FxGroup.entries.forEach { g ->
                Chip(selected = group == g, onClick = { group = g }, label = { Text(g.label) }, leadingIcon = chipIcon(fxGroupIcon(g)))
            }
        }
        TileRow {
            com.hinterlay.app.video.FxKind.entries.filter { it.group == group }.forEach { k ->
                OptionTile(k.label, selected = f?.kind == k, onClick = {
                    if (f == null) vm.addFx(k) else { vm.updateFx(f.id) { it.copy(kind = k) }; vm.previewRange(f.startMs, f.endMs) }
                }) {
                    val b = samples[k]
                    if (b != null && !b.isRecycled) drawImage(b.asImageBitmap(), dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt()))
                }
            }
        }
        if (f != null) {
            LabeledSlider("Strength", f.strength, 0.1f..1f, "${(f.strength * 100).toInt()}%") { v -> vm.updateFx(f.id, record = false) { it.copy(strength = v) } }
        }
    }
}
