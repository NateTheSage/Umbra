package com.cosmos.unreddit.data.model.preferences

import androidx.appcompat.app.AppCompatDelegate
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey

data class UiPreferences(
    val nightMode: Int,
    val leftHandedMode: Boolean
) {
    object PreferencesKeys {
        val NIGHT_MODE = intPreferencesKey("night_mode")
        val LEFT_HANDED_MODE = booleanPreferencesKey("left_handed_mode")

        /** Text size as a percentage of Android's own setting. */
        val TEXT_SCALE = intPreferencesKey("text_scale")

        /** Hide content in recent apps and block screenshots (FLAG_SECURE). */
        val SECURE_SCREEN = booleanPreferencesKey("secure_screen")

        /** Use the wallpaper's colors (Android 12+) instead of the app's palette. */
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")

        /** Remember opened posts so they show as read. */
        val REMEMBER_READ = booleanPreferencesKey("remember_read")
    }

    /** Offered text sizes, in percent of the system size. */
    object TextScale {
        val CHOICES = listOf(90, 100, 115, 130)
        const val DEFAULT = 100

        /** Android's font scale with the app's text size applied on top. */
        fun fontScale(systemScale: Float, percent: Int): Float =
            systemScale * (percent.takeIf { it in CHOICES } ?: DEFAULT) / 100f
    }

    enum class NightMode(val index: Int, val mode: Int) {
        // Indexes must follow pref_night_mode_labels array
        LIGHT(0, AppCompatDelegate.MODE_NIGHT_NO),
        DARK(1, AppCompatDelegate.MODE_NIGHT_YES),
        AMOLED(2, 434),
        FOLLOW_SYSTEM(3, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);

        companion object {
            fun asIndex(nightMode: Int): Int? {
                return values().find { it.mode == nightMode }?.index
            }

            fun asMode(index: Int): Int? {
                return values().find { it.index == index }?.mode
            }

            fun isAmoled(nightMode: Int): Boolean {
                return values().find { it.mode == nightMode } == AMOLED
            }
        }
    }
}
