package com.cosmos.unreddit.smoke

import android.content.Intent
import android.os.Bundle
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.serviceLoaderEnabled
import androidx.navigation.NavDeepLinkBuilder
import androidx.navigation.fragment.NavHostFragment
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cosmos.unreddit.MainActivity
import com.cosmos.unreddit.R
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith

/**
 * MainActivity is exported. Another app must not be able to open an arbitrary screen with
 * arguments of its choosing through the Navigation library's own deep-link extras.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class ExternalIntentTest {

    private val hilt = HiltAndroidRule(this)

    @get:Rule
    val rules: TestRule = RuleChain.outerRule(HangGuard()).around(hilt)

    @Before
    fun noImageNetwork() {
        SingletonImageLoader.setUnsafe { ImageLoader.Builder(it).serviceLoaderEnabled(false).build() }
    }

    @Test
    fun navigationExtrasFromAnotherAppAreIgnored() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val intent = Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .putExtra(
                "android-support-nav:controller:deepLinkIds",
                intArrayOf(R.id.navigation_graph, R.id.post, R.id.postDetailsFragment)
            )
            .putExtra(
                "android-support-nav:controller:deepLinkExtras",
                Bundle().apply { putString("KEY_THREAD_PERMALINK", "/r/injected/comments/x/") }
            )

        assertEquals(R.id.postListFragment, destinationAfterLaunching(intent, expected = R.id.postDetailsFragment))
    }

    /**
     * Control: the same request in the exact form Navigation's own NavDeepLinkBuilder makes
     * (task flags dropped so it is handled in place). If this opened the post, the check above
     * would be meaningless.
     */
    @Test
    fun navigationsOwnDeepLinkFormatIsIgnoredToo() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val intent = NavDeepLinkBuilder(context)
            .setComponentName(MainActivity::class.java)
            .setGraph(R.navigation.navigation_graph)
            .setDestination(R.id.postDetailsFragment)
            .setArguments(Bundle().apply { putString("KEY_THREAD_PERMALINK", "/r/injected/comments/x/") })
            .createTaskStackBuilder()
            .editIntentAt(0)!!
            .setFlags(0)
        assertEquals(R.id.postListFragment, destinationAfterLaunching(intent, expected = R.id.postDetailsFragment))
    }

    /**
     * Where navigation settles after launch. Polled rather than "wait until idle": the post
     * screen's loading animation never lets the main thread go idle.
     */
    private fun destinationAfterLaunching(intent: Intent, expected: Int): Int? =
        ActivityScenario.launch<MainActivity>(intent).use { scenario ->
            var destination: Int? = null
            val deadline = System.currentTimeMillis() + 5_000
            do {
                scenario.onActivity { activity ->
                    val host = activity.supportFragmentManager
                        .findFragmentById(R.id.fragment_container) as NavHostFragment
                    destination = host.navController.currentDestination?.id
                }
                if (destination == expected) break
                Thread.sleep(100)
            } while (System.currentTimeMillis() < deadline)
            destination
        }
}
