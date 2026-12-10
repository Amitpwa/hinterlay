package com.hinterlay.app.ui.ar

import android.content.Context
import androidx.compose.runtime.Composable

/** AR video is built in (-Phinterlay.ar=true). The stub in src/noar has the same shape. */
object ArFeature {
    const val INCLUDED = true

    /** False only on devices that definitely can't run ARCore; unknown states still open the screen, which gates itself. */
    fun supported(context: Context): Boolean = try {
        com.google.ar.core.ArCoreApk.getInstance().checkAvailability(context) !=
            com.google.ar.core.ArCoreApk.Availability.UNSUPPORTED_DEVICE_NOT_CAPABLE
    } catch (e: Exception) { true }

    @Composable
    fun Screen(onBack: () -> Unit) = ArVideoScreen(onBack = onBack)
}
