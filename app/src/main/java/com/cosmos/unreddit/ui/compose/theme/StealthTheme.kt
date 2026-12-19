package com.cosmos.unreddit.ui.compose.theme

import android.content.Context
import android.content.res.Configuration
import android.util.TypedValue
import androidx.annotation.AttrRes
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.cosmos.unreddit.R
import com.google.android.material.color.MaterialColors
import com.google.android.material.R as MaterialR
import androidx.appcompat.R as AppCompatR

/**
 * The app's own palette next to Material's color roles. Same names as the `appColor*`
 * theme attributes, which the fixed theme and the wallpaper (dynamic) overlay both set.
 */
@Immutable
data class AppColors(
    val primaryLight: Color,
    val onPrimaryLight: Color,
    val accent: Color,
    val chip: Color,
    val card: Color,
    val textSecondary: Color,
    val primarySoft: Color,
    val primaryFaint: Color,
    val accentSoft: Color,
    val switchTrack: Color,
    /** Text colors of the old TextViews (`android:textColorPrimary` and friends). */
    val textPrimary: Color,
    val text: Color,
    val textDisabled: Color
)

val LocalAppColors = staticCompositionLocalOf<AppColors> {
    error("StealthTheme is missing")
}

/**
 * Material 3 for Compose screens, built from the hosting Activity's View theme.
 *
 * Every color is read from the theme the Activity is already using, so a Compose screen
 * follows the fixed purple palette, the wallpaper colors and AMOLED black exactly like
 * the View screens around it, with no second copy of the palette to keep in step.
 */
@Composable
fun StealthTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    // The Activity is recreated when the theme or night mode changes, so one read is enough.
    val scheme = remember(context) { ThemeReader(context).colorScheme() }
    val appColors = remember(context) { ThemeReader(context).appColors() }
    CompositionLocalProvider(LocalAppColors provides appColors) {
        MaterialTheme(
            colorScheme = scheme,
            typography = AppTypography.material,
            shapes = AppShapes.material,
            content = content
        )
    }
}

/** Shortcut for the app palette inside [StealthTheme]. */
object StealthColors {
    val app: AppColors
        @Composable get() = LocalAppColors.current
}

internal class ThemeReader(private val context: Context) {

    private val isDark = context.resources.configuration.uiMode and
        Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

    fun color(@AttrRes attr: Int): Color = Color(MaterialColors.getColor(context, attr, 0))

    private fun bool(@AttrRes attr: Int): Boolean {
        val value = TypedValue()
        return context.theme.resolveAttribute(attr, value, true) && value.data != 0
    }

    fun colorScheme(): ColorScheme {
        val surface = color(MaterialR.attr.colorSurface)
        // The View theme only tints raised surfaces in dark mode (values-night); Compose
        // tints any surface with tonal elevation, so a tint equal to the surface turns it off.
        val tint = if (bool(MaterialR.attr.elevationOverlayEnabled)) {
            color(MaterialR.attr.elevationOverlayColor)
        } else {
            surface
        }
        val base = if (isDark) darkColorScheme() else lightColorScheme()
        return base.copy(
            primary = color(AppCompatR.attr.colorPrimary),
            onPrimary = color(MaterialR.attr.colorOnPrimary),
            primaryContainer = color(MaterialR.attr.colorPrimaryContainer),
            onPrimaryContainer = color(MaterialR.attr.colorOnPrimaryContainer),
            inversePrimary = color(MaterialR.attr.colorPrimaryInverse),
            secondary = color(MaterialR.attr.colorSecondary),
            onSecondary = color(MaterialR.attr.colorOnSecondary),
            secondaryContainer = color(MaterialR.attr.colorSecondaryContainer),
            onSecondaryContainer = color(MaterialR.attr.colorOnSecondaryContainer),
            tertiary = color(MaterialR.attr.colorTertiary),
            onTertiary = color(MaterialR.attr.colorOnTertiary),
            tertiaryContainer = color(MaterialR.attr.colorTertiaryContainer),
            onTertiaryContainer = color(MaterialR.attr.colorOnTertiaryContainer),
            background = color(android.R.attr.colorBackground),
            onBackground = color(MaterialR.attr.colorOnBackground),
            surface = surface,
            onSurface = color(MaterialR.attr.colorOnSurface),
            surfaceVariant = color(MaterialR.attr.colorSurfaceVariant),
            onSurfaceVariant = color(MaterialR.attr.colorOnSurfaceVariant),
            surfaceTint = tint,
            inverseSurface = color(MaterialR.attr.colorSurfaceInverse),
            inverseOnSurface = color(MaterialR.attr.colorOnSurfaceInverse),
            error = color(AppCompatR.attr.colorError),
            onError = color(MaterialR.attr.colorOnError),
            errorContainer = color(MaterialR.attr.colorErrorContainer),
            onErrorContainer = color(MaterialR.attr.colorOnErrorContainer),
            outline = color(MaterialR.attr.colorOutline),
            outlineVariant = color(MaterialR.attr.colorOutlineVariant),
            surfaceBright = color(MaterialR.attr.colorSurfaceBright),
            surfaceDim = color(MaterialR.attr.colorSurfaceDim),
            surfaceContainerLowest = color(MaterialR.attr.colorSurfaceContainerLowest),
            surfaceContainerLow = color(MaterialR.attr.colorSurfaceContainerLow),
            surfaceContainer = color(MaterialR.attr.colorSurfaceContainer),
            surfaceContainerHigh = color(MaterialR.attr.colorSurfaceContainerHigh),
            surfaceContainerHighest = color(MaterialR.attr.colorSurfaceContainerHighest)
        )
    }

    fun appColors(): AppColors = AppColors(
        primaryLight = color(R.attr.appColorPrimaryLight),
        onPrimaryLight = color(R.attr.appColorOnPrimaryLight),
        accent = color(R.attr.appColorAccent),
        chip = color(R.attr.appColorChip),
        card = color(R.attr.appColorCard),
        textSecondary = color(R.attr.appColorTextSecondary),
        primarySoft = color(R.attr.appColorPrimarySoft),
        primaryFaint = color(R.attr.appColorPrimaryFaint),
        accentSoft = color(R.attr.appColorAccentSoft),
        switchTrack = color(R.attr.appColorSwitchTrack),
        textPrimary = color(android.R.attr.textColorPrimary),
        text = color(android.R.attr.textColor),
        textDisabled = Color(context.getColor(R.color.text_color_disabled))
    )
}
