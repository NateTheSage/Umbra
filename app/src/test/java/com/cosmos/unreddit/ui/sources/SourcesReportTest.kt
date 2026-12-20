package com.cosmos.unreddit.ui.sources

import android.app.Application
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.cosmos.unreddit.ui.compose.theme.StealthTheme
import com.cosmos.unreddit.data.model.preferences.DataPreferences.RedditSource
import com.cosmos.unreddit.data.remote.api.reddit.oauth.RateLimitTracker
import com.cosmos.unreddit.data.remote.api.reddit.source.SourceDiagnostics
import com.cosmos.unreddit.data.remote.api.reddit.source.SourceKind
import com.cosmos.unreddit.data.remote.api.redlib.RedlibInstances
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class SourcesReportTest {

    private val now = 1_797_542_592_000L

    private val snapshot = SourcesSnapshot(
        nowMillis = now,
        appVersion = "3.0.0",
        choice = RedditSource.AUTO,
        legacyInAuto = false,
        scraperInAuto = true,
        redlibInAuto = true,
        imagesViaRedlib = true,
        videosViaRedlib = false,
        status = mapOf(
            SourceKind.REDDIT_APP to SourceDiagnostics.Status(
                lastSuccessAtMillis = now - 90_000,
                lastFailureAtMillis = now - 5_000,
                lastError = "HTTP 403",
                pausedUntil = mapOf("subreddit" to now + 25_000)
            )
        ),
        rateLimit = RateLimitTracker.State(87.0, 13, 420, now - 10_000),
        identityAppVersion = "Version 2024.47.0/Build 2029755",
        identityAndroidVersion = 14,
        identityCreatedAtMillis = now - 2 * 24 * 3600_000L,
        identityRotationDays = 7,
        tokenExpiresAtMillis = now + 3_600_000,
        redlib = listOf(
            RedlibInstances.InstanceStatus("https://redlib.example.org/".toHttpUrl(), 0, null, true),
            RedlibInstances.InstanceStatus("https://other.example.org/".toHttpUrl(), 2, now + 60_000, false)
        ),
        attempts = listOf(
            SourceDiagnostics.Attempt(now - 5_000, SourceKind.REDDIT_APP, "post", SourceDiagnostics.Outcome.FAILED, 230, "HTTP 403"),
            SourceDiagnostics.Attempt(now - 4_000, SourceKind.REDLIB, "post", SourceDiagnostics.Outcome.OK, 810, null)
        )
    )

    @Test
    fun statusDescribesEverySource() {
        val text = SourcesReport.status(snapshot)
        assertTrue(text, text.contains("Mode: Automatic"))
        assertTrue(text, text.contains("falls back to: Redlib, scraping"))
        assertTrue(text, text.contains("Images: through Redlib; videos: from Reddit's CDN"))
        assertTrue(text, text.contains("last worked: 1m 30s ago"))
        assertTrue(text, text.contains("subreddit paused for 25s"))
        assertTrue(text, text.contains("rate limit: 87 left, resets in 420s"))
        assertTrue(text, text.contains("Android 14"))
        assertTrue(text, text.contains("identity made 48h 0m ago, renewed every 7 days"))
        assertTrue(text, text.contains("token: valid for 1h 0m"))
        assertTrue(text, text.contains("redlib.example.org: last worked"))
        assertTrue(text, text.contains("other.example.org: paused for 1m 0s after 2 failure(s)"))
        assertTrue(text, text.contains("Scraping (old.reddit.com)"))
    }

    @Test
    fun reportHasLogAndNoSecrets() {
        val report = SourcesReport.full(snapshot)
        assertTrue(report, report.contains("Umbra 3.0.0"))
        assertTrue(report, report.contains("app    FAILED"))
        assertTrue(report, report.contains("redlib OK"))
        assertFalse(report, report.contains("Bearer"))
        assertFalse(report, report.contains("device"))
    }

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun screenShowsControlsAndReportsTaps() {
        val calls = mutableListOf<String>()
        val actions = object : SourcesActions {
            override fun onBack() { calls += "back" }
            override fun onLegacyInAutoChange(enabled: Boolean) { calls += "legacy=$enabled" }
            override fun onScraperInAutoChange(enabled: Boolean) { calls += "scraper=$enabled" }
            override fun onChooseRotation() { calls += "rotation" }
            override fun onResetIdentity() { calls += "reset" }
            override fun onCopyReport() { calls += "copy" }
            override fun onCopyCrashLog() { calls += "crash" }
            override fun onClearLog() { calls += "clear" }
        }
        compose.setContent {
            StealthTheme { SourcesScreen(snapshot = snapshot, hasCrashLog = false, actions = actions) }
        }

        compose.onNodeWithText("Use Reddit's public JSON pages").assertIsOff().performScrollTo().performClick()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("RESET DEVICE IDENTITY").performScrollTo().performClick()
        compose.onNodeWithText("COPY REPORT").performScrollTo().performClick()
        // No crash log saved: no button for it.
        compose.onAllNodesWithText("COPY LAST CRASH LOG").assertCountEquals(0)

        assertEquals(listOf("legacy=true", "back", "reset", "copy"), calls)
    }
}
