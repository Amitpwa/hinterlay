package com.hinterlay.app.cloud

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import java.util.Calendar
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * "Daily idea": one playful notification each evening, built entirely on the phone (no server).
 * It picks a witty line and renders one of the built-in looks (text behind a person) as the big
 * picture, then opens Inspire when tapped. On by default once notifications are allowed; the
 * switch lives in More.
 */
object DailyIdeas {
    private const val PREFS = "daily_ideas"
    private const val KEY_ON = "on"
    private const val HOUR = 19 // evening, when people scroll and edit

    /** Title, body. Emojis welcome; keep them short and kind. */
    private val LINES = listOf(
        "Plot twist 🎬" to "Your camera roll has a main character. Put a word behind them.",
        "Golden hour ✨" to "That sunset photo deserves one big word tucked behind you.",
        "Your feed called 📞" to "It wants something it has never seen. Try a look from Inspire.",
        "Tiny challenge 🎯" to "Pick any photo, add one word, hide it behind your head. 30 seconds.",
        "Weekend energy 🌴" to "Curve your words into an arch above your best travel shot.",
        "Story idea 📱" to "Text behind you makes stories look like magazine covers.",
        "Boss mode 💼" to "Big black letters, standing right behind you. Try it today.",
        "Soft life 🌸" to "Elegant serif behind a portrait. Calm, clean, very you.",
        "Pet tax 🐶" to "Your pet's name, huge, behind them. The internet will thank you.",
        "Throwback 📸" to "Old photo, new look. Add the year behind the people in it.",
        "Make it pop 💥" to "Gold, chrome or ice letters behind your subject. One tap in Effects.",
        "Name in lights 💡" to "Write a friend's name behind them and send it as a surprise.",
    )

    fun isOn(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ON, true)

    fun setOn(context: Context, on: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ON, on).apply()
        if (on) schedule(context) else cancel(context)
    }

    /** Call at app start: (re)arms the evening alarm, which does not survive a reboot. */
    fun ensureScheduled(context: Context) { if (isOn(context)) schedule(context) }

    private fun pending(context: Context) = PendingIntent.getBroadcast(
        context, 7001, Intent(context, DailyIdeaReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun schedule(context: Context) {
        val next = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, HOUR); set(Calendar.MINUTE, Random.nextInt(0, 40)); set(Calendar.SECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        }
        // Inexact on purpose: no exact-alarm permission, and the system batches it with other work.
        context.getSystemService(AlarmManager::class.java)
            .setInexactRepeating(AlarmManager.RTC, next.timeInMillis, AlarmManager.INTERVAL_DAY, pending(context))
    }

    private fun cancel(context: Context) = context.getSystemService(AlarmManager::class.java).cancel(pending(context))

    /** Builds and posts today's idea. */
    suspend fun post(context: Context) {
        if (!isOn(context) || !Notifier.canPost(context)) return
        com.hinterlay.app.render.Compositor.init(context) // fonts, when the app was not running
        val day = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
        val (title, body) = LINES[day % LINES.size]
        val looks = ContentRepo.inspirations.value.filter { it.preset.photo != null }
        val picture = looks.getOrNull(day % looks.size.coerceAtLeast(1))?.let { look ->
            runCatching {
                val p = com.hinterlay.app.ui.screens.TemplateArt.planes(context, look.preset, 720, 900)
                Bitmap.createBitmap(720, 900, Bitmap.Config.ARGB_8888).also { out ->
                    val c = Canvas(out)
                    c.drawBitmap(p.photo, 0f, 0f, null)
                    c.drawBitmap(p.text, 0f, 0f, null)
                    p.subject?.let { c.drawBitmap(it, 0f, 0f, null) }
                }
            }.getOrNull()
        }
        Notifier.show(context, title, body, "inspire", picture)
    }
}

class DailyIdeaReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val done = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try { DailyIdeas.post(context.applicationContext) } finally { done.finish() }
        }
    }
}
