package com.hinterlay.app.cloud

import android.content.Context
import android.util.Log
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.hinterlay.app.BuildConfig

/**
 * Firebase Crashlytics, only with consent.
 *
 *  - Off until the privacy policy is accepted and More > "Send crash reports" is on ([Cloud.crashReports]); the manifest
 *    keeps collection off until [apply] turns it on. Turning it off also deletes reports not sent yet.
 *  - Debug builds never collect (they are also built without Firebase).
 *  - What is sent: the stack trace, the phone model / Android version and the custom keys set here. Never a photo, a
 *    video, a sound or typed text. Messages of the non-fatal errors logged with [nonFatal] are scrubbed of file paths
 *    and content:// links first (a link can carry a file name).
 */
object Crash {
    private const val TAG = "Crash"

    private val enabled: Boolean get() = Cloud.available && Cloud.crashReports && !BuildConfig.DEBUG

    /** Applies the user's choice. Safe to call any time; a no-op without Firebase. */
    fun apply(context: Context) {
        if (!Cloud.available) return
        runCatching {
            val c = FirebaseCrashlytics.getInstance()
            val on = enabled
            c.isCrashlyticsCollectionEnabled = on
            if (!on) c.deleteUnsentReports()
        }.onFailure { Log.w(TAG, "can't apply crash-report setting", it) }
    }

    /**
     * Records a handled error (the app carried on, e.g. the export fell back to the CPU) with [keys] such as size,
     * frame rate, GPU or CPU path and encoder name. [where] names the place in a few words.
     */
    fun nonFatal(where: String, e: Throwable, vararg keys: Pair<String, Any?>) {
        if (!enabled) return
        runCatching {
            val c = FirebaseCrashlytics.getInstance()
            c.setCustomKey("where", where)
            keys.forEach { (k, v) ->
                when (v) {
                    is Int -> c.setCustomKey(k, v)
                    is Long -> c.setCustomKey(k, v)
                    is Boolean -> c.setCustomKey(k, v)
                    is Float -> c.setCustomKey(k, v)
                    is Double -> c.setCustomKey(k, v)
                    null -> c.setCustomKey(k, "")
                    else -> c.setCustomKey(k, scrub(v.toString()))
                }
            }
            c.recordException(Handled(where, e))
        }.onFailure { Log.w(TAG, "can't record $where", it) }
    }

    /** A copy of [e] without its message's paths and links (and without its causes, whose messages aren't scrubbed). */
    private class Handled(where: String, e: Throwable) :
        Exception("$where: ${e.javaClass.name}: ${scrub(e.message.orEmpty())}") {
        init { stackTrace = e.stackTrace }
    }

    private val link = Regex("""[a-zA-Z][a-zA-Z0-9+.-]*://\S+""")
    private val path = Regex("""(?<![\w])/[^\s:;,'"()]+""")

    /** Removes content://… links and /file/paths; keeps the rest (error codes, sizes). */
    fun scrub(s: String): String = s.replace(link, "<link>").replace(path, "<path>").take(300)

    /**
     * Test builds only (built with -Phinterlay.crashtest=true): crashes on purpose so the Crashlytics console can be
     * checked. [kind] "java" throws on the main thread, "native" crashes inside libhlaudio (RNNoise), "nonfatal" logs one.
     */
    fun testCrash(context: Context, kind: String?) {
        if (!BuildConfig.CRASH_TEST || kind == null) return
        Log.w(TAG, "test crash: $kind")
        when (kind) {
            "java" -> throw RuntimeException("Hinterlay test crash (Crashlytics check)")
            "native" -> com.hinterlay.app.audio.NeuralDenoise.testNativeCrash(context)
            "nonfatal" -> nonFatal("test", IllegalStateException("test non-fatal from content://media/external/video/42 /data/user/0/x.mp4"),
                "width" to 1080, "height" to 1920, "fps" to 30, "path" to "gpu", "encoder" to "c2.test.avc.encoder")
        }
    }
}
