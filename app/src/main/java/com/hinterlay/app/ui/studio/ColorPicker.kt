package com.hinterlay.app.ui.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.hinterlay.app.fx.rememberFeedback

/** Colours everyone reaches for first: ink, paper, greys, then a bright row. */
private val Swatches = listOf(
    0xFF000000, 0xFFFFFFFF, 0xFF444444, 0xFF888888, 0xFFCCCCCC,
    0xFFE53935, 0xFFFF7043, 0xFFFFB300, 0xFFFDD835, 0xFF43A047, 0xFF00ACC1, 0xFF1E88E5, 0xFF3949AB, 0xFFD81B60, 0xFF6D4C41,
).map { it.toInt() }

/**
 * A colour chooser for the user's design (their design may use any colour; the app's own UI stays black and
 * white). [extra] are colours already used in this design, shown first. [onChange] fires while dragging.
 */
@Composable
fun ColorPicker(color: Int, extra: List<Int>, onChange: (Int) -> Unit) {
    val hsv = remember(color) { FloatArray(3).also { android.graphics.Color.colorToHSV(color, it) } }
    val alpha = android.graphics.Color.alpha(color) / 255f
    fun emit(h: Float = hsv[0], s: Float = hsv[1], v: Float = hsv[2], a: Float = alpha) =
        onChange(android.graphics.Color.HSVToColor((a * 255).toInt().coerceIn(0, 255), floatArrayOf(h, s, v)))

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (extra.distinct().take(8) + Swatches).distinct().forEach { c ->
                Swatch(c, selected = c == color) { onChange(c) }
            }
        }
        val full = android.graphics.Color.HSVToColor(floatArrayOf(hsv[0], 1f, 1f))
        GradientSlider("Hue", hsv[0] / 360f, Brush.horizontalGradient((0..6).map { Color(android.graphics.Color.HSVToColor(floatArrayOf(it * 60f, 1f, 1f))) })) { emit(h = it * 360f) }
        GradientSlider("Saturation", hsv[1], Brush.horizontalGradient(listOf(Color.White, Color(full)))) { emit(s = it) }
        GradientSlider("Brightness", hsv[2], Brush.horizontalGradient(listOf(Color.Black, Color(android.graphics.Color.HSVToColor(floatArrayOf(hsv[0], hsv[1], 1f)))))) { emit(v = it) }
        GradientSlider("Opacity", alpha, Brush.horizontalGradient(listOf(Color(color).copy(alpha = 0f), Color(color).copy(alpha = 1f))), checker = true) { emit(a = it) }
        HexField(color, onChange)
    }
}

@Composable
fun Swatch(c: Int, selected: Boolean, size: Int = 30, onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    val fb = rememberFeedback()
    Box(
        Modifier.size(size.dp).clip(CircleShape).checker()
            .background(Color(c))
            .border(if (selected) 2.dp else 1.dp, if (selected) ink else MaterialTheme.colorScheme.outlineVariant, CircleShape)
            .clickable { fb.select(); onClick() },
    )
}

/** A see-through checkerboard under colours that have transparency. */
fun Modifier.checker(): Modifier = this.then(
    Modifier.background(Brush.linearGradient(listOf(Color(0xFFDDDDDD), Color(0xFFFFFFFF), Color(0xFFDDDDDD)))),
)

/** A labelled 0..1 slider whose track shows the colours it moves through. */
@Composable
private fun GradientSlider(label: String, value: Float, track: Brush, checker: Boolean = false, onChange: (Float) -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        BoxWithConstraints(Modifier.fillMaxWidth().height(28.dp)) {
            val wPx = with(LocalDensity.current) { maxWidth.toPx() }
            fun at(x: Float) = (x / wPx).coerceIn(0f, 1f)
            Box(
                Modifier.fillMaxWidth().height(14.dp).align(Alignment.Center).clip(CircleShape)
                    .then(if (checker) Modifier.checker() else Modifier).background(track)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
            )
            Box(
                Modifier.align(Alignment.CenterStart).offset(x = maxWidth * value.coerceIn(0f, 1f) - 11.dp)
                    .size(22.dp).clip(CircleShape).background(Color.White).border(2.dp, ink, CircleShape),
            )
            Box(
                Modifier.matchParentSize()
                    .pointerInput(wPx) { detectTapGestures { onChange(at(it.x)) } }
                    .pointerInput(wPx) { detectDragGestures { ch, _ -> onChange(at(ch.position.x)) } },
            )
        }
    }
}

@Composable
private fun HexField(color: Int, onChange: (Int) -> Unit) {
    fun hex(c: Int) = "%08X".format(c).let { if (it.startsWith("FF")) it.drop(2) else it }
    var text by remember { mutableStateOf(hex(color)) }
    LaunchedEffect(color) { if (runCatching { parse(text) }.getOrNull() != color) text = hex(color) }
    OutlinedTextField(
        value = text, singleLine = true, label = { Text("Hex") }, prefix = { Text("#") },
        onValueChange = { t ->
            text = t.filter { it.isLetterOrDigit() }.take(8).uppercase()
            runCatching { parse(text) }.getOrNull()?.let(onChange)
        },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
        modifier = Modifier.width(180.dp),
    )
}

private fun parse(t: String): Int = when (t.length) {
    6 -> (0xFF000000 or t.toLong(16)).toInt()
    8 -> t.toLong(16).toInt()
    else -> error("not a colour")
}
