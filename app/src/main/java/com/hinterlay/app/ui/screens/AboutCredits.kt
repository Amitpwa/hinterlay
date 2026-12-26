package com.hinterlay.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.hinterlay.app.BuildConfig
import com.hinterlay.app.ui.components.PrimaryButton
import com.hinterlay.app.ui.components.SubtleButton

/**
 * The one line some free stock licences ask for. The Freepik free licence needs attribution; one line in the app's credits
 * is enough, so templates no longer carry it. Set to null only if the photos are re-licensed (e.g. Freepik Premium) or replaced.
 */
private val STOCK_ATTRIBUTION: String? = "Some template photos: Image by Freepik."

/** About Hinterlay: version, where the pictures come from, fonts, sounds and open-source notices. */
@Composable
fun AboutDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var showLicences by remember { mutableStateOf(false) }
    val rnnoise = remember { runCatching { context.assets.open("licenses/rnnoise.txt").bufferedReader().use { it.readText() } }.getOrDefault("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Info, null) },
        title = { Text("About Hinterlay") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Version ${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Section("Photos", buildString {
                    append("The photos in Inspire and on Home come from creations made with Hinterlay and from free online image resources, used under their licences.")
                    STOCK_ATTRIBUTION?.let { append(' ').append(it) }
                })
                Section("Fonts", "Open fonts from Google Fonts, under the SIL Open Font License.")
                Section("Sounds and music", "Made for Hinterlay.")
                Section("Open source", "Voice clean-up uses RNNoise, under a BSD licence.")
                if (showLicences) Text(rnnoise, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                else SubtleButton("Show licence text", onClick = { showLicences = true })
            }
        },
        confirmButton = { PrimaryButton("Done", onClick = onDismiss) },
    )
}

@Composable
private fun Section(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
