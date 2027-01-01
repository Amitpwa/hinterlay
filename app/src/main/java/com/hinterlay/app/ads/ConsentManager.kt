package com.hinterlay.app.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.FormError
import com.google.android.ump.UserMessagingPlatform
import com.hinterlay.app.cloud.Crash
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Google User Messaging Platform (a Google-certified CMP). Required by Google's EU User
 * Consent Policy for EEA/UK/Switzerland users and supports US state privacy regulations.
 * Configure the messages in AdMob > Privacy & messaging.
 */
class ConsentManager(context: Context) {

    private val info: ConsentInformation = UserMessagingPlatform.getConsentInformation(context)

    val canRequestAds: Boolean get() = info.canRequestAds()

    val isPrivacyOptionsRequired: Boolean
        get() = info.privacyOptionsRequirementStatus ==
            ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED

    private var running = false
    private var unfinished = false // the last try failed, or a form is waiting for a good moment
    private var retries = 0
    private var retryJob: Job? = null

    /**
     * Asks Google whether ads may be requested, showing the consent form where one is required. [onDone] runs after
     * every try. A failed try (no network at launch, say) is repeated after each of [RETRY_MS]; without that, one
     * failure left the app without ads until it was restarted.
     */
    fun gather(activity: ComponentActivity, onDone: () -> Unit) = request(activity, mayShowForm = true, onDone)

    /** Call when the app comes back to the front: picks up a request that failed or a form that is still waiting. */
    fun resume(activity: ComponentActivity, onDone: () -> Unit) {
        if (!unfinished || running) return
        retryJob?.cancel()
        retries = 0
        request(activity, mayShowForm = true, onDone)
    }

    private fun request(activity: ComponentActivity, mayShowForm: Boolean, onDone: () -> Unit) {
        if (running) return
        running = true
        val params = ConsentRequestParameters.Builder()
            // To test the EEA form on a device, add:
            // .setConsentDebugSettings(ConsentDebugSettings.Builder(activity)
            //     .setDebugGeography(ConsentDebugSettings.DebugGeography.DEBUG_GEOGRAPHY_EEA)
            //     .addTestDeviceHashedId("YOUR_HASHED_ID_FROM_LOGCAT").build())
            .build()
        info.requestConsentInfoUpdate(
            activity,
            params,
            {
                if (!mayShowForm && info.consentStatus == ConsentInformation.ConsentStatus.REQUIRED) {
                    // A timed retry must not throw a form over someone's editing: resume() shows it.
                    finish(activity, "form waits", null, onDone)
                    unfinished = true
                } else {
                    UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { finish(activity, "form", it, onDone) }
                }
            },
            { finish(activity, "update", it, onDone) },
        )
    }

    private fun finish(activity: ComponentActivity, step: String, error: FormError?, onDone: () -> Unit) {
        running = false
        unfinished = error != null && !canRequestAds
        Log.i(TAG, "consent $step: status=${info.consentStatus} canRequestAds=$canRequestAds")
        if (error != null) Log.w(TAG, "consent $step failed: code=${error.errorCode} ${error.message} (retry $retries of ${RETRY_MS.size})")
        onDone()
        if (error == null || !unfinished) return
        if (retries < RETRY_MS.size) {
            val wait = RETRY_MS[retries++]
            retryJob = activity.lifecycleScope.launch { delay(wait); request(activity, mayShowForm = false, onDone) }
        } else if (error.errorCode != FormError.ErrorCode.INTERNET_ERROR && !reported) {
            // Being offline is normal; anything else that survives every retry means lost ads, so report it once.
            reported = true
            Crash.nonFatal("consent $step", IllegalStateException(error.message), "consentCode" to error.errorCode)
        }
    }

    fun showPrivacyOptions(activity: Activity, onDone: (FormError?) -> Unit = {}) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { error -> onDone(error) }
    }

    private companion object {
        const val TAG = "Consent"
        val RETRY_MS = longArrayOf(5_000, 15_000, 45_000)
        var reported = false // once per app process
    }
}
