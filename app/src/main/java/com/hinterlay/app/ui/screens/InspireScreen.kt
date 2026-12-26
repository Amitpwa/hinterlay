package com.hinterlay.app.ui.screens

import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.OpenInFull
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.lazy.items as rowItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.hinterlay.app.cloud.ContentRepo
import com.hinterlay.app.cloud.Inspiration
import com.hinterlay.app.cloud.Preset
import com.hinterlay.app.cloud.privatePhoto
import com.hinterlay.app.cloud.Track
import com.hinterlay.app.render.Compositor
import com.hinterlay.app.ui.components.PrimaryButton

private val Gradients = listOf(
    listOf(Color(0xFF0D0D0D), Color(0xFF4A4A4A)),
    listOf(Color(0xFF1A1A1A), Color(0xFF8A8A8A)),
    listOf(Color(0xFF2A2A2A), Color(0xFFB8B8B8)),
    listOf(Color(0xFF111111), Color(0xFF5E5E5E)),
    listOf(Color(0xFF3A3A3A), Color(0xFF9E9E9E)),
    listOf(Color(0xFF181818), Color(0xFF6F6F6F)),
)

/** "Inspire" tab: styles curated by the owner. Tap one, pick a photo, and it is applied. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InspireScreen(onUseIdea: (Preset, Uri) -> Unit) {
    val items by ContentRepo.inspirations.collectAsState()
    var selected by remember { mutableStateOf<Inspiration?>(null) }
    var category by remember { mutableStateOf<String?>(null) }
    var shareOpen by remember { mutableStateOf(false) }
    var stylizeOpen by remember { mutableStateOf(false) }
    val categories = remember(items) { items.flatMap { it.tags }.distinct().sorted() }
    val shown = remember(items, category) { if (category == null) items else items.filter { category in it.tags } }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Inspire") }) },
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        // Masonry: cards alternate between two heights and each one drops into the shorter column.
        androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid(
            columns = androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells.Fixed(2),
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalItemSpacing = 12.dp,
        ) {
            item(span = androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan.FullLine) {
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { com.hinterlay.app.ui.components.Chip(category == null, { category = null }, { Text("All") }) }
                    rowItems(categories) { c -> com.hinterlay.app.ui.components.Chip(category == c, { category = if (category == c) null else c }, { Text(c) }) }
                }
            }
            item(span = androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan.FullLine) {
                Column(
                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("Cartoon stickers", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Turn any photo into a cartoon, comic, pop-art or pencil sticker for WhatsApp. It all runs on your phone.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    com.hinterlay.app.ui.components.SecondaryButton("Make a cartoon sticker", { stylizeOpen = true }, Modifier.fillMaxWidth())
                }
            }
            item(span = androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan.FullLine) {
                Column(
                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("Share your creation", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Made something great? Send it in. If it meets our creation standard it can be featured here, and creators whose styles others love may be invited to earn from them.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    com.hinterlay.app.ui.components.SecondaryButton("Share with the world", { shareOpen = true }, Modifier.fillMaxWidth())
                }
            }
            // A themed ad card spans the full width after every 8 looks (never inside a look).
            shown.chunked(INSPIRE_AD_EVERY).forEachIndexed { chunkIndex, chunk ->
                itemsIndexed(chunk, key = { _, it -> it.id }) { j, item ->
                    val i = chunkIndex * INSPIRE_AD_EVERY + j
                    InspirationCard(item, tall = i % 4 == 0 || i % 4 == 3, modifier = Modifier.clickable { selected = item; Track.event("inspiration_viewed", "id" to item.id) })
                }
                if (chunk.size == INSPIRE_AD_EVERY) {
                    item(key = "ad_$chunkIndex", span = androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan.FullLine) {
                        com.hinterlay.app.ads.NativeAdCard(placement = "inspire_$chunkIndex")
                    }
                }
            }
        }
    }

    if (shareOpen) ShareSheet(onDismiss = { shareOpen = false })
    if (stylizeOpen) StylizeSheet(onDismiss = { stylizeOpen = false }, onAdded = {})

    var fullView by remember { mutableStateOf<Inspiration?>(null) }
    fullView?.let { FullPreview(it) { fullView = null } }

    selected?.let { item ->
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) {
                Track.event("inspiration_used", "id" to item.id)
                selected = null
                onUseIdea(item.preset, uri)
            }
        }
        ModalBottomSheet(onDismissRequest = { selected = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), containerColor = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 0.dp) {
            com.hinterlay.app.ui.components.SheetSound()
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // The whole look at its own shape; tap to see it full screen.
                Box {
                    InspirationCard(item, Modifier.fillMaxWidth().aspectRatio(0.8f).clickable { fullView = item }, large = true)
                    Surface(
                        shape = androidx.compose.foundation.shape.CircleShape, color = Color.Black.copy(alpha = 0.45f), contentColor = Color.White,
                        modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).size(36.dp).clickable { fullView = item },
                    ) { Box(contentAlignment = Alignment.Center) { Icon(Icons.Outlined.OpenInFull, "See full screen", Modifier.size(18.dp)) } }
                }
                Text(item.title, style = MaterialTheme.typography.titleLarge)
                if (item.caption.isNotBlank()) {
                    Text(item.caption, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (item.tags.isNotEmpty()) {
                    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowItems(item.tags) { tag -> AssistChip(onClick = {}, label = { Text(tag) }) }
                    }
                }
                PrimaryButton(
                    "Use this idea on my photo",
                    icon = Icons.Outlined.AddPhotoAlternate,
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                )
                // Open this exact picture in the editor with the look on it, to change the words, fonts or anything else.
                item.preset.photo?.let { photo ->
                    com.hinterlay.app.ui.components.SecondaryButton(
                        "Edit this picture",
                        {
                            scope.launch {
                                val uri = templatePhotoUri(ctx, photo) ?: return@launch
                                Track.event("inspiration_used", "id" to item.id, "on" to "template")
                                selected = null
                                onUseIdea(item.preset, uri)
                            }
                        },
                        Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/**
 * The owner's image when there is one; otherwise the template drawn on its photo or scene. In the grid the title sits under
 * the picture, so it never covers the template's own text.
 */
@Composable
private fun InspirationCard(item: Inspiration, modifier: Modifier = Modifier, large: Boolean = false, tall: Boolean = false) {
    if (large) {
        InspirationPicture(item, modifier)
        return
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        InspirationPicture(item, Modifier.fillMaxWidth().aspectRatio(if (tall) 0.68f else 0.8f))
        Text(
            item.title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

@Composable
private fun InspirationPicture(item: Inspiration, modifier: Modifier) {
    val gradient = Gradients[(item.id.hashCode() and 0x7fffffff) % Gradients.size]
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier.clip(MaterialTheme.shapes.large).background(Brush.verticalGradient(gradient)),
        contentAlignment = Alignment.Center,
    ) {
        if (item.imageUrl != null) {
            AsyncImage(item.imageUrl, item.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            val ctx = androidx.compose.ui.platform.LocalContext.current.applicationContext
            // Drawn at the card's real pixel size (at most 1080 wide) so it stays sharp; built off the main thread and cached.
            val w = constraints.maxWidth.coerceIn(240, 1080)
            val h = if (constraints.hasBoundedHeight) (w * constraints.maxHeight / constraints.maxWidth.coerceAtLeast(1)) else w * 5 / 4
            val preview by androidx.compose.runtime.produceState<android.graphics.Bitmap?>(null, item.preset, w) {
                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { TemplateArt.preview(ctx, item.preset, w, h) }
            }
            preview?.let {
                androidx.compose.foundation.Image(
                    it.asImageBitmap(), item.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}


/**
 * Pick one of your creations and send it for review. Nothing leaves the phone until you tick the boxes and tap Send, and what
 * is sent is only that image and its text style.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShareSheet(onDismiss: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val creations = remember { com.hinterlay.app.data.HistoryStore.list(ctx) }
    var picked by remember { mutableStateOf<com.hinterlay.app.data.HistoryItem?>(null) }
    var caption by remember { mutableStateOf("") }
    var handle by remember { mutableStateOf("") }
    var own by remember { mutableStateOf(false) }
    var allow by remember { mutableStateOf(false) }
    var contact by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<com.hinterlay.app.cloud.ShareResult?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val emailOk = !contact || android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()
    val ready = picked != null && own && allow && emailOk && !busy && result == null

    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 0.dp,
    ) {
        com.hinterlay.app.ui.components.SheetSound()
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Share with the world", style = MaterialTheme.typography.titleLarge)
            Text(
                "Pick a creation. We review every entry. Featured ones appear in Inspire, and creators whose styles other people use may be invited to earn from them.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (creations.isEmpty()) {
                Text("You have no saved creations yet. Export one first, then come back.", style = MaterialTheme.typography.bodyMedium)
            } else {
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    rowItems(creations.take(20), key = { it.id }) { c ->
                        val on = picked?.id == c.id
                        CreationThumb(
                            c,
                            Modifier.size(96.dp, 120.dp).clip(MaterialTheme.shapes.medium)
                                .border(if (on) 2.dp else 1.dp, if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                                .clickable { picked = c },
                        )
                    }
                }
                androidx.compose.material3.OutlinedTextField(caption, { caption = it.take(200) }, label = { Text("A line about it (optional)") }, modifier = Modifier.fillMaxWidth().privatePhoto())
                androidx.compose.material3.OutlinedTextField(handle, { handle = it.take(40) }, label = { Text("Name to credit (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth().privatePhoto())
                com.hinterlay.app.ui.components.SwitchRow("This photo is mine to share", own, { own = it }, subtitle = "I took it, or I have permission, and nobody in it objects.")
                com.hinterlay.app.ui.components.SwitchRow("Hinterlay may feature it", allow, { allow = it }, subtitle = "Show it in the app with my credit. I can ask for it to be removed.")
                com.hinterlay.app.ui.components.SwitchRow("Contact me about earning from my styles", contact, { contact = it }, subtitle = "Optional. We only use your email for this.")
                if (contact) androidx.compose.material3.OutlinedTextField(email, { email = it }, label = { Text("Email") }, singleLine = true, modifier = Modifier.fillMaxWidth().privatePhoto())
                Text(
                    "Only the picked image and its text style are sent, and only when you tap Send. Your other photos are never uploaded.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                result?.let {
                    Text(
                        when (it) {
                            com.hinterlay.app.cloud.ShareResult.SENT -> "Sent for review. Thank you!"
                            com.hinterlay.app.cloud.ShareResult.SAVED -> "Sharing opens soon. Your entry is saved on this phone and is only sent once it opens."
                            com.hinterlay.app.cloud.ShareResult.FAILED -> "That entry could not be prepared. Please try again."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                PrimaryButton(
                    if (result == null) "Send for review" else "Done",
                    onClick = {
                        if (result != null) { onDismiss(); return@PrimaryButton }
                        val c = picked ?: return@PrimaryButton
                        busy = true
                        scope.launch { result = com.hinterlay.app.cloud.Community.submit(ctx, c, caption.trim(), handle.trim(), contact, email.trim()); busy = false }
                    },
                    enabled = ready || result != null,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                )
            }
        }
    }
}

/** One themed ad after this many looks in the Inspire grid. */
private const val INSPIRE_AD_EVERY = 8

/** Copies a template's own photo into the shared exports cache so the editor can open it like any picked photo. */
private suspend fun templatePhotoUri(context: android.content.Context, photo: String): Uri? =
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        runCatching {
            val dir = java.io.File(context.cacheDir, "exports").apply { mkdirs() }
            val file = java.io.File(dir, "inspire_$photo.webp")
            if (!file.exists()) context.assets.open("templates/$photo.webp").use { input -> file.outputStream().use { input.copyTo(it) } }
            androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull()
    }

/** The look full screen, whole picture on black; tap or back to close. */
@Composable
private fun FullPreview(item: Inspiration, onClose: () -> Unit) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onClose, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(0.8f)) {
                InspirationPicture(item, Modifier.fillMaxSize())
            }
            Icon(Icons.Outlined.Close, "Close", tint = Color.White, modifier = Modifier.align(Alignment.TopEnd).padding(top = 48.dp, end = 20.dp).size(28.dp))
        }
    }
}
