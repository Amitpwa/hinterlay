package com.hinterlay.app.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hinterlay.app.editor.FontChoice
import com.hinterlay.app.ui.components.Chip
import com.hinterlay.app.ui.components.LabeledSlider
import com.hinterlay.app.ui.components.SwitchRow
import com.hinterlay.app.wallpaper.ClockEffect
import com.hinterlay.app.wallpaper.DepthClockConfig

/** Colours offered for the clock (content, not UI chrome — a small tasteful palette, no purple). */
private val CLOCK_COLORS = listOf(
    0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFFEDEDED.toInt(), 0xFFFFD54F.toInt(),
    0xFFEF5350.toInt(), 0xFF42A5F5.toInt(), 0xFF66BB6A.toInt(), 0xFFFF7043.toInt(),
)

/** The panel's tabs, in the order people work: what it says, how it looks, where it sits, 3D, then the photo. */
private enum class ClockTab(val label: String) { PHOTO("Photo"), FORMAT("Format"), STYLE("Style"), POSITION("Position"), THREE_D("3D"), BACKGROUND("Background") }

/** Ways to write the time. Each sets the separator and stacking together. */
private enum class TimeStyle(val sample: String) { COLON("12:45"), DOT("12.45"), SPACE("12 45"), JOINED("1245"), STACKED("12/45") }

private fun DepthClockConfig.timeStyle(): TimeStyle = when {
    vertical -> TimeStyle.STACKED
    !separator -> TimeStyle.SPACE
    sep == "." -> TimeStyle.DOT
    sep.isEmpty() -> TimeStyle.JOINED
    else -> TimeStyle.COLON
}

private fun DepthClockConfig.withTimeStyle(t: TimeStyle): DepthClockConfig = when (t) {
    TimeStyle.COLON -> copy(vertical = false, separator = true, sep = ":")
    TimeStyle.DOT -> copy(vertical = false, separator = true, sep = ".")
    TimeStyle.SPACE -> copy(vertical = false, separator = false)
    TimeStyle.JOINED -> copy(vertical = false, separator = true, sep = "")
    TimeStyle.STACKED -> copy(vertical = true)
}

/** Date patterns offered as chips (shown as today's date). */
private val DATE_FORMATS = listOf("EEE, MMM d", "dd MMM yyyy", "EEEE", "MMMM d", "EEE d", "dd/MM/yyyy", "yyyy-MM-dd")

/** One-tap 3D looks; each starts from flat so they never pile up. */
private data class Look3d(val label: String, val apply: (DepthClockConfig) -> DepthClockConfig)

private val LOOKS_3D = listOf(
    Look3d("Flat") { it },
    Look3d("Lean") { it.copy(skew = 0.35f) },
    Look3d("Tilt back") { it.copy(tiltX = 38f) },
    Look3d("Door left") { it.copy(tiltY = -40f) },
    Look3d("Door right") { it.copy(tiltY = 40f) },
    Look3d("Rise") { it.copy(tiltX = 28f, tiltY = -22f, skew = 0.1f) },
    Look3d("Block") { it.copy(depth = 0.6f) },
    Look3d("Tall") { it.copy(stretch = 0.72f) },
    Look3d("Wide") { it.copy(stretch = 1.35f) },
    Look3d("Sideways") { it.copy(rotation = -90f) },
)

private fun DepthClockConfig.flat3d() = copy(tiltX = 0f, tiltY = 0f, rotation = 0f, skew = 0f, stretch = 1f, depth = 0f)

/**
 * Depth-clock styling, shown in the editor's bottom panel so the clock is edited with the same
 * photo tools (crop, adjust, effects) as everything else. Drives [DepthClockConfig] in the editor
 * state; the live preview is drawn on the canvas. Options sit in tabs (Format, Style, Position,
 * 3D, Background) so each screen stays short.
 */
@Composable
fun ClockPanel(
    config: DepthClockConfig,
    onConfig: (transform: (DepthClockConfig) -> DepthClockConfig) -> Unit,
    hasSubject: Boolean,
    contentHeight: Dp,
    onFrame: (dx: Float, dy: Float, k: Float) -> Unit = { _, _, _ -> }, // reframe the photo on the phone screen
    canFrame: Boolean = true, // false for designs made before framing (no screen shape saved)
    onFraming: (Boolean) -> Unit = {}, // true while the Photo tab is open: drags on the photo move the screen frame
    onClose: () -> Unit,
    onApply: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var tab by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(ClockTab.PHOTO) }
    // Ticks so the time samples (formats, fonts) show the real time.
    var minute by androidx.compose.runtime.remember { androidx.compose.runtime.mutableLongStateOf(System.currentTimeMillis() / 60_000) }
    androidx.compose.runtime.LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(5_000); minute = System.currentTimeMillis() / 60_000 } }
    val cal = androidx.compose.runtime.remember(minute) { java.util.Calendar.getInstance() }
    androidx.compose.runtime.LaunchedEffect(tab, canFrame) { onFraming(tab == ClockTab.PHOTO && canFrame) }

    Column(modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text("Depth clock", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            com.hinterlay.app.ui.components.SubtleButton("Done", onClick = onClose)
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ClockTab.entries.forEach { t ->
                Chip(selected = tab == t, onClick = { tab = t }, label = { Text(t.label) })
            }
        }
        Column(
            Modifier.fillMaxWidth().height(contentHeight - 44.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when (tab) {
                ClockTab.PHOTO -> {
                    Text(
                        if (canFrame) "The bright frame is your phone screen. Drag it over the part of the photo you want; use Zoom (or pinch the frame) to show more or less. The clock moves with it."
                        else "This clock was made before framing existed. Make a new depth clock to frame the photo.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (canFrame) {
                        LabeledSlider(
                            "Zoom", config.frameZoom, com.hinterlay.app.wallpaper.DepthFrame.MIN_ZOOM..com.hinterlay.app.wallpaper.DepthFrame.MAX_ZOOM,
                            "${"%.1f".format(config.frameZoom)}×",
                        ) { z -> onFrame(0f, 0f, z / config.frameZoom) }
                        com.hinterlay.app.ui.components.SubtleButton(
                            "Fit whole photo",
                            onClick = { onConfig { it.copy(frameX = 0.5f, frameY = 0.5f, frameZoom = com.hinterlay.app.wallpaper.DepthFrame.MIN_ZOOM) } },
                        )
                    }
                }
                ClockTab.FORMAT -> {
                    Section("Time")
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val parts = com.hinterlay.app.wallpaper.DepthClockFormat.timeParts(config, cal)
                        TimeStyle.entries.forEach { t ->
                            val sample = when (t) {
                                TimeStyle.COLON -> "${parts.hour}:${parts.minute}"
                                TimeStyle.DOT -> "${parts.hour}.${parts.minute}"
                                TimeStyle.SPACE -> "${parts.hour} ${parts.minute}"
                                TimeStyle.JOINED -> "${parts.hour}${parts.minute}"
                                TimeStyle.STACKED -> "Stacked"
                            }
                            Chip(selected = config.timeStyle() == t, onClick = { onConfig { it.withTimeStyle(t) } }, label = { Text(sample) })
                        }
                    }
                    SwitchRow("24-hour time", config.twentyFour, { v -> onConfig { it.copy(twentyFour = v) } })
                    Section("Date")
                    SwitchRow("Show date", config.showDate, { v -> onConfig { it.copy(showDate = v) } })
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DATE_FORMATS.forEach { f ->
                            val sample = com.hinterlay.app.wallpaper.DepthClockFormat.dateText(config.copy(dateFormat = f, showDate = true), cal)
                            Chip(
                                selected = config.dateFormat == f, enabled = config.showDate,
                                onClick = { onConfig { it.copy(dateFormat = f) } }, label = { Text(sample) },
                            )
                        }
                    }
                    SwitchRow("Date above the time", config.dateAbove, { v -> onConfig { it.copy(dateAbove = v) } }, enabled = config.showDate)
                    SwitchRow("Capital letters", config.dateUpper, { v -> onConfig { it.copy(dateUpper = v) } }, enabled = config.showDate)
                }
                ClockTab.STYLE -> {
                    Section("Font")
                    // Shared picker: every tile shows the clock's current time in that font.
                    val time = com.hinterlay.app.wallpaper.DepthClockFormat.timeLine(config, cal)
                    com.hinterlay.app.ui.components.FontPicker(config.fontChoice, time, { f -> onConfig { it.copy(fontName = f.name) } })
                    LabeledSlider("Letter spacing", config.spacing, -0.15f..0.4f, "${(config.spacing * 100).toInt()}") { v -> onConfig { it.copy(spacing = v) } }
                    Section("Colour")
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CLOCK_COLORS.forEach { c ->
                            val selected = config.color == c
                            Box(
                                Modifier.size(34.dp).clip(CircleShape).background(Color(c))
                                    .border(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant,
                                        shape = CircleShape,
                                    )
                                    .clickable { onConfig { it.copy(color = c) } },
                            )
                        }
                    }
                    Section("Effect")
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ClockEffect.entries.forEach { e ->
                            Chip(selected = config.clockEffect == e, onClick = { onConfig { it.copy(effect = e.name) } }, label = { Text(e.label) }, leadingIcon = com.hinterlay.app.ui.components.chipIconFor(e.label))
                        }
                    }
                }
                ClockTab.POSITION -> {
                    SwitchRow(
                        "Behind the subject", config.behind, { v -> onConfig { it.copy(behind = v) } }, enabled = hasSubject,
                        subtitle = if (config.behind) "The subject stands in front of the clock" else "The clock sits on top of everything",
                    )
                    LabeledSlider("Horizontal", config.x, 0f..1f, "${(config.x * 100).toInt()}%") { v -> onConfig { it.copy(x = v) } }
                    LabeledSlider("Vertical", config.y, 0f..1f, "${(config.y * 100).toInt()}%") { v -> onConfig { it.copy(y = v) } }
                    LabeledSlider("Size", config.sizeRel, 0.15f..0.7f, "${(config.sizeRel * 100).toInt()}") { v -> onConfig { it.copy(sizeRel = v) } }
                    LabeledSlider("Date size", config.dateSizeRel, 0.03f..0.12f, "${(config.dateSizeRel * 1000).toInt()}") { v -> onConfig { it.copy(dateSizeRel = v) } }
                    Text(
                        "Tip: drag the clock on the photo to move it, pinch to resize.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ClockTab.THREE_D -> {
                    Section("Looks")
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LOOKS_3D.forEach { look ->
                            val target = look.apply(config.flat3d())
                            val on = target == config
                            Chip(selected = on, onClick = { onConfig { look.apply(it.flat3d()) } }, label = { Text(look.label) })
                        }
                    }
                    Section("Perspective")
                    LabeledSlider("Tilt back", config.tiltX, -60f..60f, "${config.tiltX.toInt()}°") { v -> onConfig { it.copy(tiltX = snap(v, 0f, 2f)) } }
                    LabeledSlider("Turn", config.tiltY, -60f..60f, "${config.tiltY.toInt()}°") { v -> onConfig { it.copy(tiltY = snap(v, 0f, 2f)) } }
                    Section("Shape")
                    LabeledSlider("Skew", config.skew, -1f..1f, "${(config.skew * 100).toInt()}") { v -> onConfig { it.copy(skew = snap(v, 0f, 0.03f)) } }
                    LabeledSlider("Rotation", config.rotation, -180f..180f, "${config.rotation.toInt()}°") { v -> onConfig { it.copy(rotation = snapAngle(v)) } }
                    LabeledSlider("Stretch", config.stretch, 0.5f..2f, "${(config.stretch * 100).toInt()}%") { v -> onConfig { it.copy(stretch = snap(v, 1f, 0.03f)) } }
                    LabeledSlider("3D depth", config.depth, 0f..1f, "${(config.depth * 100).toInt()}%") { v -> onConfig { it.copy(depth = v) } }
                    com.hinterlay.app.ui.components.SubtleButton("Reset 3D", onClick = { onConfig { it.flat3d() } })
                }
                ClockTab.BACKGROUND -> {
                    LabeledSlider("Wash", config.dim, 0f..0.85f, "${(config.dim * 100).toInt()}%") { v -> onConfig { it.copy(dim = v) } }
                    LabeledSlider("Saturation", config.saturation, 0f..1.8f, "${(config.saturation * 100).toInt()}%") { v -> onConfig { it.copy(saturation = v) } }
                    LabeledSlider("Vignette", config.vignette, 0f..1f, "${(config.vignette * 100).toInt()}%") { v -> onConfig { it.copy(vignette = v) } }
                }
            }
            com.hinterlay.app.ui.components.PrimaryButton(
                "Frame and set as wallpaper", onClick = onApply, modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
        }
    }
}

/** Sticks a slider to [rest] when it's within [band] of it, so "flat" is easy to hit again. */
private fun snap(v: Float, rest: Float, band: Float) = if (kotlin.math.abs(v - rest) < band) rest else v

/** Rotation sticks to 0 and the right angles. */
private fun snapAngle(v: Float): Float {
    for (a in floatArrayOf(-180f, -90f, 0f, 90f, 180f)) if (kotlin.math.abs(v - a) < 3f) return a
    return v
}

@Composable
private fun Section(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 2.dp),
    )
}
