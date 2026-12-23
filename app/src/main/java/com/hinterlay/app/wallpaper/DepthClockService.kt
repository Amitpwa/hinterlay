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

        /**
         * Unlock detection. USER_PRESENT isn't reliably delivered to a wallpaper process on recent
         * Android (it's deferred for background apps), so while the lock screen shows and the clock
         * should leave at home, check the keyguard a few times a second; it stops once unlocked and
         * starts again with the next screen-on. Not needed at all when the clock stays at home.
         */
        private val unlockWatch = object : Runnable {
            override fun run() {
                if (!visible) return
                val wanted = if (clockWanted()) 1f else 0f
                if (wanted != clockTarget) updateClockTarget(fade = true)
                if (needsUnlockWatch() && keyguard.isKeyguardLocked) handler.postDelayed(this, 350)
            }
        }

        private fun watchUnlock() {
            handler.removeCallbacks(unlockWatch)
            if (needsUnlockWatch()) handler.post(unlockWatch)
        }

        /** The clock changes at unlock when it leaves at home, or when the depth lock screen hides it while locked. */
        private fun needsUnlockWatch() = !config.onHome || DepthLock.enabled(applicationContext)

        private val events = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    // Screen off means the lock screen is next: have the clock ready, no fade-in on wake.
                    Intent.ACTION_SCREEN_OFF -> { clockTarget = 1f; clockAlpha = 1f }
                    Intent.ACTION_USER_PRESENT -> updateClockTarget(fade = true)
                    Intent.ACTION_SCREEN_ON -> { updateClockTarget(fade = true); watchUnlock() }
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
            if (isPreview) return true
            // The depth lock screen covers the lock screen with its own clock; the wallpaper's
            // clock would only show twice next to the phone's clock once it's swiped away.
            if (DepthLock.enabled(applicationContext) && keyguard.isKeyguardLocked) return false
            if (config.onHome) return true
            if (Build.VERSION.SDK_INT >= 34) {
                val flags = wallpaperFlags
                // Lock screen only: always show the clock.
                if (flags == WallpaperManager.FLAG_LOCK) return true
                // Home only, with the lock screen showing its own wallpaper: the user put it on
                // home on purpose, so show the clock. (A lock screen that just mirrors the home
                // wallpaper also reports FLAG_SYSTEM, so this needs the lock-wallpaper check.)
                if (flags == WallpaperManager.FLAG_SYSTEM && lockHasOwnWallpaper()) return true
            }
            return keyguard.isKeyguardLocked
        }

        private fun lockHasOwnWallpaper(): Boolean = runCatching {
            WallpaperManager.getInstance(applicationContext).getWallpaperId(WallpaperManager.FLAG_LOCK) >= 0
        }.getOrDefault(false)

        private fun updateClockTarget(fade: Boolean) {
            clockTarget = if (clockWanted()) 1f else 0f
            if (com.hinterlay.app.BuildConfig.DEBUG) android.util.Log.d(
                "DepthClock", "clock=$clockTarget locked=${keyguard.isKeyguardLocked} visible=$visible " +
                    "flags=${if (Build.VERSION.SDK_INT >= 34) wallpaperFlags else -1} lockOwn=${lockHasOwnWallpaper()}",
            )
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
            handler.removeCallbacks(unlockWatch)
            animating = false
            tilt.stop()
            if (!isVisible) return
            reloadIfChanged()
            updateClockTarget(fade = false)
            tilt.start()
            draw()
            scheduleMinute()
            watchUnlock()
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
