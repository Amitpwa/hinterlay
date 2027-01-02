package com.hinterlay.app.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.hinterlay.app.fx.Fx
import com.hinterlay.app.ui.theme.glass
import kotlin.math.roundToInt

/** One spoke of the radial Create menu. [enabled] false renders it dimmed and unclickable ("soon"). */
class RadialAction(
    val label: String,
    val icon: ImageVector,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

/**
 * A radial menu that fans out from the centre camera button. It opens exactly where the camera disc
 * is ([anchor], window pixels, reported by the nav bar), so the disc seems to turn into the close
 * button in place. Behind it the app is blurred by the caller and veiled with a light frost in the
 * theme's own surface colour (not a black-out), and the spokes sit on a faint glass dial.
 */
@Composable
fun RadialCreateMenu(actions: List<RadialAction>, anchor: Offset? = null, onDismiss: () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true; Fx.play(Fx.Sound.Tap) }
    val p by animateFloatAsState(
        if (shown) 1f else 0f,
        spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
        label = "radial",
    )

    val ink = MaterialTheme.colorScheme.onSurface
    val paper = MaterialTheme.colorScheme.surface
    val density = LocalDensity.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    val navBottom = WindowInsets.navigationBars.getBottom(density)

    BoxWithConstraints(
        Modifier.fillMaxSize()
            .onGloballyPositioned { origin = it.positionInRoot() }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
    ) {
        // Centre of the camera disc in this box's pixels (fallback: the nav bar's usual spot).
        val centre = anchor?.minus(origin) ?: with(density) {
            Offset(constraints.maxWidth / 2f, constraints.maxHeight - navBottom - 77.dp.toPx())
        }
        // The arc shrinks on narrow phones so the outer spokes (and their labels) never touch the screen edge.
        val radius = minOf(140.dp, maxWidth / 2 - 46.dp)
        val radiusPx = with(density) { radius.toPx() }

        // Frost veil + glass dial.
        Canvas(Modifier.fillMaxSize()) {
            drawRect(paper.copy(alpha = 0.38f * p))
            val dial = (radiusPx + 62.dp.toPx()) * (0.55f + 0.45f * p)
            drawCircle(
                Brush.radialGradient(
                    listOf(paper.copy(alpha = 0.10f * p), paper.copy(alpha = 0.42f * p)),
                    center = centre, radius = dial,
                ),
                radius = dial, center = centre,
            )
            drawCircle(
                Brush.verticalGradient(
                    listOf(ink.copy(alpha = 0.22f * p), ink.copy(alpha = 0f)),
                    startY = centre.y - dial, endY = centre.y,
                ),
                radius = dial, center = centre, style = Stroke(1.dp.toPx()),
            )
        }

        actions.forEachIndexed { i, a ->
            val (dx, dy) = arcOffset(i, actions.size, radiusPx)
            Column(
                Modifier
                    .offset {
                        IntOffset(
                            (centre.x + dx * p - 38.dp.toPx()).roundToInt(),
                            (centre.y + dy * p - 29.dp.toPx()).roundToInt(),
                        )
                    }
                    .width(76.dp)
                    .alpha((if (a.enabled) 1f else 0.4f) * p)
                    .scale(0.6f + 0.4f * p),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(58.dp).glass(CircleShape, fill = 0.62f)
                        .clickable(
                            enabled = a.enabled,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { Fx.play(Fx.Sound.Tap); onDismiss(); a.onClick() },
                    contentAlignment = Alignment.Center,
                ) { Icon(a.icon, a.label, tint = ink, modifier = Modifier.size(24.dp)) }
                Text(
                    a.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = ink,
                    textAlign = TextAlign.Center,
                    maxLines = 1, softWrap = false,
                    modifier = Modifier.padding(top = 5.dp),
                )
            }
        }

        // Close button in exactly the camera disc's place and style (paper ring, ink disc).
        Box(
            Modifier
                .offset { IntOffset((centre.x - 35.dp.toPx()).roundToInt(), (centre.y - 35.dp.toPx()).roundToInt()) }
                .size(70.dp).clip(CircleShape).background(paper)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                .padding(6.dp).clip(CircleShape).background(ink)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.Close, "Close", tint = paper, modifier = Modifier.size(26.dp).rotate(90f * (1f - p))) }
    }
}

/**
 * Where spoke [index] of [count] sits relative to the centre, [radius] px away, fanned across an
 * upward arc. Returns (x, y) in px; y is negative to rise above the button.
 */
private fun arcOffset(index: Int, count: Int, radius: Float): Pair<Float, Float> {
    if (count <= 1) return 0f to -radius
    val spanDeg = 150.0                 // fan width, centred on straight up (90°)
    val startDeg = 90.0 + spanDeg / 2.0 // first spoke on the left
    val deg = startDeg - index * (spanDeg / (count - 1))
    val rad = Math.toRadians(deg)
    // 0° = right, 90° = up; negate sin so the arc rises above the button (screen y grows downward).
    return radius * kotlin.math.cos(rad).toFloat() to radius * (-kotlin.math.sin(rad)).toFloat()
}

