package com.hinterlay.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.hinterlay.app.ui.components.PrimaryButton
import com.hinterlay.app.ui.components.SubtleButton
import com.hinterlay.app.ui.theme.glass
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Asks for a Google Play rating, rarely: only right after a successful export, never on opening the app.
 *  - Not on the first export (let people make something they like first).
 *  - At most [MAX_ASKS] times ever, at least [GAP_MS] apart.
 *  - Never again after "Rate on Play Store" or "I already rated".
 *
 * Android does not tell an app whether someone left a rating (also not one left straight on Play), so the
 * "I already rated" button is how those people switch it off. The dialog opens the Play listing itself (not
 * the in-app review sheet, which Google does not allow to be preceded by a custom prompt).
 */
object RatePrompt {
    private const val PREFS = "rate_prompt"
    private const val KEY_RATED = "rated"
    private const val KEY_EXPORTS = "exports"
    private const val KEY_ASKS = "asks"
    private const val KEY_LAST_ASK = "last_ask"
    private const val STORE_PACKAGE = "com.hinterlay.app" // the Play listing, also from debug builds
    const val MAX_ASKS = 3
    const val GAP_MS = 10L * 24 * 60 * 60 * 1000
    private const val MIN_EXPORTS = 2

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun hasRated(c: Context) = prefs(c).getBoolean(KEY_RATED, false)

    /** Call when an export (photo or video) finished. Returns true if the dialog should show now (and counts it as an ask). */
    fun onExported(c: Context): Boolean {
        if (com.hinterlay.app.BuildConfig.CAPTURE) return false // capture build: no dialogs in recordings
        val p = prefs(c)
        val exports = p.getInt(KEY_EXPORTS, 0) + 1
        p.edit().putInt(KEY_EXPORTS, exports).apply()
        val asks = p.getInt(KEY_ASKS, 0)
        val due = !hasRated(c) && exports >= MIN_EXPORTS && asks < MAX_ASKS &&
            System.currentTimeMillis() - p.getLong(KEY_LAST_ASK, 0) >= GAP_MS
        if (due) p.edit().putInt(KEY_ASKS, asks + 1).putLong(KEY_LAST_ASK, System.currentTimeMillis()).apply()
        return due
    }

    /** Kept for the call sites: the ask is already counted in [onExported]. */
    fun markShown() {}

    fun later() = com.hinterlay.app.cloud.Track.event("rate_prompt_later")

    /** "I already rated": never ask again. */
    fun alreadyRated(c: Context) {
        prefs(c).edit().putBoolean(KEY_RATED, true).apply()
        com.hinterlay.app.cloud.Track.event("rate_prompt_already")
    }

    fun rate(c: Context) {
        prefs(c).edit().putBoolean(KEY_RATED, true).apply()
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

/**
 * The rating card: five stars pop in one after another (springy scale + a small turn), then shimmer softly;
 * a sparkle sits above them. Black and white, glass card, no shadow.
 */
@Composable
fun RateDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val later = { RatePrompt.later(); onDismiss() }
    val ink = MaterialTheme.colorScheme.onSurface
    val stars = remember { List(5) { Animatable(0f) } }
    val card = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { card.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)) }
        delay(180)
        stars.forEach { s ->
            launch { s.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = Spring.StiffnessMedium)) }
            com.hinterlay.app.fx.Fx.play(com.hinterlay.app.fx.Fx.Sound.Tick, 0.25f)
            delay(90)
        }
    }
    val shimmer = rememberInfiniteTransition(label = "rate")
    val wave by shimmer.animateFloat(0f, 5f, infiniteRepeatable(tween(1800, delayMillis = 900), RepeatMode.Restart), label = "wave")
    val spark by shimmer.animateFloat(0.85f, 1.15f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "spark")

    Dialog(onDismissRequest = later) {
        Column(
            Modifier.fillMaxWidth()
                .graphicsLayer { val k = 0.92f + 0.08f * card.value; scaleX = k; scaleY = k; alpha = card.value }
                .glass(MaterialTheme.shapes.extraLarge, fill = 0.98f)
                .padding(horizontal = 24.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Outlined.AutoAwesome, null, tint = ink, modifier = Modifier.size(22.dp).graphicsLayer { scaleX = spark; scaleY = spark; rotationZ = (spark - 1f) * 60f })
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                stars.forEachIndexed { i, s ->
                    // The shimmer: a soft lift that runs along the row every couple of seconds.
                    val lift = (1f - kotlin.math.abs(wave - i)).coerceAtLeast(0f)
                    Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Filled.Star, null, tint = ink,
                            modifier = Modifier.size(32.dp).alpha(s.value.coerceIn(0f, 1f)).graphicsLayer {
                                val k = s.value * (1f + 0.12f * lift)
                                scaleX = k; scaleY = k
                                rotationZ = (1f - s.value) * -40f
                                translationY = -6f * lift
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Text("Loving Hinterlay?", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text(
                "Five stars on Google Play take ten seconds and keep the app free.",
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(18.dp))
            PrimaryButton(text = "Rate on Play Store", onClick = { RatePrompt.rate(context); onDismiss() }, modifier = Modifier.fillMaxWidth(), icon = Icons.Filled.Star)
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                SubtleButton("Not now", onClick = later)
                SubtleButton("I already rated", onClick = { RatePrompt.alreadyRated(context); onDismiss() })
            }
        }
    }
}
