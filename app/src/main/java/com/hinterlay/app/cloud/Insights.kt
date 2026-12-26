package com.hinterlay.app.cloud

import android.app.Application
import android.content.Context
import android.os.Bundle
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics
import com.hinterlay.app.BuildConfig
import com.microsoft.clarity.Clarity
import com.microsoft.clarity.ClarityConfig
import com.microsoft.clarity.models.LogLevel
import androidx.compose.ui.Modifier
import com.microsoft.clarity.modifiers.clarityMask

/**
 * User-behaviour analytics in one place: Google Analytics (via Firebase) for events and screens, and
 * Microsoft Clarity for session replays and heatmaps.
 *
 * Privacy rules enforced here:
 *  - everything follows the "Share anonymous usage data" switch in More;
 *  - Clarity is PAUSED on screens that are mostly the user's photos or videos (camera, video editor,
 *    Library, stickers); the photo editor IS recorded, but every surface that draws the photo (or typed
 *    text) is marked with [privatePhoto], which Clarity replaces with a solid block before upload;
 *  - no names, emails or typed text are attached to any event.
 */

/** Hides this surface from Clarity recordings (drawn as a solid block). Use on anything that shows a user's photo or typed text. */
fun Modifier.privatePhoto(): Modifier = this.clarityMask()

object Insights {
    private var clarityStarted = false
    private var photoScreen = false

    /** Screens Clarity must not run on: they are mostly the user's own photos or videos (Library shows their creations).
     *  The photo editor is recorded instead, with its photo surfaces masked ([privatePhoto]). */
    private val photoScreens = setOf("camera", "quick_camera", "video", "library", "stickers", "depthclock", "arvideo")

    fun init(app: Application) {
        if (!Cloud.analyticsEnabled) return
        startClarity(app)
    }

    private fun startClarity(app: Application) {
        if (clarityStarted || BuildConfig.CLARITY_PROJECT_ID.isBlank()) return
        runCatching {
            // Debug builds log Clarity's start-up (tag "Clarity") to check the project id; release stays silent.
            val level = if (BuildConfig.DEBUG) LogLevel.Verbose else LogLevel.None
            Clarity.initialize(app, ClarityConfig(projectId = BuildConfig.CLARITY_PROJECT_ID, logLevel = level))
            clarityStarted = true
            Clarity.pause() // start paused; screen() resumes it on safe screens
        }
    }

    /** Called when the user turns usage data on or off. */
    fun setEnabled(context: Context, on: Boolean) {
        if (on) (context.applicationContext as? Application)?.let { startClarity(it) }
        if (clarityStarted) runCatching { if (on && !photoScreen) Clarity.resume() else Clarity.pause() }
    }

    /** Tells both tools which screen the user is on. Safe to call on every change. */
    fun screen(name: String) {
        photoScreen = name in photoScreens
        if (clarityStarted) runCatching {
            if (photoScreen || !Cloud.analyticsEnabled) Clarity.pause() else Clarity.resume()
            Clarity.setCurrentScreenName(name)
        }
        if (Cloud.available && Cloud.analyticsEnabled) {
            val ctx = FirebaseApp.getInstance().applicationContext
            val b = Bundle().apply {
                putString(FirebaseAnalytics.Param.SCREEN_NAME, name)
                putString(FirebaseAnalytics.Param.SCREEN_CLASS, "MainActivity")
            }
            FirebaseAnalytics.getInstance(ctx).logEvent(FirebaseAnalytics.Event.SCREEN_VIEW, b)
        }
    }

    /** Mirrors a product event into Clarity so it can be filtered in session replays. */
    fun event(name: String) {
        if (clarityStarted && !photoScreen && Cloud.analyticsEnabled) runCatching { Clarity.sendCustomEvent(name) }
    }
}
