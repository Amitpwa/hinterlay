package com.hinterlay.app.ui.home

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.sp
import com.hinterlay.app.cloud.Inspiration
import com.hinterlay.app.cloud.Preset
import com.hinterlay.app.ui.theme.glass
import com.hinterlay.app.ui.theme.pressScale
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.hinterlay.app.cloud.ContentRepo
import com.hinterlay.app.editor.FontChoice
import com.hinterlay.app.ui.screens.SceneRig
import com.hinterlay.app.ui.screens.SceneState
import com.hinterlay.app.ui.screens.cinematic
import com.hinterlay.app.ui.screens.wave
import com.hinterlay.app.cloud.Track
import com.hinterlay.app.data.HistoryItem
import com.hinterlay.app.ui.components.PrimaryButton
import com.hinterlay.app.ui.screens.CreationThumb

/** "Create" tab: a depth hero that shows the idea, quick ways in, your recent work and looks to try. */
@Composable
fun CreateTab(
    creations: List<HistoryItem>,
    onPhotoPicked: (Uri) -> Unit,
    onOpenCreation: (HistoryItem) -> Unit,
    onSeeAll: () -> Unit,
    onCardAction: (String) -> Unit,
    onDepthClock: () -> Unit,
    onCamera: () -> Unit,
    onStickers: () -> Unit,
    onSeeLooks: () -> Unit,
    onUseIdea: (Preset, Uri) -> Unit,
) {
    // System Photo Picker: user grants access to just the photo they choose. No storage permission.
    var pendingLook by remember { mutableStateOf<Inspiration?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val look = pendingLook
        pendingLook = null
        if (uri == null) return@rememberLauncherForActivityResult
        if (look != null) { Track.event("inspiration_used", "id" to look.id); onUseIdea(look.preset, uri) }
        else { Track.event("photo_selected"); onPhotoPicked(uri) }
    }
    val openPicker = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    val tryLook = { look: Inspiration -> pendingLook = look; openPicker() }
    val cards by ContentRepo.cards.collectAsState()
    val all by ContentRepo.inspirations.collectAsState()
    // Newest looks first (new ones are added at the top of Inspire, so they show up here on their own), then the
    // all-time favourites, which always stay.
    val heroItems = remember(all) {
        val photos = all.filter { it.preset.photo != null }
        val favourites = listOf("p1", "p14", "p9", "p5", "p13", "p6", "p16").mapNotNull { id -> photos.firstOrNull { it.id == id } }
        (photos.filterNot { it in favourites }.take(HERO_NEWEST) + favourites).distinctBy { it.id }.ifEmpty { photos.take(6) }
    }
    val trending = remember(all) { all.filter { it.preset.photo != null }.filterNot { it in heroItems }.take(8) }

    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // Header: wordmark and a greeting for the time of day.
        Column(Modifier.padding(top = 12.dp, start = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                "HINTERLAY", style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 4.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(greeting(), style = MaterialTheme.typography.headlineMedium)
        }

        LiveCards(cards, onCardAction)

        DepthHero(heroItems, onTry = tryLook, modifier = Modifier.fillMaxWidth().aspectRatio(0.8f))

        // Quick ways in: the main one filled, the rest as hairline glass tiles.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickTile("Photo", Icons.Outlined.AddPhotoAlternate, filled = true, onClick = { openPicker() }, modifier = Modifier.weight(1f))
            QuickTile("Camera", Icons.Outlined.PhotoCamera, onClick = onCamera, modifier = Modifier.weight(1f))
            QuickTile("Clock", Icons.Outlined.Schedule, onClick = onDepthClock, modifier = Modifier.weight(1f))
            QuickTile("Stickers", Icons.Outlined.EmojiEmotions, onClick = onStickers, modifier = Modifier.weight(1f))
        }

        if (creations.isNotEmpty()) {
            SectionHeader("Continue editing", "See all", onSeeAll)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(end = 4.dp)) {
                items(creations.take(8), key = { it.id }) { item ->
                    CreationThumb(
                        item,
                        Modifier.size(120.dp, 150.dp).clip(RoundedCornerShape(20.dp)).clickable { onOpenCreation(item) },
                    )
                }
            }
        }

        if (trending.isNotEmpty()) {
            SectionHeader("Looks to try", "All looks", onSeeLooks)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(end = 4.dp)) {
                items(trending, key = { it.id }) { look -> LookCard(look) { tryLook(look) } }
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Outlined.Lock, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
            Text(
                "Photos are processed on this phone and never uploaded.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(100.dp)) // clears the floating bar and its raised button
    }
}

private fun greeting(): String = when (java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)) {
    in 5..11 -> "Good morning"
    in 12..16 -> "Good afternoon"
    else -> "Good evening"
}

@Composable
private fun SectionHeader(title: String, action: String, onAction: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        com.hinterlay.app.ui.components.SubtleButton(action, onClick = onAction)
    }
}

/** A square-ish action tile: filled ink for the main action, hairline glass for the rest. Springs a little on press. */
@Composable
private fun QuickTile(label: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier, filled: Boolean = false) {
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(22.dp)
    val fb = com.hinterlay.app.fx.rememberFeedback()
    val ink = MaterialTheme.colorScheme.onSurface
    val base = if (filled) Modifier.clip(shape).background(ink) else Modifier.glass(shape, fill = 0.6f)
    Column(
        modifier.pressScale(source).then(base)
            .clickable(interactionSource = source, indication = null) { fb.select(); onClick() }
            .padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val tint = if (filled) MaterialTheme.colorScheme.surface else ink
        Icon(icon, null, tint = tint, modifier = Modifier.size(24.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = tint, maxLines = 1)
    }
}

/** A small template card: its preview at real pixel size, with the title on a soft scrim. */
@Composable
private fun LookCard(look: Inspiration, onClick: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val density = androidx.compose.ui.platform.LocalDensity.current
    val w = with(density) { 132.dp.roundToPx() }
    val preview by androidx.compose.runtime.produceState<android.graphics.Bitmap?>(null, look.preset) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            com.hinterlay.app.ui.screens.TemplateArt.preview(ctx, look.preset, w, w * 5 / 4)
        }
    }
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier.size(132.dp, 165.dp).pressScale(source).clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(interactionSource = source, indication = null, onClick = onClick),
    ) {
        preview?.let {
            androidx.compose.foundation.Image(
                it.asImageBitmap(), look.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            Modifier.fillMaxWidth().height(56.dp).align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f)))),
        )
        Text(
            look.title, style = MaterialTheme.typography.labelLarge, color = Color.White, maxLines = 1,
            modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
        )
    }
}

/** How many of the newest Inspire looks lead the Home hero before the favourites. */
private const val HERO_NEWEST = 5
