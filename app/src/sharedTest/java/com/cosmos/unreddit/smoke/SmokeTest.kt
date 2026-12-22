package com.cosmos.unreddit.smoke

import android.view.View
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.serviceLoaderEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cosmos.unreddit.MainActivity
import com.cosmos.unreddit.R
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.hamcrest.Matcher
import org.hamcrest.Matchers.allOf
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith

/**
 * The app's main path, end to end with the real screens and fake sources: the home feed shows
 * a post, tapping it opens the post with its comments, tapping the image opens the viewer,
 * and back returns the same way.
 *
 * Runs on the JVM with Robolectric (`testDebugUnitTest`) and on an emulator
 * (`connectedDebugAndroidTest`); see app/src/sharedTest.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class SmokeTest {

    private val hilt = HiltAndroidRule(this)
    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: TestRule = RuleChain.outerRule(HangGuard()).around(hilt).around(compose).around(HangGuard.LogOutcome())

    @Before
    fun noImageNetwork() {
        // Images would come from i.redd.it; this loader has no network fetcher, so nothing leaves.
        SingletonImageLoader.setUnsafe { context ->
            ImageLoader.Builder(context).serviceLoaderEnabled(false).build()
        }
    }

    @Test
    fun feedThenPostThenMediaViewer() {
        val title = allOf(withId(R.id.text_post_title), withText(SmokeFixtures.TITLE))

        compose.waitUntil(TIMEOUT) { exists(title) }
        onView(title).perform(click())

        // The comment list is Compose (its body text is a RedditView); the post header is a View.
        compose.waitUntil(TIMEOUT) {
            compose.onAllNodesWithText(SmokeFixtures.COMMENT_AUTHOR).fetchSemanticsNodes().isNotEmpty()
        }
        onView(withId(R.id.image_post)).perform(click())

        // The viewer is a dialog, so it is looked up in the dialog's window.
        compose.waitUntil(TIMEOUT) {
            runCatching { onView(withId(R.id.view_pager)).inRoot(isDialog()).check(matches(isDisplayed())) }.isSuccess
        }

        // Back closes the viewer, then the post, and the feed (with its bottom bar) is back.
        pressBack()
        compose.waitUntil(TIMEOUT) { exists(withId(R.id.image_post)) }
        pressBack()
        compose.waitUntil(TIMEOUT) { exists(title) }
        compose.waitUntil(TIMEOUT) { exists(withId(R.id.bottom_navigation)) }
    }

    private fun exists(matcher: Matcher<View>): Boolean = runCatching {
        onView(matcher).check(matches(isDisplayed()))
    }.isSuccess

    private companion object {
        const val TIMEOUT = 10_000L
    }
}
