package com.cosmos.unreddit.ui.preferences

import android.app.Application
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasScrollAction
import com.cosmos.unreddit.ui.compose.theme.StealthTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.lang.reflect.Proxy

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class SettingsScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()

    /** Records each action as "name" or "name=argument". */
    private val actions = Proxy.newProxyInstance(
        SettingsActions::class.java.classLoader,
        arrayOf(SettingsActions::class.java)
    ) { _, method, args ->
        calls += method.name + (args?.singleOrNull()?.let { "=$it" } ?: "")
        null
    } as SettingsActions

    private fun show(state: SettingsState) {
        compose.setContent { StealthTheme { SettingsScreen(state = state, actions = actions) } }
    }

    private fun scrollTo(text: String) {
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(text))
    }

    @Test
    fun switchesAndLinksReportTheirActions() {
        show(SettingsState(nightModeSummary = "Dark", showNsfw = true, leftHandedMode = true))

        compose.onNodeWithText("Dark").performClick()
        compose.onNodeWithText("Left-handed mode").assertIsOn().performClick()
        scrollTo("Sources & diagnostics")
        compose.onNodeWithText("Sources & diagnostics").performClick()

        assertEquals(listOf("onNightMode", "onLeftHandedMode=false", "onSourcesStatus"), calls)
    }

    @Test
    fun nsfwPreviewFollowsNsfwAndRedlibSwitchesNeedAnInstance() {
        show(SettingsState(showNsfw = false, hasRedlibInstance = false))

        scrollTo("Show NSFW preview")
        compose.onNodeWithText("Show NSFW preview").assertIsNotEnabled().assertIsOff()
        scrollTo("Use Redlib as a fallback")
        compose.onNodeWithText("Use Redlib as a fallback").assertIsNotEnabled().performClick()
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun wallpaperColorsOnlyWhereAvailable() {
        show(SettingsState(dynamicColorAvailable = false))
        compose.onAllNodesWithText("Use wallpaper colors").assertCountEquals(0)
    }
}
