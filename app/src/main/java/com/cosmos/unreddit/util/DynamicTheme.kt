package com.cosmos.unreddit.util

import android.content.res.Resources
import com.cosmos.unreddit.R
import com.google.android.material.color.DynamicColors

/**
 * Opt-in wallpaper colors (Material You), Android 12 and later.
 *
 * The app theme keeps its fixed palette; when enabled, [ThemeOverlay.App.DynamicColors]
 * replaces the Material 3 roles and the app's palette attributes with the wallpaper's.
 * Applied to an activity's theme after setTheme() and before any view is inflated.
 */
object DynamicTheme {

    /** Whether this device can supply wallpaper colors. */
    val isAvailable: Boolean
        get() = DynamicColors.isDynamicColorAvailable()

    fun apply(theme: Resources.Theme, enabled: Boolean, amoled: Boolean) {
        if (!enabled || !isAvailable) return
        applyOverlays(theme, amoled)
    }

    /** The overlays alone, without the device check (tests call this directly). */
    internal fun applyOverlays(theme: Resources.Theme, amoled: Boolean) {
        theme.applyStyle(R.style.ThemeOverlay_App_DynamicColors, true)
        // Wallpaper surfaces are tinted greys; AMOLED keeps them black.
        if (amoled) theme.applyStyle(R.style.ThemeOverlay_App_AmoledSurfaces, true)
    }
}
