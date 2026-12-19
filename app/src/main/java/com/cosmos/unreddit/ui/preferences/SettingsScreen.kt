package com.cosmos.unreddit.ui.preferences

import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.cosmos.unreddit.R
import com.cosmos.unreddit.ui.compose.AppInsets
import com.cosmos.unreddit.ui.compose.components.AppBar
import com.cosmos.unreddit.ui.compose.components.PreferenceCategory
import com.cosmos.unreddit.ui.compose.components.PreferenceItem
import com.cosmos.unreddit.ui.compose.components.SwitchPreferenceItem

/** Everything the Settings screen shows. Summaries come ready to display. */
@Immutable
data class SettingsState(
    val nightModeSummary: String? = null,
    val leftHandedMode: Boolean = false,
    val textScaleSummary: String? = null,
    val dynamicColorAvailable: Boolean = false,
    val dynamicColor: Boolean = false,
    val showNsfw: Boolean = false,
    val showNsfwPreview: Boolean = false,
    val showSpoilerPreview: Boolean = false,
    val rememberRead: Boolean = false,
    val secureScreen: Boolean = false,
    val redditSourceSummary: String? = null,
    val proxySummary: String? = null,
    val privacyEnhancerSummary: String? = null,
    val redlibSummary: String? = null,
    val hasRedlibInstance: Boolean = false,
    val redlibInAuto: Boolean = false,
    val imagesViaRedlib: Boolean = false,
    val videosViaRedlib: Boolean = false
)

/** What the Settings screen asks its host to do. */
interface SettingsActions {
    fun onNightMode()
    fun onLeftHandedMode(enabled: Boolean)
    fun onTextScale()
    fun onDynamicColor(enabled: Boolean)
    fun onShowNsfw(enabled: Boolean)
    fun onShowNsfwPreview(enabled: Boolean)
    fun onShowSpoilerPreview(enabled: Boolean)
    fun onRememberRead(enabled: Boolean)
    fun onSecureScreen(enabled: Boolean)
    fun onClearData()
    fun onRedditSource()
    fun onOpenLinks()
    fun onProxy()
    fun onSourcesStatus()
    fun onPrivacyEnhancer()
    fun onBackup()
    fun onRedlibInstances()
    fun onRedlibInAuto(enabled: Boolean)
    fun onImagesViaRedlib(enabled: Boolean)
    fun onVideosViaRedlib(enabled: Boolean)
    fun onAbout()
    fun onPolicyDisclaimer()
}

@Composable
fun SettingsScreen(state: SettingsState, actions: SettingsActions) {
    Column(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(AppInsets.safeTopAndSides)
    ) {
        AppBar(title = stringResource(R.string.fragment_preferences_label))
        // The old list had no overscroll glow or stretch.
        CompositionLocalProvider(LocalOverscrollFactory provides null) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = AppInsets.safeBottom.asPaddingValues()
            ) {
                settings(state, actions)
            }
        }
    }
}

private fun LazyListScope.category(title: Int) {
    item(key = "category_$title", contentType = "category") {
        PreferenceCategory(stringResource(title))
    }
}

private fun LazyListScope.entry(key: String, content: @Composable () -> Unit) {
    item(key = key, contentType = "preference") { content() }
}

private fun LazyListScope.settings(state: SettingsState, actions: SettingsActions) {
    category(R.string.preference_category_ui)
    entry("night_mode") {
        PreferenceItem(
            title = stringResource(R.string.preference_night_mode),
            summary = state.nightModeSummary,
            onClick = actions::onNightMode
        )
    }
    entry("left_handed_mode") {
        SwitchPreferenceItem(
            title = stringResource(R.string.preference_left_handed_mode),
            checked = state.leftHandedMode,
            onCheckedChange = actions::onLeftHandedMode
        )
    }
    entry("text_scale") {
        PreferenceItem(
            title = stringResource(R.string.preference_text_scale),
            summary = state.textScaleSummary,
            onClick = actions::onTextScale
        )
    }
    // Wallpaper colors need Android 12; older devices don't see the option.
    if (state.dynamicColorAvailable) {
        entry("dynamic_color") {
            SwitchPreferenceItem(
                title = stringResource(R.string.preference_dynamic_color),
                summary = stringResource(R.string.preference_dynamic_color_summary),
                checked = state.dynamicColor,
                onCheckedChange = actions::onDynamicColor
            )
        }
    }

    category(R.string.preference_category_content)
    entry("show_nsfw") {
        SwitchPreferenceItem(
            title = stringResource(R.string.preference_show_nsfw),
            checked = state.showNsfw,
            onCheckedChange = actions::onShowNsfw
        )
    }
    entry("show_nsfw_preview") {
        SwitchPreferenceItem(
            title = stringResource(R.string.preference_show_nsfw_preview),
            checked = state.showNsfwPreview,
            enabled = state.showNsfw,
            onCheckedChange = actions::onShowNsfwPreview
        )
    }
    entry("show_spoiler_preview") {
        SwitchPreferenceItem(
            title = stringResource(R.string.preference_show_spoiler_preview),
            checked = state.showSpoilerPreview,
            onCheckedChange = actions::onShowSpoilerPreview
        )
    }

    category(R.string.preference_category_privacy)
    entry("remember_read") {
        SwitchPreferenceItem(
            title = stringResource(R.string.preference_remember_read),
            summary = stringResource(R.string.preference_remember_read_summary),
            checked = state.rememberRead,
            onCheckedChange = actions::onRememberRead
        )
    }
    entry("secure_screen") {
        SwitchPreferenceItem(
            title = stringResource(R.string.preference_secure_screen),
            summary = stringResource(R.string.preference_secure_screen_summary),
            checked = state.secureScreen,
            onCheckedChange = actions::onSecureScreen
        )
    }
    entry("clear_data") {
        PreferenceItem(
            title = stringResource(R.string.preference_clear_data),
            summary = stringResource(R.string.preference_clear_data_summary),
            onClick = actions::onClearData
        )
    }

    category(R.string.preference_category_data)
    entry("reddit_source") {
        PreferenceItem(
            title = stringResource(R.string.preference_reddit_source),
            summary = state.redditSourceSummary,
            onClick = actions::onRedditSource
        )
    }
    entry("open_links") {
        PreferenceItem(
            title = stringResource(R.string.preference_open_links),
            summary = stringResource(R.string.preference_open_links_summary),
            onClick = actions::onOpenLinks
        )
    }
    entry("proxy") {
        PreferenceItem(
            title = stringResource(R.string.preference_proxy),
            summary = state.proxySummary,
            onClick = actions::onProxy
        )
    }
    entry("sources_status") {
        PreferenceItem(
            title = stringResource(R.string.preference_sources_status),
            summary = stringResource(R.string.preference_sources_status_summary),
            onClick = actions::onSourcesStatus
        )
    }
    entry("privacy_enhancer") {
        PreferenceItem(
            title = stringResource(R.string.preference_privacy_enhancer),
            summary = state.privacyEnhancerSummary,
            onClick = actions::onPrivacyEnhancer
        )
    }
    entry("backup") {
        PreferenceItem(
            title = stringResource(R.string.preference_backup),
            onClick = actions::onBackup
        )
    }

    category(R.string.preference_category_redlib)
    entry("redlib_instances") {
        PreferenceItem(
            title = stringResource(R.string.preference_redlib_instances),
            summary = state.redlibSummary,
            onClick = actions::onRedlibInstances
        )
    }
    // The switches below only mean something once there is an instance to use.
    entry("redlib_in_auto") {
        SwitchPreferenceItem(
            title = stringResource(R.string.preference_redlib_in_auto),
            summary = stringResource(R.string.preference_redlib_in_auto_summary),
            summaryOff = needsInstance(state),
            checked = state.redlibInAuto,
            enabled = state.hasRedlibInstance,
            onCheckedChange = actions::onRedlibInAuto
        )
    }
    entry("images_via_redlib") {
        SwitchPreferenceItem(
            title = stringResource(R.string.preference_images_via_redlib),
            summary = stringResource(R.string.preference_images_via_redlib_summary),
            summaryOff = needsInstance(state),
            checked = state.imagesViaRedlib,
            enabled = state.hasRedlibInstance,
            onCheckedChange = actions::onImagesViaRedlib
        )
    }
    entry("videos_via_redlib") {
        SwitchPreferenceItem(
            title = stringResource(R.string.preference_videos_via_redlib),
            summary = stringResource(R.string.preference_videos_via_redlib_summary),
            summaryOff = needsInstance(state),
            checked = state.videosViaRedlib,
            enabled = state.hasRedlibInstance,
            onCheckedChange = actions::onVideosViaRedlib
        )
    }

    category(R.string.preference_category_misc)
    entry("about") {
        PreferenceItem(title = stringResource(R.string.preference_about), onClick = actions::onAbout)
    }
    entry("policy_disclaimer") {
        PreferenceItem(
            title = stringResource(R.string.preference_policy_disclaimer),
            onClick = actions::onPolicyDisclaimer
        )
    }
}

@Composable
private fun needsInstance(state: SettingsState): String? =
    if (state.hasRedlibInstance) null else stringResource(R.string.preference_redlib_needs_instance)
