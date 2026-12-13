package com.hinterlay.app.ui.video

import android.net.Uri
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.FilterVintage
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.ViewTimeline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.hinterlay.app.ui.components.EmptyState
import com.hinterlay.app.ui.components.PrimaryButton
import com.hinterlay.app.video.VideoClip
import com.hinterlay.app.video.VideoProbe
import com.hinterlay.app.video.VideoProject
import com.hinterlay.app.video.VideoRatio
import com.hinterlay.app.video.VideoTool
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Video editor (early preview). Works today: add clips, see them on a timeline, play the selected
 * clip, choose the frame ratio. The other tools are laid out and marked "Soon" so the shape of
 * the editor is in place for the next release.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoEditorScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var project by remember { mutableStateOf(VideoProject()) }
    var selected by remember { mutableIntStateOf(0) }
    BackHandler(onBack = onBack)

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            val added = uris.map { VideoClip(it, VideoProbe.duration(context, it)) }
            project = project.copy(clips = project.clips + added)
        }
    }
    val pick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Video", style = MaterialTheme.typography.titleLarge)
                        Text("Early preview", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    PrimaryButton(
                        text = "Export",
                        enabled = false, // arrives with the encoder pass
                        onClick = {},
                        modifier = Modifier.padding(end = 12.dp),
                    )
                },
            )
        },
    ) { padding ->
        if (project.clips.isEmpty()) {
            EmptyState(
                title = "Make a video",
                body = "Add clips to start. Trimming, music and text behind people are on the way.",
                modifier = Modifier.padding(padding),
                actionLabel = "Add clips",
                actionIcon = Icons.Outlined.VideoLibrary,
                onAction = pick,
            )
            return@Scaffold
        }
        Column(Modifier.padding(padding).fillMaxSize().navigationBarsPadding()) {
            // Preview: the selected clip in the chosen frame.
            Box(Modifier.weight(1f).fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                val clip = project.clips.getOrNull(selected)
                Box(
                    Modifier.aspectRatio(project.ratio.w / project.ratio.h.toFloat())
                        .clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp)),
                ) {
                    if (clip != null) {
                        AndroidView(
                            factory = { ctx -> VideoView(ctx).apply { setOnPreparedListener { it.isLooping = true; start() } } },
                            update = { v -> if (v.tag != clip.uri) { v.tag = clip.uri; v.setVideoURI(clip.uri) } },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
            Text(
                "${project.clips.size} clip${if (project.clips.size == 1) "" else "s"} · ${formatMs(project.durationMs)}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            // Timeline: one frame per clip, width by length.
            LazyRow(
                Modifier.fillMaxWidth().height(84.dp).padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
            ) {
                itemsIndexed(project.clips) { i, clip -> ClipThumb(clip, i == selected) { selected = i } }
                item {
                    Box(
                        Modifier.size(68.dp).clip(RoundedCornerShape(12.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                            .clickable(onClick = pick),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Outlined.Add, "Add clips") }
                }
            }
            // Tools.
            LazyRow(
                Modifier.fillMaxWidth().padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
            ) {
                itemsIndexed(VideoTool.entries) { _, tool ->
                    ToolButton(tool) {
                        when {
                            !tool.ready -> Toast.makeText(context, "${tool.label} is coming soon", Toast.LENGTH_SHORT).show()
                            tool == VideoTool.Clips -> pick()
                            tool == VideoTool.Ratio -> {
                                val next = VideoRatio.entries[(project.ratio.ordinal + 1) % VideoRatio.entries.size]
                                project = project.copy(ratio = next)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ClipThumb(clip: VideoClip, selected: Boolean, onClick: () -> Unit) {
    val context = LocalContext.current
    var bmp by remember(clip.uri) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(clip.uri) { bmp = withContext(Dispatchers.IO) { VideoProbe.thumb(context, clip.uri) } }
    val w = (48 + (clip.playedMs / 1000).coerceIn(0, 40).toInt() * 3).dp
    Box(
        Modifier.width(w).height(68.dp).clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
    ) {
        bmp?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        Text(
            formatMs(clip.playedMs),
            style = MaterialTheme.typography.labelSmall,
            color = androidx.compose.ui.graphics.Color.White,
            modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp)
                .background(androidx.compose.ui.graphics.Color(0x99000000), RoundedCornerShape(6.dp)).padding(horizontal = 4.dp),
        )
    }
}

@Composable
private fun ToolButton(tool: VideoTool, onClick: () -> Unit) {
    val icon: ImageVector = when (tool) {
        VideoTool.Clips -> Icons.Outlined.VideoLibrary
        VideoTool.Trim -> Icons.Outlined.ContentCut
        VideoTool.Split -> Icons.Outlined.ViewTimeline
        VideoTool.Text -> Icons.Outlined.TextFields
        VideoTool.Music -> Icons.Outlined.MusicNote
        VideoTool.Speed -> Icons.Outlined.Speed
        VideoTool.Filters -> Icons.Outlined.FilterVintage
        VideoTool.Ratio -> Icons.Outlined.AspectRatio
    }
    Column(
        Modifier.width(76.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(vertical = 8.dp)
            .alpha(if (tool.ready) 1f else 0.45f),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        Text(tool.label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        if (!tool.ready) Text("Soon", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun formatMs(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}
