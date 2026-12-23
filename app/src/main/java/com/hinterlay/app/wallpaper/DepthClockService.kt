package com.hinterlay.app.wallpaper

import android.app.KeyguardManager
import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import java.util.Calendar

/**
 * The depth-clock live wallpaper: photo -> our clock -> subject, drawn by [DepthScene] from the
 * planes the app baked, so it matches the framing preview exactly.
 *
 * Battery: nothing runs while it's hidden. While visible it redraws once a minute for the clock,
 * and otherwise only while the tilt parallax is easing (the tilt sensor runs at UI rate and ignores
 * hand tremor, so a still phone draws nothing).
 *
 * Home screen: when the same wallpaper also sits behind the home screen, the clock fades out on
 * unlock unless the user chose "Lock & home" ([DepthClockConfig.onHome]).
 */
class DepthClockWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = ClockEngine()

    private inner class ClockEngine : Engine() {
        private val handler = Handler(Looper.getMainLooper())
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val tilt by lazy { TiltSensor(applicationContext) { animate() } }
        private val keyguard by lazy { getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager }
        private var planes: DepthPlanes? = null
        private var config = DepthClockConfig()
        private var loadedStamp = -1L
        private var width = 0
        private var height = 0
        private var visible = false
        private var animating = false
        private var clockAlpha = 1f
        private var clockTarget = 1f

        private val frame = object : Runnable {
            override fun run() {
                val moving = tilt.step()
                val fading = stepFade()
                draw()
                animating = visible && (moving || fading)
                if (animating) handler.postDelayed(this, 16)
            }
        }

        private val minute = object : Runnable {
            override fun run() {
                if (!visible) return
                if (!animating) draw()
                scheduleMinute()
            }
        }

        private val events = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    // Screen off means the lock screen is next: have the clock ready, no fade-in on wake.
                    Intent.ACTION_SCREEN_OFF -> { clockTarget = 1f; clockAlpha = 1f }
                    Intent.ACTION_USER_PRESENT, Intent.ACTION_SCREEN_ON -> updateClockTarget(fade = true)
                    else -> if (visible && !animating) draw() // time or zone changed
                }
            }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            setOffsetNotificationsEnabled(false)
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_USER_PRESENT); addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_TIME_CHANGED); addAction(Intent.ACTION_TIMEZONE_CHANGED)
            }
            androidx.core.content.ContextCompat.registerReceiver(
                this@DepthClockWallpaperService, events, filter, androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            reloadIfChanged()
            updateClockTarget(fade = false)
        }

        override fun onDestroy() {
            visible = false
            handler.removeCallbacksAndMessages(null)
            tilt.stop()
            runCatching { unregisterReceiver(events) }
            planes?.recycle(); planes = null
        }

        /** Loads the saved design when it changed since last time (the app saved a new one). */
        private fun reloadIfChanged() {
            val stamp = DepthClockStore.stamp(applicationContext)
            if (stamp == loadedStamp && planes != null) return
            val next = DepthClockStore.load(applicationContext) ?: return
            planes?.recycle()
            planes = next
            config = DepthClockStore.config(applicationContext)
            loadedStamp = stamp
            if (Build.VERSION.SDK_INT >= 27) notifyColorsChanged()
        }

        /** Lets the system pick a readable colour for its own clock and icons over our photo. */
        override fun onComputeColors(): WallpaperColors? =
            if (Build.VERSION.SDK_INT >= 27) planes?.back?.let { runCatching { WallpaperColors.fromBitmap(it) }.getOrNull() } else null

        /** Should the clock show right now? Always on the lock screen; at home only if chosen. */
        private fun clockWanted(): Boolean {
            if (isPreview || config.onHome) return true
            if (Build.VERSION.SDK_INT >= 34) {
                val flags = wallpaperFlags
                // Set on only one screen: that's where the user put it, so show the clock there.
                if (flags == WallpaperManager.FLAG_LOCK || flags == WallpaperManager.FLAG_SYSTEM) return true
            }
            return keyguard.isKeyguardLocked
        }

        private fun updateClockTarget(fade: Boolean) {
            clockTarget = if (clockWanted()) 1f else 0f
            if (!fade || !visible) clockAlpha = clockTarget else animate()
        }

        private fun stepFade(): Boolean {
            if (clockAlpha == clockTarget) return false
            val step = 0.08f
            clockAlpha = if (clockAlpha < clockTarget) minOf(clockTarget, clockAlpha + step) else maxOf(clockTarget, clockAlpha - step)
            return clockAlpha != clockTarget
        }

        private fun animate() {
            if (!visible || animating) return
            animating = true
            handler.post(frame)
        }

        private fun scheduleMinute() {
            handler.removeCallbacks(minute)
            val now = System.currentTimeMillis()
            val wait = 60_000L - now % 60_000L + 30L // just after the minute turns
            handler.postAtTime(minute, SystemClock.uptimeMillis() + wait)
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, w: Int, h: Int) {
            width = w; height = h
            draw()
        }

        override fun onSurfaceRedrawNeeded(holder: SurfaceHolder) = draw()

        override fun onVisibilityChanged(isVisible: Boolean) {
            visible = isVisible
            handler.removeCallbacks(frame)
            handler.removeCallbacks(minute)
            animating = false
            tilt.stop()
            if (!isVisible) return
            reloadIfChanged()
            updateClockTarget(fade = false)
            tilt.start()
            draw()
            scheduleMinute()
        }

        private fun draw() {
            val p = planes ?: return
            if (width == 0 || height == 0) return
            val holder = surfaceHolder
            val canvas: Canvas = runCatching { holder.lockHardwareCanvas() }.getOrNull()
                ?: runCatching { holder.lockCanvas() }.getOrNull() ?: return
            try {
                DepthScene.draw(canvas, width, height, p, config.frame, config, Calendar.getInstance(), tilt.x, tilt.y, clockAlpha, paint)
            } finally {
                runCatching { holder.unlockCanvasAndPost(canvas) }
            }
        }
    }
}
