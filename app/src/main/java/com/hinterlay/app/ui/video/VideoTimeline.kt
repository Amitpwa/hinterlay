package com.hinterlay.app.ui.video

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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

private val CLIP_H = 56.dp
private val TEXT_H = 30.dp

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
    LaunchedEffect(scroll, pxPerMs) {
        snapshotFlow { scroll.value to scroll.isScrollInProgress }.collect { (v, dragging) ->
            if (dragging && !playing) vm.seek((v / pxPerMs).toLong())
        }
    }

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val half = maxWidth / 2
        val totalDp = (project.durationMs / msPerDp).dp
        Box(Modifier.fillMaxWidth().horizontalScroll(scroll)) {
            Column(Modifier.padding(horizontal = half).width(totalDp.coerceAtLeast(1.dp))) {
                Ruler(project.durationMs, msPerDp)
                // Clips, with the transition buttons sitting on each cut.
                Box(Modifier.width(totalDp).height(CLIP_H + 8.dp)) {
                    val starts = project.clipStarts()
                    project.clips.forEachIndexed { i, clip ->
                        ClipBlock(
                            vm, clip, x = (starts[i] / msPerDp).dp, w = (clip.playedMs / msPerDp).dp,
                            selected = selection == Selection.Clip(clip.id), msPerDp = msPerDp,
                        )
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
                // Text tracks: one row per text so they never overlap.
                project.texts.forEach { t -> TextBar(vm, t, msPerDp, totalDp, selected = selection == Selection.Text(t.id)) }
                // Voice-overs share one row (takes never overlap much; the later one draws on top).
                if (project.voices.isNotEmpty()) Box(Modifier.width(totalDp).height(TEXT_H)) {
                    project.voices.forEach { v -> VoiceBar(vm, v, msPerDp, selected = selection == Selection.Voice(v.id)) }
                }
            }
        }
        // The fixed playhead.
        Box(Modifier.align(Alignment.TopCenter).width(2.dp).height(20.dp + CLIP_H + 8.dp + TEXT_H.times((project.texts.size + if (project.voices.isEmpty()) 0 else 1).coerceAtLeast(1)) + 8.dp).background(ink))
        Box(Modifier.align(Alignment.TopCenter).offset(y = (-3).dp).size(10.dp).clip(CircleShape).background(ink))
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

@Composable
private fun ClipBlock(vm: VideoEditorViewModel, clip: VideoClip, x: Dp, w: Dp, selected: Boolean, msPerDp: Float) {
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
    Box(
        Modifier.offset(x = x, y = 4.dp).width(w - 2.dp).height(CLIP_H).clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(if (selected) 2.dp else 0.dp, if (selected) ink else Color.Transparent, RoundedCornerShape(8.dp))
            .clickable { vm.select(if (selected) Selection.None else Selection.Clip(clip.id)) },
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
        val badge = listOfNotNull(if (clip.reversed) "◀◀" else null, if (clip.speed != 1f) "${clip.speed}×" else null).joinToString(" ")
        if (badge.isNotEmpty()) Text(badge, style = MaterialTheme.typography.labelSmall, color = Color.White,
            modifier = Modifier.align(Alignment.TopEnd).padding(end = if (selected) 20.dp else 6.dp, top = 4.dp).background(Color(0x99000000), RoundedCornerShape(4.dp)).padding(horizontal = 4.dp))
        if (selected) {
            // Trim handles: drag the left edge to trim the start, the right edge to trim the end.
            TrimHandle(Modifier.align(Alignment.CenterStart)) { dxDp ->
                vm.updateClip(clip.id, record = false) { c -> c.copy(trimStartMs = (c.trimStartMs + (dxDp * msPerDp * c.speed).toLong()).coerceIn(0, c.trimEndMs - 300)) }
            }
            TrimHandle(Modifier.align(Alignment.CenterEnd)) { dxDp ->
                vm.updateClip(clip.id, record = false) { c -> c.copy(trimEndMs = (c.trimEndMs + (dxDp * msPerDp * c.speed).toLong()).coerceIn(c.trimStartMs + 300, c.sourceMs)) }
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
private fun TextBar(vm: VideoEditorViewModel, t: VideoText, msPerDp: Float, totalDp: Dp, selected: Boolean) {
    val density = LocalDensity.current
    val ink = MaterialTheme.colorScheme.onSurface
    val paper = MaterialTheme.colorScheme.surface
    Box(Modifier.width(totalDp).height(TEXT_H)) {
        val x = (t.startMs / msPerDp).dp
        val w = ((t.endMs - t.startMs) / msPerDp).dp
        Box(
            Modifier.offset(x = x, y = 3.dp).width(w).height(TEXT_H - 6.dp).clip(RoundedCornerShape(6.dp))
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
private fun VoiceBar(vm: VideoEditorViewModel, v: com.hinterlay.app.video.VoiceOver, msPerDp: Float, selected: Boolean) {
    val density = LocalDensity.current
    val ink = MaterialTheme.colorScheme.onSurface
    val paper = MaterialTheme.colorScheme.surface
    Box(
        Modifier.offset(x = (v.startMs / msPerDp).dp, y = 3.dp).width((v.durationMs / msPerDp).dp).height(TEXT_H - 6.dp).clip(RoundedCornerShape(6.dp))
            .background(if (selected) ink else MaterialTheme.colorScheme.surfaceContainerHighest)
            .border(1.dp, ink.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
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
            Icon(Icons.Outlined.Mic, null, Modifier.size(13.dp), tint = if (selected) paper else ink)
            Text("Voice", style = MaterialTheme.typography.labelSmall, color = if (selected) paper else ink, maxLines = 1, modifier = Modifier.padding(start = 4.dp))
        }
    }
}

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

