package com.hinterlay.app.ui.home

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.hinterlay.app.cloud.Inspiration
import com.hinterlay.app.ui.screens.TemplateArt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.sin

private const val SCENE_MS = 6500

/**
 * The Home hero: a template shown as three depth planes. The photo and the person move together; the words rise in from
 * behind the person and drift the other way as the phone tilts, so they visibly slide behind the subject. Story-style
 * bars show which scene is on, and "Try this look" applies it to the user's own photo.
 */
@Composable
fun DepthHero(items: List<Inspiration>, onTry: (Inspiration) -> Unit, modifier: Modifier = Modifier) {
    if (items.isEmpty()) return
    val ctx = LocalContext.current.applicationContext
    var index by remember { mutableIntStateOf(0) }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(items) {
        while (true) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(SCENE_MS, easing = LinearEasing))
            index = (index + 1) % items.size
        }
    }
    val item = items[index % items.size]
    // Only the scene on screen (and the one fading out) is in memory, drawn at 864 x 1080.
    var planes by remember { mutableStateOf<Pair<Inspiration, TemplateArt.Planes>?>(null) }
    LaunchedEffect(item) {
        planes = item to withContext(Dispatchers.Default) { TemplateArt.planes(ctx, item.preset, 864, 1080) }
    }
    val tilt = rememberTilt()
    // Caption and button follow the scene actually on screen, not the one still loading.
    val shown = planes?.first ?: item

    Box(modifier.clip(RoundedCornerShape(32.dp)).background(Color.Black).clickable { onTry(shown) }) {
        Crossfade(planes, animationSpec = tween(700), label = "scene") { scene ->
            if (scene != null) ScenePlanes(scene.second, tilt)
        }
        // Soft scrims so the bars and the caption read on any photo.
        Box(
            Modifier.fillMaxWidth().height(90.dp).align(Alignment.TopCenter)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent))),
        )
        Box(
            Modifier.fillMaxWidth().height(170.dp).align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f)))),
        )
        // Story bars.
        Row(
            Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items.indices.forEach { i ->
                val fill = when {
                    i < index % items.size -> 1f
                    i == index % items.size -> progress.value
                    else -> 0f
                }
                Box(Modifier.weight(1f).height(2.5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.3f))) {
                    Box(Modifier.fillMaxWidth(fill).height(2.5.dp).clip(CircleShape).background(Color.White))
                }
            }
        }
        // Caption and the call to action.
        Row(
            Modifier.fillMaxWidth().align(Alignment.BottomCenter).padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("TEXT BEHIND YOU", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                Text(shown.title, style = MaterialTheme.typography.titleLarge, color = Color.White, maxLines = 1)
            }
            Row(
                Modifier.clip(CircleShape).background(Color.White).padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("Try this look", style = MaterialTheme.typography.labelLarge, color = Color.Black)
                Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, tint = Color.Black, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** The three planes of one scene: a slow push-in on photo + person, and the words rising in from behind the person. */
@Composable
private fun ScenePlanes(p: TemplateArt.Planes, tilt: Tilt) {
    val rise = remember(p) { Animatable(0f) }
    val push = remember(p) { Animatable(0f) }
    LaunchedEffect(p) {
        push.animateTo(1f, tween(SCENE_MS + 700, easing = LinearEasing))
    }
    LaunchedEffect(p) {
        kotlinx.coroutines.delay(350)
        rise.animateTo(1f, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessVeryLow))
    }
    val px = with(LocalDensity.current) { 1.dp.toPx() }
    // Just enough zoom that tilting never shows an edge; the template's own framing stays intact.
    val scale = 1.035f + 0.035f * push.value
    // The scene moves one way with tilt and the words the other, about 18 dp apart at full tilt.
    val sceneX = -tilt.x * 5f * px
    val sceneY = -tilt.y * 4f * px
    val textX = tilt.x * 9f * px
    val textY = tilt.y * 6f * px + (1f - rise.value) * 40f * px
    Box(Modifier.fillMaxSize()) {
        Image(
            p.photo.asImageBitmap(), null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale; translationX = sceneX; translationY = sceneY },
        )
        Image(
            p.text.asImageBitmap(), null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale * (0.95f + 0.05f * rise.value); scaleY = scaleX
                translationX = textX; translationY = textY; alpha = rise.value
            },
        )
        p.subject?.let {
            Image(
                it.asImageBitmap(), null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale; translationX = sceneX; translationY = sceneY },
            )
        }
    }
}

private class Tilt { var x by mutableFloatStateOf(0f); var y by mutableFloatStateOf(0f) }

/**
 * Phone tilt, about -1..1 on each axis, smoothed. Read from gravity while Home is on screen only; when the phone lies
 * still (or has no sensor) a slow drift keeps the depth visible.
 */
@Composable
private fun rememberTilt(): Tilt {
    val ctx = LocalContext.current
    val tilt = remember { Tilt() }
    var lastSensor by remember { mutableFloatStateOf(0f) }
    DisposableEffect(Unit) {
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val gravity = sm.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var sx = 0f; var sy = 0f; var restX = Float.NaN; var restY = Float.NaN
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val gx = (e.values[0] / 9.81f).coerceIn(-1f, 1f)
                val gy = (e.values[1] / 9.81f).coerceIn(-1f, 1f)
                // Tilt is measured from how the phone was held when Home opened, drifting slowly back to it.
                if (restX.isNaN()) { restX = gx; restY = gy }
                restX += (gx - restX) * 0.01f; restY += (gy - restY) * 0.01f
                sx += ((-(gx - restX) * 3f).coerceIn(-1f, 1f) - sx) * 0.15f
                sy += (((gy - restY) * 3f).coerceIn(-1f, 1f) - sy) * 0.15f
                tilt.x = sx; tilt.y = sy
                lastSensor = kotlin.math.abs(sx) + kotlin.math.abs(sy)
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) = Unit
        }
        if (gravity != null) sm.registerListener(listener, gravity, SensorManager.SENSOR_DELAY_GAME)
        onDispose { sm.unregisterListener(listener) }
    }
    // Idle drift so the layers still separate when nobody is moving the phone.
    LaunchedEffect(Unit) {
        val start = System.nanoTime()
        while (true) {
            androidx.compose.runtime.withFrameNanos { now ->
                if (lastSensor < 0.05f) {
                    val t = (now - start) / 1e9f
                    tilt.x = 0.6f * sin(t * 0.7f)
                    tilt.y = 0.3f * sin(t * 0.45f)
                }
            }
        }
    }
    return tilt
}
