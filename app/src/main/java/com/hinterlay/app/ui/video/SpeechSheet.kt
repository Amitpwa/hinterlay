package com.hinterlay.app.ui.video

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.hinterlay.app.audio.Speech
import com.hinterlay.app.ui.components.Chip
import com.hinterlay.app.ui.components.LabeledSlider
import com.hinterlay.app.ui.components.PrimaryButton
import com.hinterlay.app.ui.components.SecondaryButton
import com.hinterlay.app.ui.components.SwitchRow
import com.hinterlay.app.ui.components.TonalButton
import com.hinterlay.app.ui.components.chipIcon
import kotlinx.coroutines.launch

/** "Add a voice": record with the mic, or have the phone read text out (like an Insert menu). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceChoiceSheet(onDismiss: () -> Unit, onRecord: () -> Unit, onSpeech: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 0.dp) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Add a voice", style = MaterialTheme.typography.titleLarge)
            PrimaryButton("Record with the mic", onRecord, Modifier.fillMaxWidth(), icon = Icons.Outlined.Mic)
            SecondaryButton("Text to speech", onSpeech, Modifier.fillMaxWidth(), icon = Icons.Outlined.RecordVoiceOver)
            Text("Text to speech uses the voices on your phone, so your words stay on the device.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * Type, pick a voice, hear it, add it: the speech becomes a voice-over at the playhead (and, if wanted, the same
 * words as a timed text).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpeechSheet(vm: VideoEditorViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val speech = remember { Speech(context) }
    DisposableEffect(Unit) { onDispose { speech.close() } }
    val ready by speech.ready.collectAsState()
    val voices = remember(ready) { if (ready == true) speech.voices() else emptyMap() }
    var text by remember { mutableStateOf("") }
    var lang by remember(voices) { mutableStateOf(voices.keys.firstOrNull()) }
    var voice by remember(lang) { mutableStateOf(voices[lang]?.firstOrNull()) }
    var rate by remember { mutableFloatStateOf(1f) }
    var pitch by remember { mutableFloatStateOf(1f) }
    var asText by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = { speech.stop(); onDismiss() }, containerColor = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 0.dp) {
        Column(
            Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Text to speech", style = MaterialTheme.typography.titleLarge)
            when (ready) {
                null -> Text("Starting the phone's speech engine…", style = MaterialTheme.typography.bodyMedium)
                false -> Text("This phone has no speech engine. Install \"Speech Services by Google\" from Play, then try again.", style = MaterialTheme.typography.bodyMedium)
                true -> {
                    OutlinedTextField(
                        text, { text = it.take(speech.maxLength) }, Modifier.fillMaxWidth().heightIn(min = 96.dp),
                        placeholder = { Text("Type what the voice should say") },
                    )
                    if (voices.isEmpty()) Text("No voices are installed. Add one in Settings > Text-to-speech output.", style = MaterialTheme.typography.bodySmall)
                    else {
                        Text("Language", style = MaterialTheme.typography.labelLarge)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            voices.keys.forEach { l -> Chip(lang == l, { lang = l }, { Text(l.displayName) }, leadingIcon = chipIcon(Icons.Outlined.Language)) }
                        }
                        val list = voices[lang].orEmpty()
                        if (list.size > 1) {
                            Text("Voice", style = MaterialTheme.typography.labelLarge)
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                list.forEachIndexed { i, v -> Chip(voice == v, { voice = v; speech.preview(sample(text), v, rate, pitch) }, { Text("Voice ${i + 1}") }, leadingIcon = chipIcon(Icons.Outlined.RecordVoiceOver)) }
                            }
                        }
                    }
                    LabeledSlider("Speed", rate, 0.5f..2f, "%.1fx".format(rate)) { rate = (it * 10).toInt() / 10f }
                    LabeledSlider("Pitch", pitch, 0.5f..2f, "%.1f".format(pitch)) { pitch = (it * 10).toInt() / 10f }
                    SwitchRow(title = "Also add the words as text", subtitle = "Shown on the video while they are spoken", checked = asText, onCheckedChange = { asText = it }, icon = Icons.Outlined.Subtitles)
                    TonalButton("Preview", { speech.preview(sample(text), voice, rate, pitch) }, Modifier.fillMaxWidth(), icon = Icons.Outlined.PlayArrow, enabled = text.isNotBlank())
                    PrimaryButton(if (busy) "Making the voice…" else "Add to video", {
                        busy = true
                        scope.launch {
                            val f = java.io.File(java.io.File(context.filesDir, "video/voice").apply { mkdirs() }, "tts_${System.currentTimeMillis()}.wav")
                            val ms = speech.toVoiceOver(text.trim(), voice, rate, pitch, f)
                            busy = false
                            if (ms == null) android.widget.Toast.makeText(context, "The speech couldn't be made. Try another voice.", android.widget.Toast.LENGTH_SHORT).show()
                            else { vm.addSpeech(f, ms, text.trim(), asText); onDismiss() }
                        }
                    }, Modifier.fillMaxWidth(), enabled = text.isNotBlank() && !busy, icon = Icons.Outlined.RecordVoiceOver)
                }
            }
        }
    }
}

private fun sample(text: String) = text.trim().ifBlank { "Hello! This is how I sound." }.take(200)
