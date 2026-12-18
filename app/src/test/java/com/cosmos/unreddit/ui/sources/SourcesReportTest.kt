package com.cosmos.unreddit.ui.sources

import android.app.Application
import android.view.LayoutInflater
import androidx.appcompat.view.ContextThemeWrapper
import androidx.test.core.app.ApplicationProvider
import com.cosmos.unreddit.R
import com.cosmos.unreddit.data.model.preferences.DataPreferences.RedditSource
import com.cosmos.unreddit.data.remote.api.reddit.oauth.RateLimitTracker
import com.cosmos.unreddit.data.remote.api.reddit.source.SourceDiagnostics
import com.cosmos.unreddit.data.remote.api.reddit.source.SourceKind
import com.cosmos.unreddit.data.remote.api.redlib.RedlibInstances
import com.cosmos.unreddit.databinding.FragmentSourcesBinding
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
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
        appVersion = "2.3.1-r1",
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
                pausedUntilMillis = now + 25_000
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
        assertTrue(text, text.contains("paused for 25s"))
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
        assertTrue(report, report.contains("Stealth 2.3.1-r1"))
        assertTrue(report, report.contains("app    FAILED"))
        assertTrue(report, report.contains("redlib OK"))
        assertFalse(report, report.contains("Bearer"))
        assertFalse(report, report.contains("device"))
    }

    @Test
    fun screenInflates() {
        val context = ContextThemeWrapper(ApplicationProvider.getApplicationContext(), R.style.AppTheme)
        val binding = FragmentSourcesBinding.inflate(LayoutInflater.from(context))
        assertNotNull(binding.switchLegacy)
        assertNotNull(binding.buttonResetIdentity)
        assertNotNull(binding.appBar.label)
    }
}
