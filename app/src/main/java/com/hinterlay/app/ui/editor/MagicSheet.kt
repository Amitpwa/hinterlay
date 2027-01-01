package com.hinterlay.app.ui.editor

import com.hinterlay.app.cloud.privatePhoto
import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.hinterlay.app.cloud.Track
import com.hinterlay.app.ui.components.SubtleButton
import com.hinterlay.app.ai.MagicStyle
import com.hinterlay.app.editor.EditorViewModel
import com.hinterlay.app.fx.rememberFeedback
import com.hinterlay.app.ui.components.SecondaryButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private class Card3(val style: MagicStyle, val preview: Bitmap?)

/** Longest text the designs take; more than this can't stay readable behind a person. */
private const val MAX_WORDS = 40

/**
 * Three finished designs for this photo. Type your own words and all three say them; tap one to use it;
 * "More ideas" brings a fresh set. [instant]: opened by itself for a new photo, with "Start blank" to skip.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MagicSheet(vm: EditorViewModel, instant: Boolean, onDismiss: (used: Boolean) -> Unit) {
    val fb = rememberFeedback()
    var words by remember { mutableStateOf(vm.magicWords) }
    var round by remember { mutableIntStateOf(0) }
    var cards by remember { mutableStateOf<List<Card3>>(emptyList()) }
    var busy by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) { Track.event(if (instant) "instant_shown" else "magic_opened") }
    // A new letter or a tap on "More ideas" cancels the set being drawn and starts the next one.
    LaunchedEffect(words, round) {
        val first = cards.isEmpty()
        busy = true
        if (!first && words != vm.magicWords) kotlinx.coroutines.delay(350) // wait for a pause in typing
        vm.magicWords = words
        val styles = vm.magic(round, words)
        cards = withContext(Dispatchers.Default) { styles.map { Card3(it, vm.magicPreview(it)) } }
        busy = false
        if (first && cards.isNotEmpty()) fb.success()
    }

    ModalBottomSheet(onDismissRequest = { onDismiss(false) }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), containerColor = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 0.dp) {
        com.hinterlay.app.ui.components.SheetSound()
        // Read inside the sheet: it is its own window, so the ones outside belong to the editor behind it.
        val focus = LocalFocusManager.current
        val keyboard = LocalSoftwareKeyboardController.current
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.AutoAwesome, null)
                Text(if (instant) "  What should it say?" else "  Magic suggestions", style = MaterialTheme.typography.titleLarge)
            }
            OutlinedTextField(
                value = words,
                onValueChange = { words = it.replace('\n', ' ').take(MAX_WORDS) },
                placeholder = { Text("A name, a place, a feeling") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { keyboard?.hide(); focus.clearFocus() }),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().privatePhoto(), // typed words never reach Clarity
            )
            Text(
                if (words.isBlank()) "Or tap one of these ideas." else "Tap a design to use it.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (cards.isEmpty()) {
                Box(Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
                    if (busy) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.5.dp)
                        Text("Reading the scene…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    cards.forEach { c ->
                        Card(
                            // While a new set is being drawn these still show the old words, so they can't be picked.
                            enabled = !busy,
                            onClick = { fb.toggle(); vm.applyMagic(c.style); onDismiss(true) },
                            modifier = Modifier.weight(1f),
                            shape = MaterialTheme.shapes.large,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            ),
                        ) {
                            Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                c.preview?.let {
                                    Image(
                                        it.asImageBitmap(), "${c.style.layer.text}. ${c.style.why}", contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxWidth()
                                            // The photo's own shape, so the words are never cut off (very tall or wide photos are trimmed).
                                            .aspectRatio((it.width / it.height.toFloat()).coerceIn(0.56f, 1.5f)).clip(MaterialTheme.shapes.medium).privatePhoto(),
                                    )
                                }
                                Text(c.style.title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                SecondaryButton(
                    "More ideas",
                    onClick = { fb.select(); Track.event("magic_more"); round++ },
                    enabled = !busy,
                    icon = Icons.Outlined.Refresh,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                )
            }
            if (instant) SubtleButton("Start blank", onClick = { onDismiss(false) }, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
    }
}
