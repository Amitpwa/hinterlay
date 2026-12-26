package com.hinterlay.app.wallpaper

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.hinterlay.app.R
import java.util.Calendar

/**
 * Depth lock screen (opt-in): Android gives apps no way to hide the system lock-screen clock, so
 * when this is on, Hinterlay covers the lock screen with its own full-screen view each time the
 * screen goes off: photo -> our clock -> subject, drawn by [DepthScene] from the same planes as the
 * live wallpaper. Swipe up to reveal the real lock screen (PIN, fingerprint, notifications); an
 * unlock underneath (fingerprint, face) also clears it.
 *
 * It never replaces the real lock: it is a picture on top of it. It steps aside for calls.
 */
object DepthLock {
    private const val PREFS = "depth_lock"
    private const val KEY_ON = "on"

    fun enabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ON, false)

    /** Android's "Display over other apps" permission, needed to draw over the lock screen. */
    fun canDraw(context: Context): Boolean = Settings.canDrawOverlays(context)

    fun permissionIntent(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))

    /** Turns it on or off and starts/stops the service to match. */
    fun set(context: Context, on: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ON, on).apply()
        sync(context)
    }

    /** Runs the service when it's on, allowed and there is a design to show; stops it otherwise. */
    fun sync(context: Context) {
        val app = context.applicationContext
        val run = enabled(app) && canDraw(app) && DepthClockStore.hasWallpaper(app)
        val intent = Intent(app, DepthLockService::class.java)
        if (run) runCatching { ContextCompat.startForegroundService(app, intent) }
        else app.stopService(intent)
    }
}

/** Starts the depth lock screen again after a restart or an app update. */
class DepthLockBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            DepthLock.sync(context)
        }
    }
}

class DepthLockService : Service() {
    private val audio by lazy { getSystemService(AUDIO_SERVICE) as AudioManager }

    private val events = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val shown = DepthLockActivity.current
            when (intent.action) {
                // Put it up while the screen is dark, so it's already there when the phone wakes.
                Intent.ACTION_SCREEN_OFF -> show()
                Intent.ACTION_SCREEN_ON -> shown?.wake()
                Intent.ACTION_USER_PRESENT -> shown?.leave()
                else -> shown?.redraw() // time or time zone changed
            }
        }
    }

    private fun inCall(): Boolean = when (audio.mode) {
        AudioManager.MODE_RINGTONE, AudioManager.MODE_IN_CALL, AudioManager.MODE_IN_COMMUNICATION -> true
        else -> false
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startInForeground()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_TIME_CHANGED); addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(this, events, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_OFF) {
            DepthLock.set(this, false)
            stopSelf()
            return START_NOT_STICKY
        }
        if (!DepthLock.enabled(this) || !DepthLock.canDraw(this)) { stopSelf(); return START_NOT_STICKY }
        return START_STICKY
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(events) }
        DepthLockActivity.current?.finish()
        super.onDestroy()
    }

    private fun log(msg: String) { if (com.hinterlay.app.BuildConfig.DEBUG) android.util.Log.d("DepthLock", msg) }

    /**
     * Opens the depth lock screen as a "show when locked" screen (like an alarm or the camera), so
     * it sits above the system lock screen. Starting it from the background is allowed because the
     * user granted "Display over other apps".
     */
    private fun show() {
        log("show: shown=${DepthLockActivity.current != null} inCall=${inCall()} canDraw=${DepthLock.canDraw(this)}")
        if (DepthLockActivity.current != null || inCall() || !DepthLock.canDraw(this)) return
        if (!DepthClockStore.hasWallpaper(this)) return
        runCatching {
            startActivity(
                Intent(this, DepthLockActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS or Intent.FLAG_ACTIVITY_NO_USER_ACTION,
                ),
            )
        }.onFailure { log("start failed: $it") }
    }

    private fun startInForeground() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Depth lock screen", NotificationManager.IMPORTANCE_MIN).apply {
                    description = "Shown while Hinterlay draws your depth clock over the lock screen"
                    setShowBadge(false)
                },
            )
        }
        val off = PendingIntent.getService(
            this, 1, Intent(this, DepthLockService::class.java).setAction(ACTION_OFF),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n: Notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle("Depth lock screen is on")
            .setContentText("Your depth clock covers the lock screen. Swipe up on it to unlock.")
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true)
            .setSilent(true)
            .addAction(0, "Turn off", off)
            .build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(NOTIF_ID, n)
    }

    companion object {
        private const val CHANNEL = "depth_lock"
        private const val NOTIF_ID = 4107
        private const val ACTION_OFF = "com.hinterlay.app.DEPTH_LOCK_OFF"
    }
}

/**
 * The depth lock screen itself: a full-screen "show when locked" screen above the system lock
 * screen. Swipe up (or Back) reveals the real lock screen; an unlock underneath (fingerprint, face,
 * Smart Lock) closes it too. It never unlocks anything itself.
 */
class DepthLockActivity : android.app.Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private val keyguard by lazy { getSystemService(KEYGUARD_SERVICE) as KeyguardManager }
    private lateinit var view: DepthLockView

    /** Unlocked underneath (USER_PRESENT can arrive late for background apps): check a few times a second while shown. */
    private val watcher = object : Runnable {
        override fun run() {
            if (!keyguard.isKeyguardLocked) { close(); return }
            handler.postDelayed(this, 350)
        }
    }

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION") run { window.statusBarColor = Color.TRANSPARENT; window.navigationBarColor = Color.TRANSPARENT }
        view = DepthLockView(this) { close() }
        if (!view.reload()) { finish(); return }
        setContentView(view)
        current = this
    }

    override fun onResume() {
        super.onResume()
        // Keep the status bar (time, battery) like a lock screen; hide only the navigation bar.
        androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
            hide(androidx.core.view.WindowInsetsCompat.Type.navigationBars())
            systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        view.wake()
        handler.removeCallbacks(watcher)
        handler.postDelayed(watcher, 350)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(watcher)
        view.sleep()
    }

    override fun onDestroy() {
        if (current === this) current = null
        handler.removeCallbacksAndMessages(null)
        if (::view.isInitialized) view.release()
        super.onDestroy()
    }

    @Deprecated("Back reveals the real lock screen")
    @Suppress("DEPRECATION")
    override fun onBackPressed() = leave()

    fun wake() = view.wake()
    fun redraw() = view.invalidate()
    fun leave() = view.leave()

    private fun close() {
        if (isFinishing) return
        finish()
        @Suppress("DEPRECATION") overridePendingTransition(0, 0)
    }

    companion object {
        /** The one showing now, if any (only ever one: singleInstance). */
        @Volatile var current: DepthLockActivity? = null
            private set
    }
}

/**
 * The full-screen depth lock view. Drawn by [DepthScene.draw] with the saved planes and framing,
 * tilt parallax while the screen is on, and a quiet "Swipe up to unlock" line. Swiping up slides it
 * away; tapping does nothing (so a pocket touch can't open anything).
 */
@SuppressLint("ViewConstructor")
class DepthLockView(context: Context, private val onGone: () -> Unit) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; alpha = 190; textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setShadowLayer(8f, 0f, 0f, 0x55000000)
    }
    private val tilt = TiltSensor(context) { postInvalidateOnAnimation() }
    private var planes: DepthPlanes? = null
    private var config = DepthClockConfig()
    private var stamp = -1L
    private var leaving = false
    private var downY = 0f
    private var velocity: VelocityTracker? = null
    private var minute: Runnable? = null

    init {
        isClickable = true
    }

    /** Loads the saved design if it changed. False when there's nothing to show. */
    fun reload(): Boolean {
        val s = DepthClockStore.stamp(context)
        if (s == stamp && planes != null) return true
        val next = DepthClockStore.load(context) ?: return planes != null
        planes?.recycle()
        planes = next
        config = DepthClockStore.config(context)
        stamp = s
        invalidate()
        return true
    }

    /** Screen on: start the tilt and the minute tick. */
    fun wake() {
        tilt.start()
        scheduleMinute()
        invalidate()
    }

    private fun scheduleMinute() {
        minute?.let { removeCallbacks(it) }
        val r = Runnable { invalidate(); scheduleMinute() }
        minute = r
        val now = System.currentTimeMillis()
        postDelayed(r, 60_000L - now % 60_000L + 30L)
    }

    /** Screen off or covered: no sensor, no minute tick. */
    fun sleep() {
        tilt.stop()
        minute?.let { removeCallbacks(it) }
    }

    /** Slides away, then closes the screen (swipe, Back or unlock). */
    fun leave(fromY: Float = translationY, speed: Float = 0f) {
        if (leaving) return
        leaving = true
        val target = -height.toFloat()
        val ms = if (speed < -1500f) 180L else 260L
        ValueAnimator.ofFloat(fromY, target).apply {
            duration = ms
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                translationY = it.animatedValue as Float
                alpha = 1f - 0.4f * (translationY / target).coerceIn(0f, 1f)
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) = onGone()
            })
            start()
        }
    }

    fun release() {
        tilt.stop()
        minute?.let { removeCallbacks(it) }
        planes?.recycle(); planes = null
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        tilt.stop()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (leaving) return true
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downY = e.rawY
                velocity = VelocityTracker.obtain().also { it.addMovement(e) }
            }
            MotionEvent.ACTION_MOVE -> {
                velocity?.addMovement(e)
                translationY = (e.rawY - downY).coerceAtMost(0f)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                velocity?.addMovement(e)
                velocity?.computeCurrentVelocity(1000)
                val vy = velocity?.yVelocity ?: 0f
                velocity?.recycle(); velocity = null
                if (translationY < -height * 0.22f || vy < -1200f) leave(translationY, vy)
                else animate().translationY(0f).setDuration(200).start()
            }
        }
        return true
    }

    override fun onDraw(canvas: Canvas) {
        val p = planes ?: return
        val w = width; val h = height
        if (w == 0 || h == 0) return
        val moving = tilt.step()
        canvas.drawColor(Color.BLACK)
        DepthScene.draw(canvas, w, h, p, config.frame, config, Calendar.getInstance(), tilt.x, tilt.y, 1f, paint)
        // Quiet hint at the bottom; fades with the swipe.
        val d = resources.displayMetrics.density
        hintPaint.textSize = 13f * d
        canvas.drawText("Swipe up to unlock", w / 2f, h - 48f * d, hintPaint)
        if (moving && !leaving) postInvalidateOnAnimation()
    }
}
