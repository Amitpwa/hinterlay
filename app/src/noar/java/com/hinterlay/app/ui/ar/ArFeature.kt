package com.hinterlay.app.ui.ar

import android.content.Context
import androidx.compose.runtime.Composable

/**
 * AR video is parked: its code, models and libraries live in app/src/ar and are left out of the build (smaller app,
 * no ARCore / Filament / screen-recording permission). Build with -Phinterlay.ar=true to bring it back.
 */
object ArFeature {
    const val INCLUDED = false

    fun supported(context: Context): Boolean = false

    @Composable
    fun Screen(onBack: () -> Unit) { onBack() }
}
