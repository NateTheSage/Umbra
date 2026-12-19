package com.cosmos.unreddit.ui.compose

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.Fragment
import com.cosmos.unreddit.ui.compose.theme.StealthTheme

/**
 * The view of a fragment whose screen is written in Compose, in the app's theme.
 *
 * The fragment's context is the Activity's, so the theme (fixed, wallpaper colors, AMOLED)
 * and the app's text size both carry over.
 */
fun Fragment.composeScreen(content: @Composable () -> Unit): ComposeView =
    ComposeView(requireContext()).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        // Like the View screens' inset listeners: use the insets, leave them for the
        // screens stacked on top (Android 10 and older stop at the first consumer).
        consumeWindowInsets = false
        setContent { StealthTheme(content) }
    }

/** System bars and cutout, the insets the View screens pad for (`safeInsets`). */
object AppInsets {
    val safe: WindowInsets
        @Composable get() = WindowInsets.systemBars.union(WindowInsets.displayCutout)

    val safeTopAndSides: WindowInsets
        @Composable get() = safe.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)

    val safeBottom: WindowInsets
        @Composable get() = safe.only(WindowInsetsSides.Bottom)
}
