package com.hinterlay.app.ui.video

import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hinterlay.app.video.Transition
import com.hinterlay.app.video.VideoClip
import com.hinterlay.app.video.VideoProbe
import com.hinterlay.app.video.VideoProject
import com.hinterlay.app.video.VideoText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned

private val CLIP_H = 52.dp
private val TEXT_H = 30.dp
private val LANE_ICON_W = 44.dp
private val RULER_H = 20.dp

/**
 * An item being moved by long-press and drag: a clip ([clipId]) or a text / picture ([textId]). [grab] is where the
 * finger first held it (inside the item, px), [move] how far it has gone since (px).
 */
private data class TimelineDrag(val clipId: Long?, val textId: Long?, val grab: Offset, val move: Offset = Offset.Zero)

/**
 * The timeline. The playhead stays in the middle and the tracks scroll under it, like CapCut: drag the
 * strip to scrub. [msPerDp] is the zoom (smaller = more detail). Tapping a clip or text selects it; the
 * selected item gets handles to trim (clip) or to move and resize in time (text).
 */
@Composable
fun VideoTimeline(
    vm: VideoEditorViewModel,
    project: VideoProject,
    playhead: Long,
    playing: Boolean,
    selection: Selection,
    msPerDp: Float,
    onTransitionTap: (VideoClip) -> Unit,
    modifier: Modifier = Modifier,
    onAddMusic: () -> Unit = {},
    onAddText: () -> Unit = {},
    onAddPicture: () -> Unit = {},
    onAddDesign: () -> Unit = {},
    onAddClips: () -> Unit = {},
    onAddVoice: () -> Unit = {},
    /** The "Cover" tile after the end of the video (hidden while something is selected). */
    onCover: () -> Unit = {},
    /** Long-press on a clip without moving it: the clip's sound menu (detach, mute, reattach). */
    onClipHold: (VideoClip) -> Unit = {},
    /** Two-finger pinch: the factor the fingers spread by since the last event (>1 = zoom in). */
    onZoom: (Float) -> Unit = {},
    onAddFx: () -> Unit = {},
) {
    val density = LocalDensity.current
    val scroll = rememberScrollState()
    val pxPerMs = with(density) { 1.dp.toPx() } / msPerDp
    val ink = MaterialTheme.colorScheme.onSurface

    // Keep the strip under the playhead while playing or after a seek; seek when the user drags the strip.
    LaunchedEffect(playhead, pxPerMs) {
        val target = (playhead * pxPerMs).roundToInt()
        if (!scroll.isScrollInProgress && kotlin.math.abs(scroll.value - target) > 1) scroll.scrollTo(target)
    }
    // Our own follow-scroll always lands exactly on the playhead, so any position that differs from it came from
    // the finger (a drag or the fling after it). That seeks, also while playing (which pauses, like other
    // editors), and once more where a fling comes to rest so Play starts from what is under the line.
    // The state flows are read live here: a value captured when this effect started would go stale.
    LaunchedEffect(scroll, pxPerMs) {
        var userMoved = false
        snapshotFlow { scroll.value to scroll.isScrollInProgress }.collect { (v, moving) ->
            val off = kotlin.math.abs(v - vm.playhead.value * pxPerMs)
            // While playing the strip trails the playhead by a frame or two; only a real drag is that far off.
            val slack = if (vm.playing.value) 150f * pxPerMs else 1.5f
            if (moving && off > slack) { userMoved = true; vm.seek((v / pxPerMs).toLong()) }
            else if (!moving && userMoved) { userMoved = false; if (off > 1.5f) vm.seek((v / pxPerMs).toLong()) }
        }
    }

    // Lanes, like a desktop editor: music, text, stickers & pictures, the video, voice-overs. Texts and pictures
    // that don't overlap in time share a row, so a lane only grows when things really overlap.
    val textRows = packRows(project.texts.filter { !it.isImage })
    val picRows = packRows(project.texts.filter { it.isImage && !it.isDesign })
    val designRows = packRows(project.texts.filter { it.isDesign })
    // Voice-overs: ones that overlap in time go on separate rows (each its own colour); the take being recorded
    // shows growing in the first row it fits.
    val live by vm.liveTake.collectAsState()
    val voiceSpans = project.voices.map { Triple(it.id, it.startMs, it.endMs) } +
        listOfNotNull(live?.let { Triple(LIVE_ID, it.startMs, it.startMs + it.durationMs.coerceAtLeast(1)) })
    val voiceRows = packSpans(voiceSpans)
    val fxRows = packSpans(project.fx.map { Triple(it.id, it.startMs, it.endMs) })
    val lanes = buildList {
        add(Lane(Icons.Outlined.MusicNote, "Add music", TEXT_H, onAddMusic))
        repeat(textRows.size.coerceAtLeast(1)) { add(Lane(if (it == 0) Icons.Outlined.TextFields else null, "Add text", TEXT_H, onAddText)) }
        repeat(picRows.size.coerceAtLeast(1)) { add(Lane(if (it == 0) Icons.Outlined.AddPhotoAlternate else null, "Add sticker or picture", TEXT_H, onAddPicture)) }
        repeat(designRows.size.coerceAtLeast(1)) { add(Lane(if (it == 0) Icons.Outlined.Category else null, "Add a design", TEXT_H, onAddDesign)) }
        add(Lane(Icons.Outlined.VideoLibrary, "Add clips", CLIP_H + 8.dp, onAddClips))
        repeat(voiceRows.size.coerceAtLeast(1)) { add(Lane(if (it == 0) Icons.Outlined.Mic else null, "Add a voice", TEXT_H, onAddVoice)) }
        repeat(fxRows.size.coerceAtLeast(1)) { add(Lane(if (it == 0) Icons.Outlined.AutoAwesome else null, "Add an effect", TEXT_H, onAddFx)) }
    }
    val contentH = RULER_H + lanes.fold(0.dp) { acc, l -> acc + l.height }

    // ---- Long-press and drag: clips change place; texts and pictures move in time; a picture dropped on the video
    // lane becomes a photo clip there. Lane tops (dp, from the top of the timeline) tell where the finger is.
    var drag by remember { mutableStateOf<TimelineDrag?>(null) }
    val bin = LocalClipBin.current
    // A clip pulled up out of its lane (more than a lane's height): it's headed for the bin, not a new place.
    val liftPx = with(density) { (CLIP_H * 0.9f).toPx() }
    fun lifted(d: TimelineDrag) = d.clipId != null && bin != null && d.move.y < -liftPx
    val textTop = RULER_H + TEXT_H
    val picTop = textTop + TEXT_H * textRows.size.coerceAtLeast(1)
    val designTop = picTop + TEXT_H * picRows.size.coerceAtLeast(1)
    val videoTop = designTop + TEXT_H * designRows.size.coerceAtLeast(1)
    fun laneTopOf(d: TimelineDrag): Dp = when {
        d.clipId != null -> videoTop + 4.dp
        else -> {
            val r = textRows.indexOfFirst { row -> row.any { it.id == d.textId } }
            val pr = picRows.indexOfFirst { row -> row.any { it.id == d.textId } }
            when {
                r >= 0 -> textTop + TEXT_H * r + 3.dp
                pr >= 0 -> picTop + TEXT_H * pr + 3.dp
                else -> designTop + TEXT_H * designRows.indexOfFirst { row -> row.any { it.id == d.textId } }.coerceAtLeast(0) + 3.dp
            }
        }
    }
    fun itemStartMs(d: TimelineDrag): Long = d.clipId?.let { id -> project.clipStarts()[project.clips.indexOfFirst { it.id == id }.coerceAtLeast(0)] }
        ?: project.texts.firstOrNull { it.id == d.textId }?.startMs ?: 0L
    /** Timeline time under the finger. */
    fun fingerMs(d: TimelineDrag) = itemStartMs(d) + ((d.grab.x + d.move.x) / pxPerMs).toLong()
    fun overVideoLane(d: TimelineDrag): Boolean {
        val y = with(density) { (d.grab.y + d.move.y).toDp() } + laneTopOf(d)
        return y in (videoTop - 10.dp)..(videoTop + CLIP_H + 18.dp)
    }
    /** Where a clip dropped at [ms] lands: the number of other clips whose middle is before it. */
    fun clipIndexAt(ms: Long, except: Long?): Int {
        val starts = project.clipStarts()
        return project.clips.indices.count { i -> project.clips[i].id != except && starts[i] + project.clips[i].playedMs / 2 < ms }
    }
    val dropIndex: Int? = drag?.let { d ->
        val isPicture = d.textId != null && project.texts.firstOrNull { it.id == d.textId }?.isImage == true
        if ((d.clipId != null && !lifted(d)) || (isPicture && overVideoLane(d))) clipIndexAt(fingerMs(d), d.clipId) else null
    }
    fun endDrag() {
        val d = drag ?: return
        drag = null
        val binned = bin != null && d.clipId != null && bin.over
        if (bin != null && d.clipId != null) {
            if (binned) bin.shred = ClipBinState.Shred(bin.thumb, bin.finger, bin.binCentre)
            bin.end()
        }
        when {
            binned -> vm.deleteClip(d.clipId!!)
            d.clipId != null && lifted(d) -> Unit // lifted but let go away from the bin: stays where it was
            d.clipId != null && d.move.getDistance() < with(density) { 10.dp.toPx() } -> {
                // Held but not moved: not a reorder, the clip's sound menu.
                project.clips.firstOrNull { it.id == d.clipId }?.let(onClipHold)
            }
            d.clipId != null -> {
                val target = clipIndexAt(fingerMs(d), d.clipId)
                if (target != project.clips.indexOfFirst { it.id == d.clipId }) vm.moveClipTo(d.clipId, target)
            }
            d.textId != null -> {
                val t = project.texts.firstOrNull { it.id == d.textId } ?: return
                if (t.isImage && overVideoLane(d)) vm.pictureToClip(t.id, clipIndexAt(fingerMs(d), null))
                else vm.moveTextTo(t.id, t.startMs + (d.move.x / pxPerMs).toLong())
            }
        }
    }
    val dragCallbacks = DragCallbacks(
        start = { clipId, textId, at -> drag = TimelineDrag(clipId, textId, at) },
        move = { by ->
            drag = drag?.let { it.copy(move = it.move + by) }
            drag?.let { d -> if (bin != null && d.clipId != null && bin.clipId == d.clipId) { bin.finger += by; bin.lifted = lifted(d) } }
        },
        end = { endDrag() },
        // A long-press lifted without moving ends as "cancel" (the clip's tap handler takes the finger-up): that's the
        // clip's hold menu. A real cancel (the system took the gesture) after a move just drops the drag.
        cancel = {
            val d = drag
            if (d?.clipId != null && bin != null && bin.over) endDrag() else {
            drag = null
            bin?.end()
            if (d?.clipId != null && d.move.getDistance() < with(density) { 10.dp.toPx() }) project.clips.firstOrNull { it.id == d.clipId }?.let(onClipHold) }
        },
    )

    BoxWithConstraints(modifier.fillMaxWidth().pointerInput(Unit) {
        // Pinch with two fingers zooms the timeline; taken before the strip's own scroll sees it, so the strip
        // doesn't jump. One finger still scrolls (scrubs) and long-press drags as before.
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
            do {
                val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                if (ev.changes.count { it.pressed } >= 2) {
                    val z = ev.calculateZoom()
                    if (z != 1f) onZoom(z)
                    ev.changes.forEach { it.consume() }
                }
            } while (ev.changes.any { it.pressed })
        }
    }) {
        val half = maxWidth / 2
        val totalDp = (project.durationMs / msPerDp).dp
        // Room after the end for the "+" tile; the half-screen padding gives the open space past the end.
        val after = 56.dp + COVER_W + 12.dp
        Box(Modifier.fillMaxWidth().horizontalScroll(scroll, enabled = drag == null)) {
            Column(Modifier.padding(horizontal = half).width(totalDp.coerceAtLeast(1.dp) + after)) {
                Ruler(project.durationMs, msPerDp)
                // Music: the song runs under the whole video (it loops), or an empty lane to tap.
                Box(Modifier.width(totalDp).height(TEXT_H)) {
                    val m = project.music
                    if (m != null) LaneBar(totalDp, m.name, Icons.Outlined.MusicNote, filled = false, onClick = onAddMusic)
                    else EmptyLane(totalDp, "Tap to add music", onAddMusic)
                }
                // Text rows, then sticker / picture rows.
                if (textRows.isEmpty()) Box(Modifier.width(totalDp).height(TEXT_H)) { EmptyLane(totalDp, "Tap to add text", onAddText) }
                textRows.forEach { row ->
                    Box(Modifier.width(totalDp).height(TEXT_H).zIndex(if (row.any { it.id == drag?.textId }) 2f else 0f)) {
                        row.forEach { t -> TextBar(vm, t, msPerDp, selected = selection == Selection.Text(t.id), drag = drag?.takeIf { it.textId == t.id }, callbacks = dragCallbacks) }
                    }
                }
                if (picRows.isEmpty()) Box(Modifier.width(totalDp).height(TEXT_H)) { EmptyLane(totalDp, "Tap to add sticker or picture", onAddPicture) }
                picRows.forEach { row ->
                    Box(Modifier.width(totalDp).height(TEXT_H).zIndex(if (row.any { it.id == drag?.textId }) 2f else 0f)) {
                        row.forEach { t -> TextBar(vm, t, msPerDp, selected = selection == Selection.Text(t.id), drag = drag?.takeIf { it.textId == t.id }, callbacks = dragCallbacks) }
                    }
                }
                // Designs made in Studio: pictures too, in their own lane.
                if (designRows.isEmpty()) Box(Modifier.width(totalDp).height(TEXT_H)) { EmptyLane(totalDp, "Tap to add a design", onAddDesign) }
                designRows.forEach { row ->
                    Box(Modifier.width(totalDp).height(TEXT_H).zIndex(if (row.any { it.id == drag?.textId }) 2f else 0f)) {
                        row.forEach { t -> TextBar(vm, t, msPerDp, selected = selection == Selection.Text(t.id), drag = drag?.takeIf { it.textId == t.id }, callbacks = dragCallbacks) }
                    }
                }
                // Clips, with the transition buttons sitting on each cut.
                Box(Modifier.width(totalDp + after).height(CLIP_H + 8.dp).zIndex(if (drag?.clipId != null) 2f else 1f)) {
                    val starts = project.clipStarts()
                    project.clips.forEachIndexed { i, clip ->
                        ClipBlock(
                            vm, clip, x = (starts[i] / msPerDp).dp, w = (clip.playedMs / msPerDp).dp,
                            selected = selection == Selection.Clip(clip.id), msPerDp = msPerDp,
                            drag = drag?.takeIf { it.clipId == clip.id }, callbacks = dragCallbacks,
                        )
                    }
                    // "+" after the last clip: add more videos or photos at the end.
                    Box(
                        Modifier.offset(x = totalDp + 6.dp, y = 4.dp).width(44.dp).height(CLIP_H).clip(RoundedCornerShape(8.dp))
                            .border(1.dp, ink.copy(alpha = 0.5f), RoundedCornerShape(8.dp)).clickable(onClick = onAddClips),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Filled.Add, "Add videos or photos", Modifier.size(22.dp), tint = ink) }
                    // Past the end, where the timeline runs out: the cover. Only while nothing is being edited.
                    if (selection == Selection.None) CoverTile(vm, project, Modifier.offset(x = totalDp + 56.dp, y = 4.dp), onCover)
                    // Where the dragged clip or picture would land.
                    dropIndex?.let { k ->
                        val at = if (k < starts.size) starts[k] else project.durationMs
                        Box(Modifier.offset(x = (at / msPerDp).dp - 2.dp).width(4.dp).height(CLIP_H + 8.dp).clip(RoundedCornerShape(2.dp)).background(ink))
                    }
                    project.clips.forEachIndexed { i, clip ->
                        if (i == 0) return@forEachIndexed
                        val x = (starts[i] / msPerDp).dp - 13.dp
                        Box(
                            Modifier.offset(x = x, y = (CLIP_H - 26.dp) / 2 + 4.dp).size(26.dp).clip(RoundedCornerShape(7.dp))
                                .background(if (clip.transition == Transition.NONE) MaterialTheme.colorScheme.surface else ink)
                                .border(1.dp, ink, RoundedCornerShape(7.dp)).clickable { onTransitionTap(clip) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Outlined.CompareArrows, "Transition", Modifier.size(15.dp),
                                tint = if (clip.transition == Transition.NONE) ink else MaterialTheme.colorScheme.surface)
                        }
                    }
                }
                if (voiceRows.isEmpty()) Box(Modifier.width(totalDp).height(TEXT_H)) { EmptyLane(totalDp, "Tap to add a voice", onAddVoice) }
                voiceRows.forEach { row ->
                    Box(Modifier.width(totalDp).height(TEXT_H)) {
                        row.forEach { id ->
                            val v = project.voices.firstOrNull { it.id == id }
                            if (v != null) VoiceBar(vm, v, msPerDp, selected = selection == Selection.Voice(v.id), color = voiceColor(project.voices.indexOf(v), v))
                            else live?.let { LiveTakeBar(it, msPerDp) }
                        }
                    }
                }
                if (fxRows.isEmpty()) Box(Modifier.width(totalDp).height(TEXT_H)) { EmptyLane(totalDp, "Tap to add an effect", onAddFx) }
                fxRows.forEach { row ->
                    Box(Modifier.width(totalDp).height(TEXT_H)) {
                        row.forEach { id -> project.fx.firstOrNull { it.id == id }?.let { f -> FxBar(vm, f, msPerDp, selected = selection == Selection.Fx(f.id)) } }
                    }
                }
            }
        }
        // Lane icons stay put on the left while the lanes scroll under them; each adds to its lane.
        Column(Modifier.width(LANE_ICON_W).background(
            androidx.compose.ui.graphics.Brush.horizontalGradient(0.7f to MaterialTheme.colorScheme.surface, 1f to Color.Transparent),
        )) {
            Spacer(Modifier.height(RULER_H))
            lanes.forEach { l ->
                Box(Modifier.width(LANE_ICON_W).height(l.height).then(if (l.icon != null) Modifier.clickable(onClick = l.onAdd) else Modifier), contentAlignment = Alignment.Center) {
                    if (l.icon != null) Box {
                        Icon(l.icon, l.label, Modifier.size(20.dp), tint = ink)
                        Icon(Icons.Filled.Add, null, Modifier.size(10.dp).align(Alignment.BottomEnd).offset(x = 4.dp, y = 3.dp)
                            .clip(CircleShape).background(MaterialTheme.colorScheme.surface), tint = ink)
                    }
                }
            }
        }
        // The fixed playhead.
        Box(Modifier.align(Alignment.TopCenter).width(2.dp).height(contentH).background(ink))
        Box(Modifier.align(Alignment.TopCenter).offset(y = (-3).dp).size(10.dp).clip(CircleShape).background(ink))
    }
}

private class Lane(val icon: androidx.compose.ui.graphics.vector.ImageVector?, val label: String, val height: Dp, val onAdd: () -> Unit)

/**
 * Splits texts (or pictures) into timeline rows so that bars in one row never overlap in time.
 * Called on every recomposition (e.g. while a bar is dragged), so the result should stay stable as things move.
 */
private fun packRows(items: List<VideoText>): List<List<VideoText>> {
    // First fit in the order the items were added, not sorted by time: dragging a bar past another never reorders
    // them, so bars added before the dragged one keep their rows; only it (and bars added after it that it bumps
    // into) can change row. Sorting by start time would reshuffle rows every time two starts crossed mid-drag.
    val rows = ArrayList<MutableList<VideoText>>()
    for (t in items) {
        val row = rows.firstOrNull { r -> r.none { it.startMs < t.endMs && t.startMs < it.endMs } }
        if (row != null) row.add(t) else rows.add(mutableListOf(t))
    }
    return rows
}

/** An empty lane's "tap to add" strip, across the whole video. */
@Composable
private fun EmptyLane(width: Dp, label: String, onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        Modifier.offset(y = 3.dp).width(width).height(TEXT_H - 6.dp).clip(RoundedCornerShape(6.dp))
            .border(1.dp, ink.copy(alpha = 0.25f), RoundedCornerShape(6.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) { Text(label, style = MaterialTheme.typography.labelSmall, color = ink, maxLines = 1, modifier = Modifier.padding(horizontal = 10.dp)) }
}

/** A plain full-length bar (the music lane). */
@Composable
private fun LaneBar(width: Dp, label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, filled: Boolean, onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    Box(
        Modifier.offset(y = 3.dp).width(width).height(TEXT_H - 6.dp).clip(RoundedCornerShape(6.dp))
            .background(if (filled) ink else MaterialTheme.colorScheme.surfaceContainerHighest)
            .border(1.dp, ink.copy(alpha = 0.4f), RoundedCornerShape(6.dp)).clickable(onClick = onClick),
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(13.dp), tint = if (filled) MaterialTheme.colorScheme.surface else ink)
            Text(label, style = MaterialTheme.typography.labelSmall, color = if (filled) MaterialTheme.colorScheme.surface else ink, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp))
        }
    }
}

@Composable
private fun Ruler(durationMs: Long, msPerDp: Float) {
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    val stepMs = listOf(250L, 500L, 1000L, 2000L, 5000L, 10000L).first { it / msPerDp >= 44f }
    Box(Modifier.height(20.dp).fillMaxWidth()) {
        var t = 0L
        while (t <= durationMs) {
            val x = (t / msPerDp).dp
            Box(Modifier.offset(x = x).width(1.dp).height(6.dp).background(ink))
            Text(fmtTime(t, short = true), style = MaterialTheme.typography.labelSmall, color = ink, modifier = Modifier.offset(x = x + 3.dp, y = 4.dp))
            t += stepMs
        }
    }
}

/** What a timeline item calls while it is long-pressed and dragged. */
private class DragCallbacks(
    val start: (clipId: Long?, textId: Long?, at: Offset) -> Unit,
    val move: (Offset) -> Unit,
    val end: () -> Unit,
    val cancel: () -> Unit,
)

/**
 * Long-press, then drag; the item follows the finger while [drag] is its drag. The gesture sits outside the moving
 * layer, so its coordinates stay put while the item moves (else the finger would never seem to move).
 */
private fun Modifier.longDrag(clipId: Long?, textId: Long?, drag: TimelineDrag?, cb: DragCallbacks): Modifier = this
    .pointerInput(clipId, textId) {
        detectDragGesturesAfterLongPress(
            onDragStart = { at -> cb.start(clipId, textId, at) },
            onDrag = { change, by -> change.consume(); cb.move(by) },
            onDragEnd = { cb.end() },
            onDragCancel = { cb.cancel() },
        )
    }
    .zIndex(if (drag != null) 5f else 0f)
    .graphicsLayer {
        if (drag != null) { translationX = drag.move.x; translationY = drag.move.y; scaleX = 1.04f; scaleY = 1.04f; alpha = 0.85f }
    }

@Composable
private fun ClipBlock(vm: VideoEditorViewModel, clip: VideoClip, x: Dp, w: Dp, selected: Boolean, msPerDp: Float, drag: TimelineDrag?, callbacks: DragCallbacks) {
    val context = LocalContext.current
    val ink = MaterialTheme.colorScheme.onSurface
    val thumbs = remember(clip.uri) { mutableStateMapOf<Long, Bitmap>() }
    // One thumbnail per ~56 dp of clip.
    val tileMs = (56f * msPerDp * clip.speed).toLong().coerceAtLeast(200)
    LaunchedEffect(clip.uri, clip.trimStartMs, clip.trimEndMs, tileMs) {
        var t = clip.trimStartMs
        while (t < clip.trimEndMs) {
            val key = t / 250 * 250
            if (key !in thumbs) withContext(Dispatchers.IO) { VideoProbe.thumb(context, clip.uri, key, 120) }?.let { thumbs[key] = it }
            t += tileMs
        }
    }
    val bin = LocalClipBin.current
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    // Tell the bin where the thumb is and what the clip looks like, the moment it is picked up.
    val cb = remember(callbacks, bin, clip.id) {
        DragCallbacks(
            start = { id, tid, at -> bin?.begin(clip.id, thumbs.entries.minByOrNull { it.key }?.value, rootOrigin + at); callbacks.start(id, tid, at) },
            move = callbacks.move, end = callbacks.end, cancel = callbacks.cancel,
        )
    }
    val liftedHere = drag != null && bin?.clipId == clip.id && bin.lifted
    Box(
        Modifier.offset(x = x, y = 4.dp).onGloballyPositioned { rootOrigin = it.positionInRoot() }
            .longDrag(clip.id, null, if (liftedHere) null else drag, cb)
            .graphicsLayer { if (liftedHere) alpha = 0.35f }.width(w - 2.dp).height(CLIP_H).clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable { vm.select(if (selected) Selection.None else Selection.Clip(clip.id)) }
            // Every clip has its own ring so neighbours read apart: solid for video, dashed for a photo; thick when selected.
            .drawWithContent {
                drawContent()
                val sw = (if (selected) 2.5.dp else 1.5.dp).toPx()
                val r = 8.dp.toPx()
                drawRoundRect(
                    if (selected) ink else ink.copy(alpha = 0.55f), topLeft = Offset(sw / 2, sw / 2),
                    size = androidx.compose.ui.geometry.Size(size.width - sw, size.height - sw),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(r),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(sw, pathEffect = if (clip.photo && !selected)
                        androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())) else null),
                )
            },
    ) {
        Row(Modifier.fillMaxSize()) {
            var t = clip.trimStartMs
            while (t < clip.trimEndMs) {
                val bmp = thumbs[t / 250 * 250]
                Box(Modifier.width(56.dp).fillMaxHeight()) {
                    bmp?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                }
                t += tileMs
            }
        }
        // Small badges: speed and "◀◀" for a clip that plays backwards.
        val badge = listOfNotNull(if (clip.photo) "Photo" else null,
            if (clip.audioDetached) "Sound detached" else if (!clip.photo && clip.volume < 0.01f) "Muted" else null, if (clip.reversed) "◀◀" else null, if (clip.speed != 1f) "${clip.speed}×" else null).joinToString(" ")
        if (badge.isNotEmpty()) Text(badge, style = MaterialTheme.typography.labelSmall, color = Color.White,
            modifier = Modifier.align(Alignment.TopEnd).padding(end = if (selected) 20.dp else 6.dp, top = 4.dp).background(Color(0x99000000), RoundedCornerShape(4.dp)).padding(horizontal = 4.dp))
        if (selected) {
            // Trim handles: drag the left edge to trim the start, the right edge to trim the end.
            TrimHandle(Modifier.align(Alignment.CenterStart)) { dxDp ->
                vm.updateClip(clip.id, record = false) { c -> c.copy(trimStartMs = (c.trimStartMs + (dxDp * msPerDp * c.speed).toLong()).coerceIn(0, c.trimEndMs - 300)) }
            }
            TrimHandle(Modifier.align(Alignment.CenterEnd)) { dxDp ->
                vm.updateClip(clip.id, record = false) { c -> c.copy(trimEndMs = (c.trimEndMs + (dxDp * msPerDp * c.speed).toLong()).coerceIn(c.trimStartMs + 300, c.sourceMs)) } // a photo stretches up to a minute
            }
        }
    }
}

@Composable
private fun TrimHandle(modifier: Modifier, onDragDp: (Float) -> Unit) {
    val density = LocalDensity.current
    val vm = androidx.lifecycle.viewmodel.compose.viewModel<VideoEditorViewModel>()
    Box(
        modifier.width(16.dp).fillMaxHeight().background(MaterialTheme.colorScheme.onSurface)
            .pointerInput(Unit) {
                detectHorizontalDragGestures(onDragStart = { vm.beginGesture() }) { change, dx ->
                    change.consume(); onDragDp(with(density) { dx.toDp().value })
                }
            },
        contentAlignment = Alignment.Center,
    ) { Box(Modifier.width(2.dp).height(18.dp).background(MaterialTheme.colorScheme.surface)) }
}

@Composable
private fun TextBar(vm: VideoEditorViewModel, t: VideoText, msPerDp: Float, selected: Boolean, drag: TimelineDrag?, callbacks: DragCallbacks) {
    val density = LocalDensity.current
    val ink = MaterialTheme.colorScheme.onSurface
    val paper = MaterialTheme.colorScheme.surface
    run {
        val x = (t.startMs / msPerDp).dp
        val w = ((t.endMs - t.startMs) / msPerDp).dp
        Box(
            Modifier.offset(x = x, y = 3.dp).longDrag(null, t.id, drag, callbacks).width(w).height(TEXT_H - 6.dp).clip(RoundedCornerShape(6.dp))
                .background(if (selected) ink else MaterialTheme.colorScheme.surfaceContainerHighest)
                .clickable { vm.select(if (selected) Selection.None else Selection.Text(t.id)) }
                .pointerInput(t.id, selected) {
                    if (!selected) return@pointerInput
                    // Drag the bar body to move the text (and its keyframes) in time.
                    detectHorizontalDragGestures(onDragStart = { vm.beginGesture() }) { change, dx ->
                        change.consume()
                        val d = (with(density) { dx.toDp().value } * msPerDp).toLong()
                        vm.updateText(t.id, record = false) { v -> val dd = d.coerceIn(-v.startMs, (vm.project.value.durationMs - v.endMs).coerceAtLeast(0)); v.shifted(dd) }
                    }
                },
        ) {
            Row(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (t.isImage) Icons.Outlined.Image else Icons.Outlined.TextFields, null, Modifier.size(13.dp), tint = if (selected) paper else ink)
                Text(t.style.text, style = MaterialTheme.typography.labelSmall, color = if (selected) paper else ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp))
            }
            // Keyframe diamonds. On the selected bar, tapping one jumps the playhead onto it (so its easing can be set).
            val tapKeys = if (!selected) Modifier else Modifier.pointerInput(t.keyTimes, msPerDp) {
                detectTapGestures { pos ->
                    val reach = 16.dp.toPx()
                    val hit = t.keyTimes.minByOrNull { k -> kotlin.math.abs(((k - t.startMs) / msPerDp).dp.toPx() - pos.x) }
                        ?.takeIf { k -> kotlin.math.abs(((k - t.startMs) / msPerDp).dp.toPx() - pos.x) <= reach }
                    if (hit != null) vm.seek(hit) else vm.select(Selection.None)
                }
            }
            Canvas(Modifier.fillMaxSize().then(tapKeys)) {
                t.keyTimes.forEach { k ->
                    val cx = ((k - t.startMs) / msPerDp).dp.toPx(); val cy = size.height / 2; val r = 4.5.dp.toPx()
                    val p = Path().apply { moveTo(cx, cy - r); lineTo(cx + r, cy); lineTo(cx, cy + r); lineTo(cx - r, cy); close() }
                    drawPath(p, if (selected) paper else ink)
                }
            }
            if (selected) {
                EdgeHandle(Modifier.align(Alignment.CenterStart)) { dx ->
                    val d = (dx * msPerDp).toLong(); vm.updateText(t.id, record = false) { v -> v.copy(startMs = (v.startMs + d).coerceIn(0, v.endMs - 300)) }
                }
                EdgeHandle(Modifier.align(Alignment.CenterEnd)) { dx ->
                    val d = (dx * msPerDp).toLong(); vm.updateText(t.id, record = false) { v -> v.copy(endMs = (v.endMs + d).coerceIn(v.startMs + 300, vm.project.value.durationMs.coerceAtLeast(v.startMs + 300))) }
                }
            }
        }
    }
}

/** A voice-over on the timeline; drag it (when selected) to move it in time. */
@Composable
private fun VoiceBar(vm: VideoEditorViewModel, v: com.hinterlay.app.video.VoiceOver, msPerDp: Float, selected: Boolean, color: Color) {
    val density = LocalDensity.current
    val ink = MaterialTheme.colorScheme.onSurface
    val paper = MaterialTheme.colorScheme.surface
    val w = (v.durationMs / msPerDp).dp
    val bars = with(density) { (w.toPx() / 3.dp.toPx()).toInt().coerceIn(1, 600) }
    val wave by androidx.compose.runtime.produceState(FloatArray(0), v, bars) { value = vm.waveform(v, bars) }
    Box(
        Modifier.offset(x = (v.startMs / msPerDp).dp, y = 3.dp).width(w).height(TEXT_H - 6.dp).clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = if (selected) 0.9f else 0.35f))
            .border(if (selected) 2.dp else 1.dp, if (selected) ink else color, RoundedCornerShape(6.dp))
            .drawBehind { drawWave(wave, if (selected) paper.copy(alpha = 0.55f) else color.copy(alpha = 0.9f)) }
            .clickable { vm.select(if (selected) Selection.None else Selection.Voice(v.id)) }
            .pointerInput(v.id, selected) {
                if (!selected) return@pointerInput
                detectHorizontalDragGestures(onDragStart = { vm.beginGesture() }) { change, dx ->
                    change.consume()
                    val d = (with(density) { dx.toDp().value } * msPerDp).toLong()
                    vm.updateVoice(v.id, record = false) { o -> o.copy(startMs = (o.startMs + d).coerceIn(0, (vm.project.value.durationMs - 300).coerceAtLeast(0))) }
                }
            },
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (v.detached) Icons.Outlined.MusicNote else Icons.Outlined.Mic, null, Modifier.size(13.dp), tint = if (selected) paper else ink)
            Text(if (v.detached) "Sound" else "Voice", style = MaterialTheme.typography.labelSmall, color = if (selected) paper else ink, maxLines = 1, modifier = Modifier.padding(start = 4.dp))
        }
    }
}

/** An effect on its lane: tap to select; when selected, drag the middle to move it or an end to change its length. */
@Composable
private fun FxBar(vm: VideoEditorViewModel, f: com.hinterlay.app.video.VideoFx, msPerDp: Float, selected: Boolean) {
    val density = LocalDensity.current
    val ink = MaterialTheme.colorScheme.onSurface
    val paper = MaterialTheme.colorScheme.surface
    val shape = RoundedCornerShape(6.dp)
    Box(
        Modifier.offset(x = (f.startMs / msPerDp).dp, y = 3.dp).width((f.durationMs / msPerDp).dp).height(TEXT_H - 6.dp).clip(shape)
            .background(if (selected) ink else MaterialTheme.colorScheme.surfaceContainerHighest)
            .border(if (selected) 2.dp else 1.dp, if (selected) ink else MaterialTheme.colorScheme.outline, shape)
            .clickable { vm.select(if (selected) Selection.None else Selection.Fx(f.id)) }
            .pointerInput(f.id, selected) {
                if (!selected) return@pointerInput
                detectHorizontalDragGestures(onDragStart = { vm.beginGesture() }) { change, dx ->
                    change.consume()
                    val d = (with(density) { dx.toDp().value } * msPerDp).toLong()
                    val dur = vm.project.value.durationMs
                    vm.updateFx(f.id, record = false) { o ->
                        val s = (o.startMs + d).coerceIn(0, (dur - o.durationMs).coerceAtLeast(0))
                        o.copy(startMs = s, endMs = s + o.durationMs)
                    }
                }
            },
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = if (selected) 16.dp else 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(13.dp), tint = if (selected) paper else ink)
            Text(f.kind.label, style = MaterialTheme.typography.labelSmall, color = if (selected) paper else ink, maxLines = 1, modifier = Modifier.padding(start = 4.dp))
        }
        if (selected) {
            EdgeHandle(Modifier.align(Alignment.CenterStart)) { dx ->
                val d = (dx * msPerDp).toLong(); vm.updateFx(f.id, record = false) { v -> v.copy(startMs = (v.startMs + d).coerceIn(0, v.endMs - 200)) }
            }
            EdgeHandle(Modifier.align(Alignment.CenterEnd)) { dx ->
                val d = (dx * msPerDp).toLong(); vm.updateFx(f.id, record = false) { v -> v.copy(endMs = (v.endMs + d).coerceIn(v.startMs + 200, vm.project.value.durationMs.coerceAtLeast(v.startMs + 200))) }
            }
        }
    }
}

/** The take being recorded: grows to the right as you speak, its waveform drawn live. */
@Composable
private fun LiveTakeBar(t: VideoEditorViewModel.LiveTake, msPerDp: Float) {
    val rec = MaterialTheme.colorScheme.error
    Box(
        Modifier.offset(x = (t.startMs / msPerDp).dp, y = 3.dp).width((t.durationMs / msPerDp).dp.coerceAtLeast(2.dp)).height(TEXT_H - 6.dp)
            .clip(RoundedCornerShape(6.dp)).background(rec.copy(alpha = 0.18f)).border(1.dp, rec, RoundedCornerShape(6.dp))
            .drawBehind {
                // One bar per recorded peak, placed by time so it lines up with the video above.
                val step = size.width / t.peaks.size.coerceAtLeast(1)
                val mid = size.height / 2
                t.peaks.forEachIndexed { i, p ->
                    val h = (p * 1.6f).coerceIn(0.04f, 1f) * (size.height - 4f) / 2
                    drawLine(rec, Offset(i * step + step / 2, mid - h), Offset(i * step + step / 2, mid + h), strokeWidth = (step * 0.7f).coerceIn(1f, 4f))
                }
            },
    )
}

/** Mirrored bars of [wave] (0..1 peaks) across the box. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawWave(wave: FloatArray, color: Color) {
    if (wave.isEmpty()) return
    val step = size.width / wave.size
    val mid = size.height / 2
    wave.forEachIndexed { i, p ->
        val h = (p * 1.6f).coerceIn(0.03f, 1f) * (size.height - 4f) / 2
        drawLine(color, Offset(i * step + step / 2, mid - h), Offset(i * step + step / 2, mid + h), strokeWidth = (step * 0.6f).coerceIn(1f, 3f))
    }
}

private const val LIVE_ID = -1L
private val COVER_W = 64.dp

/** The cover's picture (or a "Cover" label), tap to change it. */
@Composable
private fun CoverTile(vm: VideoEditorViewModel, project: VideoProject, modifier: Modifier, onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    val pic by androidx.compose.runtime.produceState<Bitmap?>(null, project.coverMs, project.coverImage) { value = vm.coverThumb() }
    Box(
        modifier.width(COVER_W).height(CLIP_H).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(1.5.dp, ink, RoundedCornerShape(8.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        pic?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        Text(if (project.hasCover) "Cover" else "Set\ncover", style = MaterialTheme.typography.labelSmall, color = if (pic != null) Color.White else ink,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = if (pic != null) Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0x99000000)).padding(vertical = 2.dp) else Modifier)
    }
}

/** Greedy rows for (id, start, end) spans: each goes in the first row where it overlaps nothing. */
private fun packSpans(spans: List<Triple<Long, Long, Long>>): List<List<Long>> {
    val rows = ArrayList<MutableList<Triple<Long, Long, Long>>>()
    for (sp in spans.sortedBy { it.second }) {
        val row = rows.firstOrNull { r -> r.none { it.second < sp.third && sp.second < it.third } }
        if (row != null) row.add(sp) else rows.add(mutableListOf(sp))
    }
    return rows.map { r -> r.map { it.first } }
}

/**
 * Each voice-over its own colour, so overlapping takes are told apart at a glance. Muted, no purple; a detached
 * video sound stays grey (it belongs to its clip).
 */
private val VOICE_COLORS = listOf(Color(0xFF3E8E86), Color(0xFFC0882E), Color(0xFFC2604C), Color(0xFF4A76B0), Color(0xFF7D8B39), Color(0xFFB0596F))
@Composable
private fun voiceColor(index: Int, v: com.hinterlay.app.video.VoiceOver): Color =
    if (v.detached) MaterialTheme.colorScheme.outline else VOICE_COLORS[index.coerceAtLeast(0) % VOICE_COLORS.size]

@Composable
private fun EdgeHandle(modifier: Modifier, onDragDp: (Float) -> Unit) {
    val density = LocalDensity.current
    val vm = androidx.lifecycle.viewmodel.compose.viewModel<VideoEditorViewModel>()
    Box(
        modifier.width(14.dp).fillMaxHeight().background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
            .pointerInput(Unit) { detectHorizontalDragGestures(onDragStart = { vm.beginGesture() }) { change, dx -> change.consume(); onDragDp(with(density) { dx.toDp().value }) } },
        contentAlignment = Alignment.Center,
    ) { Box(Modifier.width(2.dp).height(12.dp).background(MaterialTheme.colorScheme.onSurface)) }
}

/** 0:03.2 style time. */
fun fmtTime(ms: Long, short: Boolean = false): String {
    val s = ms / 1000; val tenth = (ms % 1000) / 100
    return if (short) "%d:%02d".format(s / 60, s % 60) else "%d:%02d.%d".format(s / 60, s % 60, tenth)
}

