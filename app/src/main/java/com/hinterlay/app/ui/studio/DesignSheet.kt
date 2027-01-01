package com.hinterlay.app.ui.studio

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hinterlay.app.cloud.privatePhoto
import com.hinterlay.app.studio.DesignAssets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * "My designs": the user's Studio frames, for the photo and video editors. Picking one renders it to a PNG
 * and hands back the file, the design's name and its reference.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DesignSheet(onDismiss: () -> Unit, onPick: (file: File, item: DesignAssets.Item) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<DesignAssets.Item>?>(null) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { items = withContext(Dispatchers.IO) { DesignAssets.list(context) } }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 0.dp) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (busy) "Adding…" else "My designs", style = MaterialTheme.typography.titleLarge)
            val list = items
            when {
                list == null -> Unit
                list.isEmpty() -> Text(
                    "No designs yet. Make cards, logos and badges with Design in the centre button, then use them here.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                else -> LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxWidth().heightIn(max = 420.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(list, key = { it.ref }) { item ->
                        DesignTile(item, enabled = !busy) {
                            busy = true
                            scope.launch {
                                val file = withContext(Dispatchers.Default) { DesignAssets.snapshot(context, item.docId, item.frameId) }
                                busy = false
                                if (file != null) onPick(file, item)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DesignTile(item: DesignAssets.Item, enabled: Boolean = true, onClick: () -> Unit) {
    val thumb = remember(item.ref, item.thumb.lastModified()) { android.graphics.BitmapFactory.decodeFile(item.thumb.path)?.asImageBitmap() }
    Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable(enabled = enabled, onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp)).checker()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)).padding(6.dp), contentAlignment = Alignment.Center) {
            thumb?.let { Image(it, item.name, Modifier.fillMaxSize().privatePhoto(), contentScale = ContentScale.Fit) }
        }
        Text(item.name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp).privatePhoto())
    }
}
