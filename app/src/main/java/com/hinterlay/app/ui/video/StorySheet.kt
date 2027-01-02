package com.hinterlay.app.ui.video

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.hinterlay.app.cloud.privatePhoto
import com.hinterlay.app.ui.components.PrimaryButton
import com.hinterlay.app.ui.components.SubtleButton
import com.hinterlay.app.video.StoryLook
import com.hinterlay.app.video.StoryLooks
import com.hinterlay.app.video.StoryPhoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Story: the photos the user just picked, shown in every look at once. One tap picks a look, one more adds it to
 * the video. Nothing else to learn: afterwards every piece is a normal picture or text on the timeline.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorySheet(vm: VideoEditorViewModel, uris: List<Uri>, onPickAgain: () -> Unit, onDismiss: () -> Unit) {
    var photos by remember(uris) { mutableStateOf<List<StoryPhoto>?>(null) }
    var look by remember { mutableStateOf(StoryLook.US) }
    var song by remember { mutableStateOf("") }
    val previews = remember(uris) { mutableStateMapOf<StoryLook, Bitmap>() }

    LaunchedEffect(uris) { photos = vm.storyPhotos(uris) }
    LaunchedEffect(photos, song) {
        val ps = photos?.takeIf { it.isNotEmpty() } ?: return@LaunchedEffect
        if (previews.isNotEmpty()) delay(400) // typing the song: wait for a pause
        // The chosen look first, so the tile under the finger is ready soonest.
        for (l in listOf(look) + StoryLook.entries.filter { it != look }) {
            previews[l] = withContext(Dispatchers.Default) { StoryLooks.preview(StoryLooks.plan(l, ps, song), 270) }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 0.dp,
    ) {
        Column(Modifier.padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Text("Story", style = MaterialTheme.typography.titleLarge)
                Text(
                    when {
                        photos == null -> "Finding the people in your photos…"
                        photos!!.isEmpty() -> "These photos could not be opened. Pick others."
                        else -> "Pick a look. People pop out of their frames, and every piece stays editable on the timeline."
                    },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(StoryLook.entries) { l ->
                    val sel = l == look
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier.width(112.dp).aspectRatio(9f / 16f).clip(RoundedCornerShape(14.dp))
                                .border(if (sel) 2.dp else 1.dp, if (sel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                                .clickable(enabled = photos?.isNotEmpty() == true) { look = l }.privatePhoto(),
                            contentAlignment = Alignment.Center,
                        ) {
                            previews[l]?.let { Image(it.asImageBitmap(), l.label, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                                ?: Text("…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(l.label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp),
                            color = if (sel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = song, onValueChange = { song = it.take(60) }, singleLine = true,
                    label = { Text("Song on the card (optional)") }, placeholder = { Text("Song name - Artist") },
                    modifier = Modifier.fillMaxWidth().privatePhoto(),
                )
                PrimaryButton(
                    text = "Add story", icon = Icons.Outlined.AutoAwesome, enabled = photos?.isNotEmpty() == true,
                    onClick = { photos?.takeIf { it.isNotEmpty() }?.let { vm.addStory(StoryLooks.plan(look, it, song)) }; onDismiss() },
                    modifier = Modifier.fillMaxWidth(),
                )
                SubtleButton(text = "Pick other photos", onClick = onPickAgain)
            }
        }
    }
}
