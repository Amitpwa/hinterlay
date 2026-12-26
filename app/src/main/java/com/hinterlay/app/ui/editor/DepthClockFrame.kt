package com.hinterlay.app.ui.editor

import com.hinterlay.app.cloud.privatePhoto
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Paint
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import com.hinterlay.app.wallpaper.ClockRenderer
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.hinterlay.app.editor.EditorViewModel
import com.hinterlay.app.ui.components.Chip
import com.hinterlay.app.ui.components.PrimaryButton
import com.hinterlay.app.ui.components.SwitchRow
import com.hinterlay.app.wallpaper.DepthClockConfig
import com.hinterlay.app.wallpaper.DepthClockStore
import com.hinterlay.app.wallpaper.DepthClockWallpaperService
import com.hinterlay.app.wallpaper.DepthFrame
import com.hinterlay.app.wallpaper.DepthLock
import com.hinterlay.app.wallpaper.DepthPlanes
import com.hinterlay.app.wallpaper.DepthScene
import com.hinterlay.app.wallpaper.TiltSensor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar

/** Where our live wallpaper is set right now: (lock screen, home screen). */
private fun whereSet(context: Context): Pair<Boolean, Boolean> = runCatching {
    val wm = WallpaperManager.getInstance(context)
    val ours = ComponentName(context, DepthClockWallpaperService::class.java)
    val home = wm.wallpaperInfo?.component == ours
    val lock = if (Build.VERSION.SDK_INT >= 34) {
        wm.getWallpaperInfo(WallpaperManager.FLAG_LOCK)?.component == ours ||
            (home && wm.getWallpaperId(WallpaperManager.FLAG_LOCK) < 0)
    } else {
        // Before Android 14 the lock screen shows the home wallpaper unless it has its own still image.
        home && wm.getWallpaperId(WallpaperManager.FLAG_LOCK) < 0
    }
    lock to home
}.getOrDefault(false to false)

/**
 * Before Android 14 a live wallpaper can only be set on the home screen; the lock screen shows it
 * too unless it has its own still image. Remove that still image (set earlier by any app, including
 * older Hinterlay versions) so the depth clock reaches the lock screen.
 */
private fun freeLockScreen(context: Context) {
    if (Build.VERSION.SDK_INT >= 34) return
    runCatching {
        val wm = WallpaperManager.getInstance(context)
        val ours = ComponentName(context, DepthClockWallpaperService::class.java)
        if (wm.wallpaperInfo?.component == ours && wm.getWallpaperId(WallpaperManager.FLAG_LOCK) >= 0) wm.clear(WallpaperManager.FLAG_LOCK)
    }
}

/**
 * Last step of the depth clock: frame the design for the phone screen (drag to move, pinch to
 * zoom), choose lock screen or lock & home, and set it as the live wallpaper. The preview is
 * drawn by [DepthScene.draw], the same code the wallpaper runs, with the same tilt parallax.
 */
@Composable
fun DepthClockFrameScreen(vm: EditorViewModel, config: DepthClockConfig, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val (screenW, screenH) = remember { com.hinterlay.app.wallpaper.phoneScreenSize(context) }
    val aspect = screenW / screenH.toFloat()
    val (imgW, imgH) = remember { vm.photoSize() ?: (1 to 1) }

    var planes by remember { mutableStateOf<DepthPlanes?>(null) }
    var frame by remember { mutableStateOf(config.frame) }
    // The clock's own place and size: a finger that lands on the clock drags / pinches it; anywhere else frames the photo.
    var clockCfg by remember { mutableStateOf(config) }
    var clockGrabbed by remember { mutableStateOf(false) }
    var onHome by remember { mutableStateOf(config.onHome) }
    // Depth lock screen: covers the lock screen (and the phone's clock) with this design.
    var coverLock by remember { mutableStateOf(DepthLock.enabled(context) && DepthLock.canDraw(context)) }
    val overlayPermission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        coverLock = DepthLock.canDraw(context)
        if (!coverLock) Toast.makeText(context, "Allow \"Display over other apps\" for Hinterlay to hide the phone's clock", Toast.LENGTH_LONG).show()
    }
    var busy by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var tick by remember { mutableIntStateOf(0) }
    var canvasW by remember { mutableStateOf(1f) }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }
    val tilt = remember { TiltSensor(context) {} }

    // The whole photo once, at preview size, so any framing can be shown without baking again.
    LaunchedEffect(Unit) { planes = vm.bakeDepthPlanes(null, 1440) }
    DisposableEffect(Unit) {
        tilt.start()
        onDispose { tilt.stop(); planes?.recycle() }
    }
    LaunchedEffect(Unit) { while (true) { withFrameNanos { }; if (tilt.step()) tick++ } }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1000) } }

    val current = clockCfg.copy(frameX = frame.cx, frameY = frame.cy, frameZoom = frame.zoom, onHome = onHome)

    fun report() {
        val (lock, home) = whereSet(context)
        val msg = when {
            lock && home && onHome -> "Depth clock set on your lock and home screens"
            lock && home -> "Depth clock set on your lock screen. Home shows the photo without the clock"
            lock -> "Depth clock set on your lock screen"
            home -> "Set on your home screen only. To have it on the lock screen, set it again and choose the lock screen"
            else -> null
        }
        if (msg != null) {
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            onClose()
        } else {
            Toast.makeText(context, "The wallpaper wasn't set", Toast.LENGTH_SHORT).show()
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        freeLockScreen(context)
        busy = false
        report()
    }

    fun apply() {
        if (busy) return
        busy = true
        scope.launch {
            val ok = vm.saveDepthClock(current, screenW, screenH)
            if (!ok) {
                busy = false
                Toast.makeText(context, "Couldn't prepare the depth clock", Toast.LENGTH_SHORT).show()
                return@launch
            }
            DepthLock.set(context, coverLock)
            val (lock, home) = whereSet(context)
            if (lock && (home || !onHome)) {
                // Already our wallpaper: it picks up the new design the next time it shows.
                busy = false
                report()
            } else {
                runCatching { picker.launch(DepthClockStore.setIntent(context)) }.onFailure {
                    busy = false
                    Toast.makeText(context, "This phone has no live wallpaper picker", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    Dialog(
        onDismissRequest = { if (!busy) onClose() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { if (!busy) onClose() }) { Icon(Icons.Filled.Close, contentDescription = "Close") }
                    Column(Modifier.padding(start = 4.dp)) {
                        Text("Frame your clock", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Drag the clock to move it, pinch it to resize. Pinch, double-tap or use Zoom, then drag the photo to frame it.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                    val p = planes
                    if (p == null) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.onSurface, strokeWidth = 2.dp)
                    } else {
                        val shape = RoundedCornerShape(28.dp)
                        Canvas(
                            Modifier
                                .privatePhoto()
                                .aspectRatio(aspect)
                                .clip(shape)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                                .pointerInput(imgW, imgH) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        val win = frame.window(imgW, imgH, aspect)
                                        val k = win.width() / canvasW
                                        val at = android.graphics.PointF(win.left + down.position.x * k, win.top + down.position.y * k)
                                        clockGrabbed = ClockRenderer.bounds(imgW, imgH, current, Calendar.getInstance())
                                            .apply { inset(-0.04f * win.width(), -0.04f * win.width()) }.contains(at.x, at.y)
                                    }
                                }
                                .pointerInput(imgW, imgH) {
                                    // Double-tap: zoom in to 2x (or back out), so the photo can be moved without a pinch.
                                    detectTapGestures(onDoubleTap = {
                                        val z = if (frame.zoom < 1.9f) 2f / frame.zoom else DepthFrame.MIN_ZOOM / frame.zoom
                                        frame = frame.moved(imgW, imgH, aspect, 0f, 0f, z)
                                    })
                                }
                                .pointerInput(imgW, imgH) {
                                    detectTransformGestures { _, pan, zoom, _ ->
                                        // Screen pixels -> photo pixels: the window fills the canvas width.
                                        val win = frame.window(imgW, imgH, aspect)
                                        val k = win.width() / canvasW
                                        if (clockGrabbed) {
                                            clockCfg = clockCfg.moved(imgW, imgH, pan.x * k, pan.y * k, zoom)
                                            vm.setClock { c -> c.copy(x = clockCfg.x, y = clockCfg.y, sizeRel = clockCfg.sizeRel) }
                                        } else frame = frame.moved(imgW, imgH, aspect, -pan.x * k, -pan.y * k, zoom)
                                    }
                                },
                        ) {
                            canvasW = size.width
                            @Suppress("UNUSED_EXPRESSION") tick
                            val cal = Calendar.getInstance().apply { timeInMillis = now }
                            drawIntoCanvas { c ->
                                DepthScene.draw(
                                    c.nativeCanvas, size.width.toInt(), size.height.toInt(), p, frame, current, cal,
                                    tilt.x, tilt.y, 1f, paint,
                                )
                            }
                        }
                    }
                }
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // The same zoom as a pinch, for one hand (and for photos that already fill the screen: zoom in, then drag).
                    com.hinterlay.app.ui.components.LabeledSlider("Zoom", frame.zoom, DepthFrame.MIN_ZOOM..DepthFrame.MAX_ZOOM, "${"%.1f".format(frame.zoom)}×") { z ->
                        frame = frame.moved(imgW, imgH, aspect, 0f, 0f, z / frame.zoom)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Chip(selected = !onHome, onClick = { onHome = false }, label = { Text("Lock screen") })
                        Chip(selected = onHome, onClick = { onHome = true }, label = { Text("Lock & home") })
                    }
                    Text(
                        if (onHome) "In the next screen choose the option with the lock screen. The clock shows on both screens."
                        else "In the next screen choose the option with the lock screen. Home then shows the photo, without the clock.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    SwitchRow(
                        title = "Hide the phone's clock",
                        checked = coverLock,
                        onCheckedChange = { on ->
                            if (on && !DepthLock.canDraw(context)) {
                                runCatching { overlayPermission.launch(DepthLock.permissionIntent(context)) }
                            } else coverLock = on
                        },
                        subtitle = if (coverLock) "Your design covers the lock screen, so yours is the only clock. Swipe up on it to unlock."
                        else "Android draws its own clock over wallpapers. Turn this on to cover the lock screen with your design.",
                    )
                    PrimaryButton(
                        if (busy) "Setting…" else "Set depth clock",
                        onClick = { apply() }, enabled = !busy && planes != null, modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}
