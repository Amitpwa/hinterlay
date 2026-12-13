package com.hinterlay.app.update

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.appupdate.testing.FakeAppUpdateManager
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.remoteConfigSettings
import com.hinterlay.app.BuildConfig
import com.hinterlay.app.cloud.Cloud
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

/** What the app should do about an available update. */
enum class UpdateMode { NONE, FLEXIBLE, IMMEDIATE }

/**
 * The owner's update rules, set in Firebase Console > Remote Config (no server, no new release):
 *  - `update_min_version`: version codes below this MUST update (full-screen Play prompt, app blocked).
 *  - `update_recommended_version`: version codes below this get the soft prompt (background download).
 * Both default to 0, which means "never ask".
 */
data class UpdateRules(val minVersion: Long, val recommendedVersion: Long)

/**
 * Decides how to treat an update.
 *  [current] this install's version code, [available] the newest version code on Google Play,
 *  [rules] the Remote Config thresholds, [stalenessDays] days since Play first offered [available]
 *  to this device (null when unknown).
 */
fun decideUpdate(current: Long, available: Long, rules: UpdateRules, stalenessDays: Int?): UpdateMode {
    // Nothing newer on Play: nothing to do (this also covers a minimum raised before the release is live).
    if (available <= current) return UpdateMode.NONE
    return when {
        current < rules.minVersion -> UpdateMode.IMMEDIATE        // below the minimum: must update
        current < rules.recommendedVersion -> UpdateMode.FLEXIBLE // below the recommended: soft prompt
        else -> UpdateMode.NONE                                   // rules 0/0 (or Firebase unreachable): never ask
    }
}

/**
 * Play In-App Updates driven by Remote Config. [check] runs on every app resume: it reads the rules,
 * asks Play whether a newer version exists, and starts the forced (IMMEDIATE) or soft (FLEXIBLE) flow.
 * A forced update the user backs out of closes the app; the next launch asks again. A soft update
 * downloads in the background and [readyToInstall] turns true so the UI can offer "Restart".
 *
 * Works only for installs from Google Play. Debug builds can rehearse it with the extra
 * `hinterlay_test_update` = "force" or "soft" (uses Play's FakeAppUpdateManager).
 */
object UpdateManager {
    private const val TAG = "UpdateManager"
    private const val KEY_MIN = "update_min_version"
    private const val KEY_RECOMMENDED = "update_recommended_version"
    private const val PREFS = "in_app_update"
    private const val KEY_LAST_SOFT = "last_soft_prompt"
    private const val SOFT_GAP_MS = 24L * 60 * 60 * 1000 // soft prompt at most once a day

    private var manager: AppUpdateManager? = null
    private var mode = UpdateMode.NONE
    private var testRules: UpdateRules? = null
    private var checking = false

    private val _readyToInstall = MutableStateFlow(false)
    val readyToInstall: StateFlow<Boolean> = _readyToInstall.asStateFlow()

    private val listener = InstallStateUpdatedListener { state ->
        if (state.installStatus() == InstallStatus.DOWNLOADED) _readyToInstall.value = true
    }

    /** Debug only: rehearse an update without Google Play ("force" or "soft"). */
    fun useTestMode(context: Context, kind: String?) {
        if (!BuildConfig.DEBUG || kind == null) return
        val current = BuildConfig.VERSION_CODE.toLong()
        val fake = FakeAppUpdateManager(context.applicationContext).apply { setUpdateAvailable((current + 1).toInt()) }
        manager?.unregisterListener(listener)
        manager = fake.also { it.registerListener(listener) }
        testRules = if (kind == "force") UpdateRules(current + 1, current + 1) else UpdateRules(0, current + 1)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_LAST_SOFT).apply()
        Log.d(TAG, "Test mode: $kind")
    }

    private fun manager(context: Context): AppUpdateManager =
        manager ?: AppUpdateManagerFactory.create(context.applicationContext).also {
            it.registerListener(listener); manager = it
        }

    private suspend fun rules(): UpdateRules {
        testRules?.let { return it }
        if (!Cloud.available) return UpdateRules(0, 0)
        return runCatching {
            val rc = FirebaseRemoteConfig.getInstance()
            rc.setConfigSettingsAsync(remoteConfigSettings { minimumFetchIntervalInSeconds = if (BuildConfig.DEBUG) 0 else 3600 }).await()
            rc.setDefaultsAsync(mapOf(KEY_MIN to 0L, KEY_RECOMMENDED to 0L)).await()
            rc.fetchAndActivate().await()
            UpdateRules(rc.getLong(KEY_MIN), rc.getLong(KEY_RECOMMENDED))
        }.getOrElse { Log.w(TAG, "Remote Config failed: ${it.message}"); UpdateRules(0, 0) }
    }

    /** Call from the activity's onResume. Never throws; never blocks the app if anything fails. */
    suspend fun check(activity: Activity, launcher: ActivityResultLauncher<IntentSenderRequest>) {
        if (checking) return
        checking = true
        try {
            val m = manager(activity)
            val info: AppUpdateInfo = m.appUpdateInfo.await()
            if (info.installStatus() == InstallStatus.DOWNLOADED) { _readyToInstall.value = true; return }
            // A forced update that was interrupted (app sent to background) must resume.
            if (info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS) {
                start(m, info, AppUpdateType.IMMEDIATE, launcher); return
            }
            if (info.updateAvailability() != UpdateAvailability.UPDATE_AVAILABLE) return
            val rules = rules()
            mode = decideUpdate(BuildConfig.VERSION_CODE.toLong(), info.availableVersionCode().toLong(), rules, info.clientVersionStalenessDays())
            Log.d(TAG, "available=${info.availableVersionCode()} rules=$rules -> $mode")
            when (mode) {
                UpdateMode.IMMEDIATE -> if (info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)) start(m, info, AppUpdateType.IMMEDIATE, launcher)
                UpdateMode.FLEXIBLE -> {
                    val prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    val now = System.currentTimeMillis()
                    if (now - prefs.getLong(KEY_LAST_SOFT, 0L) >= SOFT_GAP_MS && info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)) {
                        prefs.edit().putLong(KEY_LAST_SOFT, now).apply()
                        start(m, info, AppUpdateType.FLEXIBLE, launcher)
                    }
                }
                UpdateMode.NONE -> Unit
            }
        } catch (e: Exception) {
            Log.w(TAG, "Update check failed: ${e.message}") // e.g. not installed from Play
        } finally {
            checking = false
        }
    }

    private fun start(m: AppUpdateManager, info: AppUpdateInfo, type: Int, launcher: ActivityResultLauncher<IntentSenderRequest>) {
        m.startUpdateFlowForResult(info, launcher, AppUpdateOptions.newBuilder(type).build())
        // Play's fake manager shows no UI; in test mode, act out the user accepting a soft update.
        (m as? FakeAppUpdateManager)?.let { fake ->
            if (type == AppUpdateType.FLEXIBLE) { fake.userAcceptsUpdate(); fake.downloadStarts(); fake.downloadCompletes() }
            Log.d(TAG, "Fake flow started: immediate=${fake.isImmediateFlowVisible} flexible=${fake.isConfirmationDialogVisible}")
        }
    }

    /** Result of the Play update screen. Backing out of a forced update closes the app. */
    fun onFlowResult(activity: Activity, resultCode: Int) {
        if (resultCode != Activity.RESULT_OK && mode == UpdateMode.IMMEDIATE) {
            Log.d(TAG, "Forced update declined: closing")
            activity.finishAffinity()
        }
    }

    /** Installs a downloaded soft update; the app restarts on the new version. */
    fun completeUpdate() {
        _readyToInstall.value = false
        manager?.completeUpdate()
    }
}
