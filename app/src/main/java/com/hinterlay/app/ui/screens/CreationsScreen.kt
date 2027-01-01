package com.hinterlay.app.ui.screens

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.hinterlay.app.cloud.privatePhoto
import com.hinterlay.app.data.HistoryItem
import com.hinterlay.app.data.HistoryStore
import com.hinterlay.app.data.Referral
import com.hinterlay.app.video.SavedVideo
import com.hinterlay.app.video.VideoDraft
import com.hinterlay.app.video.VideoStore
import com.hinterlay.app.ui.safeStart
import com.hinterlay.app.wallpaper.WallpaperStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

/** Loads saved creations (from this device only). */
@Composable
fun rememberCreations(reloadKey: Any? = Unit): androidx.compose.runtime.snapshots.SnapshotStateList<HistoryItem> {
    val context = LocalContext.current
    val items = remember { mutableStateListOf<HistoryItem>() }
    LaunchedEffect(reloadKey) {
        val loaded = withContext(Dispatchers.IO) { HistoryStore.list(context) }
        items.clear(); items.addAll(loaded)
    }
    return items
}

@Composable
fun CreationThumb(item: HistoryItem, modifier: Modifier = Modifier) {
    var thumb by remember(item.id) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(item.id) {
        thumb = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(item.thumb.path)?.asImageBitmap() }
    }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        thumb?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().privatePhoto()) } // hidden from Clarity
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreationsScreen(
    items: androidx.compose.runtime.snapshots.SnapshotStateList<HistoryItem>,
    onBack: (() -> Unit)?,
    onOpen: (HistoryItem) -> Unit,
    onOpenStickers: () -> Unit,
    onPick: ((android.net.Uri) -> Unit)? = null,
    onOpenDraft: ((String) -> Unit)? = null,
    /** Opens a Studio design (its document id) from the Designs chip. */
    onOpenDesign: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    // Studio designs, shown under the Designs chip.
    val designs = remember { mutableStateListOf<com.hinterlay.app.studio.DesignAssets.Item>() }
    LaunchedEffect(Unit) {
        if (onOpenDesign != null) designs.addAll(withContext(Dispatchers.IO) { com.hinterlay.app.studio.DesignAssets.list(context) })
    }
    // Videos: drafts (not exported yet) on top, exported ones mixed in with the photos below, newest first.
    val drafts = remember { mutableStateListOf<VideoDraft>() }
    val videos = remember { mutableStateListOf<SavedVideo>() }
    LaunchedEffect(Unit) {
        val (d, v) = withContext(Dispatchers.IO) { VideoStore.drafts(context) to VideoStore.library(context) }
        drafts.clear(); drafts.addAll(d); videos.clear(); videos.addAll(v)
    }
    val allEntries = (items.map { LibEntry.Photo(it) } + videos.map { LibEntry.Video(it) }).sortedByDescending { it.time }
    // Folders and search (both on this phone only).
    var folders by remember { mutableStateOf(com.hinterlay.app.data.FolderState()) }
    var foldersLoaded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { folders = withContext(Dispatchers.IO) { com.hinterlay.app.data.LibraryFolders.load(context) }; foldersLoaded = true }
    fun setFolders(f: com.hinterlay.app.data.FolderState) {
        folders = f
        saveFolders(context, f)
    }
    var currentFolder by remember { mutableStateOf<String?>(null) }
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val searchText = remember { androidx.compose.runtime.mutableStateMapOf<String, Triple<List<String>, String, Boolean>>() }
    LaunchedEffect(items.size, videos.size, searching) {
        if (!searching) return@LaunchedEffect
        val fmt = DateFormat.getDateInstance(DateFormat.MEDIUM)
        val missing = allEntries.filter { it.key !in searchText }
        val found = withContext(Dispatchers.IO) {
            missing.associate { e ->
                e.key to when (e) {
                    is LibEntry.Photo -> Triple(com.hinterlay.app.data.LibrarySearch.photoWords(e.item), fmt.format(Date(e.time)), false)
                    is LibEntry.Video -> Triple(com.hinterlay.app.data.LibrarySearch.videoWords(e.video.project), fmt.format(Date(e.time)), true)
                }
            }
        }
        searchText.putAll(found)
    }
    // Forget deleted creations in the folder file once everything has loaded.
    LaunchedEffect(foldersLoaded, items.size, videos.size) {
        if (foldersLoaded && folders.assign.isNotEmpty()) {
            val pruned = folders.prune(allEntries.map { it.key }.toSet())
            if (pruned != folders && allEntries.isNotEmpty()) setFolders(pruned)
        }
    }
    val showDesigns = currentFolder == DESIGNS_FOLDER
    val entries = if (showDesigns) emptyList() else allEntries.filter { e ->
        (currentFolder == null || folders.assign[e.key] == currentFolder) &&
            (query.isBlank() || searchText[e.key]?.let { (w, d, v) ->
                com.hinterlay.app.data.LibrarySearch.matches(query, com.hinterlay.app.data.SearchText(w, d, v, folders.folderOf(e.key)?.name))
            } == true)
    }
    val filtering = currentFolder != null || query.isNotBlank()
    var moveTarget by remember { mutableStateOf<String?>(null) }
    var nameDialog by remember { mutableStateOf<Pair<com.hinterlay.app.data.LibFolder?, String?>?>(null) } // (folder to rename, entry to move into the new one)
    var deleteFolder by remember { mutableStateOf<com.hinterlay.app.data.LibFolder?>(null) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { androidx.compose.material3.SnackbarHostState() }
    var stickerTarget by remember { mutableStateOf<HistoryItem?>(null) }
    // Ids currently peeling away with the page-curl before they are removed from the list.
    val curling = remember { mutableStateListOf<String>() }

    fun makeStickers(item: HistoryItem, starter: Boolean) {
        scope.launch {
            snackbar.showSnackbar("Making sticker${if (starter) "s" else ""}…", duration = androidx.compose.material3.SnackbarDuration.Indefinite)
        }
        scope.launch {
            val added = withContext(Dispatchers.Default) {
                val src = BitmapFactory.decodeFile(item.source.path) ?: return@withContext 0
                val fg = if (item.foreground.exists()) BitmapFactory.decodeFile(item.foreground.path) else null
                val layers = HistoryStore.layers(item)
                runCatching {
                    if (starter) com.hinterlay.app.sticker.StickerStore.addStarterPack(context, src, fg, layers, HistoryStore.subjectEdit(item))
                    else if (com.hinterlay.app.sticker.StickerStore.add(context, src, fg, layers, com.hinterlay.app.sticker.StickerStore.Style.WITH_TEXT, HistoryStore.subjectEdit(item))) 1 else 0
                }.getOrDefault(0)
            }
            snackbar.currentSnackbarData?.dismiss()
            val total = com.hinterlay.app.sticker.StickerStore.list(context).size
            val min = com.hinterlay.app.sticker.StickerStore.MIN_STICKERS
            val message = when {
                added == 0 -> "Couldn't make a sticker. The pack may be full."
                total >= min -> "Added $added. Your pack is ready for WhatsApp."
                else -> "Added $added. $total of $min needed. Make ${min - total} more."
            }
            val result = snackbar.showSnackbar(message, actionLabel = "Open stickers", duration = androidx.compose.material3.SnackbarDuration.Long)
            if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) onOpenStickers()
        }
    }

    moveTarget?.let { key ->
        MoveToFolderDialog(folders, folders.assign[key],
            onMove = { id -> setFolders(folders.move(key, id)); moveTarget = null },
            onNew = { nameDialog = null to key; moveTarget = null },
            onDismiss = { moveTarget = null })
    }
    nameDialog?.let { (rename, moveKey) ->
        FolderNameDialog(
            title = if (rename != null) "Rename folder" else "New folder", initial = rename?.name ?: "",
            confirm = if (rename != null) "Rename" else "Create",
            onDone = { name ->
                if (rename != null) setFolders(folders.rename(rename.id, name))
                else {
                    val (next, f) = folders.add(name)
                    setFolders(if (moveKey != null) next.move(moveKey, f.id) else next)
                    if (moveKey == null) currentFolder = f.id
                }
                nameDialog = null
            },
            onDismiss = { nameDialog = null })
    }
    deleteFolder?.let { f ->
        DeleteFolderDialog(f.name, onConfirm = { setFolders(folders.remove(f.id)); if (currentFolder == f.id) currentFolder = null; deleteFolder = null },
            onDismiss = { deleteFolder = null })
    }

    stickerTarget?.let { target ->
        StickerChoiceDialog(
            existing = com.hinterlay.app.sticker.StickerStore.list(context).size,
            onJustOne = { stickerTarget = null; makeStickers(target, false) },
            onStarterPack = { stickerTarget = null; makeStickers(target, true) },
            onDismiss = { stickerTarget = null },
        )
    }

    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        snackbarHost = { androidx.compose.material3.SnackbarHost(snackbar) },
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text(if (onBack == null) "Library" else "My creations") },
                navigationIcon = { if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    if (allEntries.isNotEmpty() && !searching) IconButton(onClick = { searching = true }) { Icon(Icons.Outlined.Search, "Search") }
                },
            )
        },
    ) { padding ->
        if (items.isEmpty() && videos.isEmpty() && drafts.isEmpty() && designs.isEmpty()) {
            val picker = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
            ) { uri -> if (uri != null) onPick?.invoke(uri) }
            com.hinterlay.app.ui.components.EmptyState(
                title = "Your creations live here",
                body = "Everything you export is kept on this phone only, so you can edit or share it again any time.",
                modifier = Modifier.padding(padding),
                actionLabel = if (onPick != null) "Pick a photo" else null,
                actionIcon = Icons.Outlined.PhotoLibrary,
                onAction = {
                    picker.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
            )        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (allEntries.isNotEmpty() || designs.isNotEmpty()) item(key = "tools", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (searching) LibrarySearchField(query, { query = it }, onClose = { query = ""; searching = false })
                        LibraryFolderBar(folders, currentFolder, allEntries.size,
                            onSelect = { currentFolder = it }, onNew = { nameDialog = null to null },
                            onRename = { nameDialog = it to null }, onDelete = { deleteFolder = it }, designs = designs.size)
                    }
                }
                if (showDesigns) {
                    item(key = "designs-note", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                        Text("Cards, logos and badges you made in Design. Tap one to keep working on it.", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    items(designs, key = { "d" + it.ref }) { d ->
                        com.hinterlay.app.ui.studio.DesignTile(d) { onOpenDesign?.invoke(d.ref) }
                    }
                }
                if (filtering && entries.isEmpty() && !showDesigns) item(key = "nothing", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                    Text(if (query.isNotBlank()) "Nothing matches \"${query.trim()}\". Try a word you wrote on it, a month like \"Dec\", or photo / video."
                        else "No creations in this folder yet. Open a creation's menu and pick Move to folder.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 24.dp))
                }
                if (drafts.isNotEmpty() && onOpenDraft != null && !filtering) {
                    item(key = "drafts", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                        DraftsRow(drafts, onOpenDraft, onDelete = { d ->
                            drafts.remove(d); scope.launch(Dispatchers.IO) { VideoStore.deleteDraft(context, d.id) }
                        })
                    }
                    item(key = "creations-title", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                        Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Creations", style = MaterialTheme.typography.titleMedium)
                            if (entries.isEmpty()) Text("Photos and videos you export appear here.", style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                val videoCell: @Composable androidx.compose.foundation.lazy.grid.LazyGridItemScope.(SavedVideo) -> Unit = { v ->
                    VideoCard(v,
                        curling = curling.contains(v.id),
                        onCurled = { scope.launch(Dispatchers.IO) { VideoStore.deleteSaved(v) }; curling.remove(v.id); videos.remove(v) },
                        onDelete = { if (!curling.contains(v.id)) curling.add(v.id) },
                        onMove = { moveTarget = "v" + v.id },
                        onEditAgain = if (onOpenDraft != null) ({
                            scope.launch { withContext(Dispatchers.IO) { VideoStore.draftFrom(context, v) }?.let(onOpenDraft) }
                        }) else null,
                        modifier = Modifier.animateItem(),
                    )
                }
                val cell: @Composable androidx.compose.foundation.lazy.grid.LazyGridItemScope.(HistoryItem) -> Unit = { item ->
                    var menu by remember { mutableStateOf(false) }
                    com.hinterlay.app.ui.components.PageCurlBox(
                        curling = curling.contains(item.id),
                        onCurled = {
                            scope.launch(Dispatchers.IO) { HistoryStore.delete(item) }
                            curling.remove(item.id)
                            items.remove(item)
                        },
                        modifier = Modifier.animateItem(),
                    ) {
                    Card(border = com.hinterlay.app.ui.components.hairline(),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        modifier = Modifier.clickable { onOpen(item) },
                    ) {
                        Box {
                            CreationThumb(item, Modifier.fillMaxWidth().aspectRatio(0.8f))
                            Box(Modifier.align(Alignment.TopEnd)) {
                                IconButton(onClick = { menu = true }) {
                                    Icon(Icons.Filled.MoreVert, "Options", tint = androidx.compose.ui.graphics.Color.White)
                                }
                                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                    DropdownMenuItem(
                                        text = { Text("Share & earn ad-free") },
                                        leadingIcon = { Icon(Icons.Outlined.Share, null) },
                                        onClick = { menu = false; context.safeStart(Referral.shareIntent(context, item.result)) },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Set as 3D wallpaper") },
                                        leadingIcon = { Icon(Icons.Outlined.AutoAwesome, null) },
                                        onClick = {
                                            menu = false
                                            scope.launch {
                                                val ok = withContext(Dispatchers.Default) { WallpaperStore.writeFromHistory(context, item) }
                                                if (ok) context.safeStart(WallpaperStore.setIntent(context))
                                                else Toast.makeText(context, "Couldn't prepare the wallpaper", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Make WhatsApp sticker") },
                                        leadingIcon = { Icon(Icons.Outlined.EmojiEmotions, null) },
                                        onClick = { menu = false; stickerTarget = item },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Move to folder") },
                                        leadingIcon = { Icon(Icons.Outlined.Folder, null) },
                                        onClick = { menu = false; moveTarget = "p" + item.id },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Delete") },
                                        leadingIcon = { Icon(Icons.Outlined.Delete, null) },
                                        onClick = {
                                            menu = false
                                            if (!curling.contains(item.id)) curling.add(item.id)
                                        },
                                    )
                                }
                            }
                        }
                        Text(
                            DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(item.createdAt)),
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                    }
                }
                // Your first creations come first; the themed ad sits after them as its own full-width card.
                val entry: @Composable androidx.compose.foundation.lazy.grid.LazyGridItemScope.(LibEntry) -> Unit = { e ->
                    when (e) { is LibEntry.Photo -> cell(e.item); is LibEntry.Video -> videoCell(e.video) }
                }
                items(entries.take(LIBRARY_AD_AFTER), key = { it.key }) { entry(it) }
                if (entries.size > LIBRARY_AD_AFTER || (!filtering && entries.isNotEmpty())) item(key = "ad", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                    com.hinterlay.app.ads.NativeAdCard(placement = "library")
                }
                items(entries.drop(LIBRARY_AD_AFTER), key = { it.key }) { entry(it) }
            }
        }
    }
}

/** One writer, in order: two quick folder changes can never be saved the wrong way round. */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
private val folderWriter = kotlinx.coroutines.CoroutineScope(Dispatchers.IO.limitedParallelism(1))

/** Saves the folder file off the main thread. */
private fun saveFolders(context: android.content.Context, f: com.hinterlay.app.data.FolderState) {
    folderWriter.launch { runCatching { com.hinterlay.app.data.LibraryFolders.save(context.applicationContext, f) } }
}

/** The themed ad card in Library comes after this many creations. */
private const val LIBRARY_AD_AFTER = 4

/** One card in the Library grid: a photo creation or an exported video. */
private sealed class LibEntry(val key: String, val time: Long) {
    class Photo(val item: HistoryItem) : LibEntry("p" + item.id, item.createdAt)
    class Video(val video: SavedVideo) : LibEntry("v" + video.id, video.createdAt)
}

private fun clock(ms: Long): String { val s = (ms + 500) / 1000; return "%d:%02d".format(s / 60, s % 60) }

@Composable
private fun FileThumb(file: java.io.File, modifier: Modifier) {
    var thumb by remember(file.path) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(file.path, file.lastModified()) { thumb = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(file.path)?.asImageBitmap() } }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        thumb?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().privatePhoto()) } // hidden from Clarity
    }
}

/** Videos still being made, newest first; tap one to carry on. */
@Composable
private fun DraftsRow(drafts: List<VideoDraft>, onOpen: (String) -> Unit, onDelete: (VideoDraft) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Drafts", style = MaterialTheme.typography.titleMedium)
        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(drafts.size, key = { drafts[it].id }) { i ->
                val d = drafts[i]
                var menu by remember { mutableStateOf(false) }
                Column(Modifier.width(112.dp).clip(MaterialTheme.shapes.medium).clickable { onOpen(d.id) }) {
                    Box {
                        FileThumb(d.thumb, Modifier.fillMaxWidth().aspectRatio(9f / 14f).clip(MaterialTheme.shapes.medium))
                        Text(clock(d.durationMs), style = MaterialTheme.typography.labelSmall, color = androidx.compose.ui.graphics.Color.White,
                            modifier = Modifier.align(Alignment.BottomStart).padding(6.dp)
                                .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f), MaterialTheme.shapes.small).padding(horizontal = 5.dp, vertical = 1.dp))
                        Box(Modifier.align(Alignment.TopEnd)) {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Draft options", tint = androidx.compose.ui.graphics.Color.White) }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text("Delete draft") }, leadingIcon = { Icon(Icons.Outlined.Delete, null) }, onClick = { menu = false; onDelete(d) })
                            }
                        }
                    }
                    Text(
                        android.text.format.DateUtils.getRelativeTimeSpanString(d.updatedAt, System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS).toString(),
                        style = MaterialTheme.typography.labelMedium, maxLines = 1,
                        modifier = Modifier.padding(top = 6.dp, start = 2.dp),
                    )
                }
            }
        }
    }
}

/** An exported video: tap to play it, menu to share, edit again or delete. */
@Composable
private fun VideoCard(
    v: SavedVideo, curling: Boolean, onCurled: () -> Unit, onDelete: () -> Unit, onMove: () -> Unit, onEditAgain: (() -> Unit)?, modifier: Modifier,
) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    com.hinterlay.app.ui.components.PageCurlBox(curling = curling, onCurled = onCurled, modifier = modifier) {
        Card(border = com.hinterlay.app.ui.components.hairline(),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            modifier = Modifier.clickable {
                val uri = com.hinterlay.app.export.Exporter.contentUri(context, v.video)
                context.safeStart(android.content.Intent(android.content.Intent.ACTION_VIEW).setDataAndType(uri, "video/mp4")
                    .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION))
            },
        ) {
            Box {
                FileThumb(v.thumb, Modifier.fillMaxWidth().aspectRatio(0.8f))
                Icon(Icons.Filled.PlayArrow, "Play", tint = androidx.compose.ui.graphics.Color.White,
                    modifier = Modifier.align(Alignment.Center).size(44.dp)
                        .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.45f), androidx.compose.foundation.shape.CircleShape).padding(8.dp))
                Text(clock(v.durationMs), style = MaterialTheme.typography.labelSmall, color = androidx.compose.ui.graphics.Color.White,
                    modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
                        .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f), MaterialTheme.shapes.small).padding(horizontal = 5.dp, vertical = 1.dp))
                Box(Modifier.align(Alignment.TopEnd)) {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Options", tint = androidx.compose.ui.graphics.Color.White) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Share") }, leadingIcon = { Icon(Icons.Outlined.Share, null) },
                            onClick = { menu = false; context.safeStart(com.hinterlay.app.export.Exporter.shareVideoIntent(context, v.video)) })
                        if (onEditAgain != null) DropdownMenuItem(text = { Text("Edit again") }, leadingIcon = { Icon(Icons.Outlined.Edit, null) },
                            onClick = { menu = false; onEditAgain() })
                        DropdownMenuItem(text = { Text("Move to folder") }, leadingIcon = { Icon(Icons.Outlined.Folder, null) },
                            onClick = { menu = false; onMove() })
                        DropdownMenuItem(text = { Text("Delete") }, leadingIcon = { Icon(Icons.Outlined.Delete, null) },
                            onClick = { menu = false; onDelete() })
                    }
                }
            }
            Text(
                DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(v.createdAt)),
                style = MaterialTheme.typography.labelLarge, maxLines = 1,
                modifier = Modifier.padding(12.dp),
            )
        }
    }
}
