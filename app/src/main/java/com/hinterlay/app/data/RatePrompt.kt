package com.hinterlay.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hinterlay.app.ui.components.PrimaryButton
import com.hinterlay.app.ui.components.SubtleButton

/**
 * Asks people to rate Hinterlay on Google Play: after a successful photo or video export, and once
 * per app visit after that, until they tap "Rate on Play Store". "Maybe later" only hides it for
 * the rest of this visit.
 *
 * Android does not tell an app whether someone actually left a rating, so tapping "Rate" is taken
 * as done. The dialog opens the Play listing itself (not the in-app review sheet, which Google does
 * not allow to be preceded by a custom prompt).
 */
object RatePrompt {
    private const val PREFS = "rate_prompt"
    private const val KEY_RATED = "rated"
    private const val KEY_EXPORTS = "exports"
    private const val STORE_PACKAGE = "com.hinterlay.app" // the Play listing, also from debug builds

    /** Hidden for the rest of this visit (process) after "Maybe later" or once shown. */
    @Volatile private var quietThisVisit = false

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun hasRated(c: Context) = prefs(c).getBoolean(KEY_RATED, false)

    /** Call when an export (photo or video) finished. Returns true if the dialog should show now. */
    fun onExported(c: Context): Boolean {
        val p = prefs(c)
        p.edit().putInt(KEY_EXPORTS, p.getInt(KEY_EXPORTS, 0) + 1).apply()
        return !hasRated(c)
    }

    /** On opening the app: ask returning users (at least one export before) once per visit. */
    fun shouldAskOnLaunch(c: Context): Boolean =
        !hasRated(c) && !quietThisVisit && prefs(c).getInt(KEY_EXPORTS, 0) > 0

    fun markShown() { quietThisVisit = true }

    fun later() { quietThisVisit = true }

    fun rate(c: Context) {
        prefs(c).edit().putBoolean(KEY_RATED, true).apply()
        quietThisVisit = true
        com.hinterlay.app.cloud.Track.event("rate_prompt_rate")
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$STORE_PACKAGE"))
            .setPackage("com.android.vending").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { c.startActivity(market) }.onFailure {
            runCatching {
                c.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$STORE_PACKAGE"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }
}

/** The rating dialog, in the app's black-and-white style. */
@Composable
fun RateDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val later = { RatePrompt.later(); com.hinterlay.app.cloud.Track.event("rate_prompt_later"); onDismiss() }
    AlertDialog(
        onDismissRequest = later,
        icon = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(5) { Icon(Icons.Filled.Star, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(26.dp)) }
            }
        },
        title = { Text("Rate Hinterlay on Google Play", textAlign = TextAlign.Center) },
        text = {
            Text(
                "A quick rating helps other people find the app and keeps it free. It takes about ten seconds.",
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        confirmButton = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                PrimaryButton(text = "Rate on Play Store", onClick = { RatePrompt.rate(context); onDismiss() }, modifier = Modifier.fillMaxWidth())
                SubtleButton("Maybe later", onClick = later)
            }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    )
}
