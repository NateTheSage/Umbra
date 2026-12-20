package com.cosmos.unreddit.data.remote.api.reddit.source

import com.cosmos.unreddit.data.model.Sort
import com.cosmos.unreddit.data.model.TimeSorting
import com.cosmos.unreddit.data.model.preferences.DataPreferences.RedditSource
import com.cosmos.unreddit.data.remote.api.reddit.model.Child
import com.cosmos.unreddit.data.remote.api.reddit.model.Data
import com.cosmos.unreddit.data.remote.api.reddit.model.JsonMore
import com.cosmos.unreddit.data.remote.api.reddit.model.Listing
import com.cosmos.unreddit.data.remote.api.reddit.model.ListingData
import com.cosmos.unreddit.data.remote.api.reddit.model.MoreChildren
import com.squareup.moshi.JsonEncodingException
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

class SourceRouterTest {

    private var now = 0L
    private var choice = RedditSource.AUTO
    private var browserInAuto = false // off by default, as in the app
    private var redlibInAuto = true
    private var legacyInAuto = true
    private var scraperInAuto = true
    private val diagnostics = SourceDiagnostics { now }

    private val oauth = FakeSource("oauth")
    private val browser = FakeSource("browser")
    private val redlib = FakeSource("redlib").apply { unsupported = true }
    private val legacy = FakeSource("legacy")
    private val scraping = FakeSource("scraping")

    private val router = SourceRouter(
        { flowOf(SourceRouter.RoutingPreferences(
            source = choice.value,
            browserInAuto = browserInAuto,
            redlibInAuto = redlibInAuto,
            legacyInAuto = legacyInAuto,
            scraperInAuto = scraperInAuto
        )) },
        oauth, browser, redlib, legacy, scraping, diagnostics, { now }
    )

    private suspend fun fetch() = router.getSubreddit("pics", Sort.HOT, null)

    private fun http(code: Int, body: String = "") =
        HttpException(Response.error<Any>(code, body.toResponseBody()))

    @Test
    fun autoUsesTheAppApiWhenItWorks() = runTest {
        assertSame(oauth.listing, fetch())
        assertEquals(0, legacy.calls)
    }

    @Test
    fun autoFallsBackWhenTheAppApiIsBlocked() = runTest {
        oauth.failWith = http(403, "<html>blocked</html>")
        assertSame(legacy.listing, fetch())

        legacy.failWith = http(429)
        oauth.calls = 0
        // oauth is now backing off, legacy fails, scraping answers.
        assertSame(scraping.listing, fetch())
        assertEquals(0, oauth.calls)
    }

    @Test
    fun tokenAndParsingFailuresAlsoFallBack() = runTest {
        oauth.failWith = IOException("token request failed")
        assertSame(legacy.listing, fetch())

        now += 10 * 60_000 // past any backoff
        oauth.failWith = JsonEncodingException("got HTML")
        assertSame(legacy.listing, fetch())
    }

    @Test
    fun contentErrorsAreNotRetriedElsewhere() = runTest {
        oauth.failWith = http(404)
        expectFailure(404)

        oauth.failWith = http(403, """{"reason": "private", "message": "Forbidden", "error": 403}""")
        expectFailure(403)

        assertEquals(0, legacy.calls)
    }

    @Test
    fun failingSourceIsSkippedUntilItsBackoffEnds() = runTest {
        oauth.failWith = http(500)
        fetch()
        oauth.failWith = null
        oauth.calls = 0

        now += 29_000
        assertSame(legacy.listing, fetch())
        assertEquals(0, oauth.calls)

        now += 2_000
        assertSame(oauth.listing, fetch())
    }

    @Test
    fun everySourceIsTriedWhenAllAreBackingOff() = runTest {
        oauth.failWith = http(500)
        legacy.failWith = http(500)
        scraping.failWith = http(500)
        try {
            fetch()
            fail()
        } catch (e: AllSourcesFailedException) {
            assertEquals(500, (e.cause as HttpException).code())
            assertEquals(3, e.failures.size)
            assertTrue(e.failures.all { it.reason == SourceDiagnostics.FailureKind.SERVER_ERROR })
        }

        oauth.failWith = null
        assertSame(oauth.listing, fetch())
    }

    @Test
    fun scraperIsSkippedForOperationsItDoesNotImplement() = runTest {
        oauth.failWith = http(503)
        legacy.failWith = http(503)
        try {
            router.searchPost("kotlin", null, null)
            fail()
        } catch (e: AllSourcesFailedException) {
            assertEquals(0, scraping.calls)
        }
    }

    @Test
    fun explicitChoiceUsesOnlyThatSource() = runTest {
        choice = RedditSource.REDDIT_APP
        oauth.failWith = http(403)
        expectFailure(403)
        assertEquals(0, legacy.calls)

        choice = RedditSource.REDDIT_SCRAP
        assertSame(scraping.listing, fetch())
        // Not implemented by the scraper: uses the JSON source, as before.
        router.searchUser("someone", null, null)
        assertEquals(1, legacy.calls)
    }

    @Test
    fun redlibIsTriedAfterTheAppApiOnceConfigured() = runTest {
        redlib.unsupported = false
        oauth.failWith = http(429)
        assertSame(redlib.listing, fetch())
        assertEquals(0, legacy.calls)
    }

    @Test
    fun unconfiguredRedlibIsSkippedWithoutPenalty() = runTest {
        oauth.failWith = http(429)
        assertSame(legacy.listing, fetch())
        // Once configured, it's used straight away: skipping it didn't start a backoff.
        redlib.unsupported = false
        assertSame(redlib.listing, fetch())
    }

    @Test
    fun redlibCanBeLeftOutOfAutomatic() = runTest {
        redlib.unsupported = false
        redlibInAuto = false
        oauth.failWith = http(429)
        assertSame(legacy.listing, fetch())
        assertEquals(0, redlib.calls)

        // The "Redlib only" choice still uses it.
        choice = RedditSource.REDLIB
        assertSame(redlib.listing, fetch())
    }

    @Test
    fun failureSaysRedlibWasSwitchedOffInAutomatic() = runTest {
        redlibInAuto = false
        oauth.failWith = http(403)
        legacy.failWith = http(403)
        scraping.failWith = http(403)
        val e = runCatching { fetch() }.exceptionOrNull() as AllSourcesFailedException
        assertTrue(e.redlibTurnedOff)

        choice = RedditSource.REDDIT_APP
        val explicit = runCatching { fetch() }.exceptionOrNull() as AllSourcesFailedException
        assertEquals(false, explicit.redlibTurnedOff)
    }

    @Test
    fun browserLikeConnectionIsTheLastResort() = runTest {
        val announced = mutableListOf<SourceDiagnostics.Fallback>()
        val job = launch(kotlinx.coroutines.test.UnconfinedTestDispatcher(testScheduler)) {
            diagnostics.fallbacks.collect { announced += it }
        }
        browserInAuto = true
        oauth.failWith = http(403)
        legacy.failWith = http(403)
        scraping.failWith = http(403)
        assertSame(browser.listing, fetch())
        job.cancel()
        assertEquals(1, scraping.calls)
        // Still Reddit: no "loaded from another source" notice.
        assertEquals(emptyList<SourceDiagnostics.Fallback>(), announced)
    }

    @Test
    fun browserLikeConnectionWaitsForEverythingElse() = runTest {
        browserInAuto = true
        redlib.unsupported = false
        oauth.failWith = http(403)
        assertSame(redlib.listing, fetch())
        assertEquals(0, browser.calls)
    }

    @Test
    fun browserLikeConnectionCanBeTurnedOff() = runTest {
        oauth.failWith = http(403)
        assertSame(legacy.listing, fetch())
        assertEquals(0, browser.calls)
    }

    @Test
    fun browserLikeConnectionIsOnlyForAutomatic() = runTest {
        browserInAuto = true
        choice = RedditSource.REDDIT_APP
        oauth.failWith = http(403)
        runCatching { fetch() }
        assertEquals(0, browser.calls)
    }

    @Test
    fun aRefusedPostDoesNotPauseFeeds() = runTest {
        oauth.failWith = http(403)
        runCatching { router.getPost("/r/kotlin/comments/abc/title/", null, Sort.BEST) }
        oauth.failWith = null
        // Same moment: the app API is paused for posts, not for subreddit feeds.
        assertSame(oauth.listing, fetch())
        val paused = diagnostics.status.value.getValue(SourceKind.REDDIT_APP).pausedUntil
        assertEquals(setOf("post"), paused.keys)
    }

    @Test
    fun redlibMoreRepliesGoStraightToRedlib() = runTest {
        redlib.unsupported = false
        router.getMoreChildren("redlib:c1:2", "t3_x")
        assertEquals(1, redlib.calls)
        assertEquals(0, oauth.calls)
    }

    @Test
    fun fallbackSwitchesLeaveSourcesOutOfAutomatic() = runTest {
        oauth.failWith = http(429)
        legacyInAuto = false
        assertSame(scraping.listing, fetch())
        assertEquals(0, legacy.calls)

        now += 10 * 60_000
        scraperInAuto = false
        expectFailure(429)
    }

    @Test
    fun everyAttemptIsRecorded() = runTest {
        oauth.failWith = http(403, "<html>blocked</html>")
        fetch()

        val attempts = diagnostics.attempts.value.reversed()
        assertEquals(
            listOf(
                SourceKind.REDDIT_APP to SourceDiagnostics.Outcome.FAILED,
                SourceKind.REDLIB to SourceDiagnostics.Outcome.UNSUPPORTED,
                SourceKind.REDDIT_JSON to SourceDiagnostics.Outcome.OK
            ),
            attempts.map { it.source to it.outcome }
        )
        assertEquals("subreddit", attempts[0].operation)
        assertEquals("HTTP 403", attempts[0].detail)

        val status = diagnostics.status.value
        assertEquals(now + 30_000, status.getValue(SourceKind.REDDIT_APP).pausedUntilMillis)
        assertEquals(now, status.getValue(SourceKind.REDDIT_JSON).lastSuccessAtMillis)
        assertEquals(null, status[SourceKind.REDLIB]) // Unsupported doesn't count either way.
    }

    @Test
    fun fallbackIsAnnounced() = runTest {
        val announced = mutableListOf<SourceDiagnostics.Fallback>()
        val job = launch(kotlinx.coroutines.test.UnconfinedTestDispatcher(testScheduler)) {
            diagnostics.fallbacks.collect { announced += it }
        }
        oauth.failWith = http(429)
        fetch()
        job.cancel()
        assertEquals(
            listOf(
                SourceDiagnostics.Fallback(
                    SourceKind.REDDIT_APP, SourceDiagnostics.FailureKind.RATE_LIMITED, SourceKind.REDDIT_JSON
                )
            ),
            announced
        )
    }

    @Test
    fun contentErrorsAreRecordedAsSuch() = runTest {
        oauth.failWith = http(404)
        expectFailure(404)
        assertEquals(SourceDiagnostics.Outcome.CONTENT_ERROR, diagnostics.attempts.value.single().outcome)
    }

    @Test
    fun invalidNamesNeverReachASource() = runTest {
        try {
            router.getSubreddit("../api/v1/me", Sort.HOT, null)
            fail()
        } catch (e: HttpException) {
            assertEquals(404, e.code())
        }
        assertEquals(0, oauth.calls)
        assertEquals(0, legacy.calls)
    }

    @Test
    fun unknownStoredValueMeansAuto() {
        assertEquals(RedditSource.AUTO, RedditSource.fromValue(1)) // old Teddit value
        assertEquals(RedditSource.AUTO, RedditSource.fromValue(42))
    }

    /** Content errors come through as-is; source failures inside the summary. */
    private suspend fun expectFailure(code: Int) {
        try {
            fetch()
            fail("Expected HTTP $code")
        } catch (e: HttpException) {
            assertEquals(code, e.code())
        } catch (e: AllSourcesFailedException) {
            assertEquals(code, (e.cause as HttpException).code())
        }
    }

    @Test
    fun blockedEverywhereSaysSoAndThatRedlibIsNotSetUp() = runTest {
        oauth.failWith = http(403)
        redlib.unsupported = true
        legacy.failWith = http(403)
        scraping.failWith = http(403)
        try {
            fetch()
            fail()
        } catch (e: AllSourcesFailedException) {
            assertEquals(
                listOf(SourceKind.REDDIT_APP, SourceKind.REDDIT_JSON, SourceKind.SCRAPER),
                e.failures.map { it.source }
            )
            assertTrue(e.failures.all { it.reason == SourceDiagnostics.FailureKind.REFUSED })
            assertTrue(e.redlibNotSetUp)
        }
    }

    @Test
    fun pausedSourcesAreReportedWithWhyTheyWerePaused() = runTest {
        oauth.failWith = http(429)
        assertSame(legacy.listing, fetch()) // the app API is now paused
        legacy.failWith = http(500)
        scraping.failWith = http(500)
        try {
            fetch()
            fail()
        } catch (e: AllSourcesFailedException) {
            assertEquals(1, oauth.calls)
            val app = e.failures.single { it.source == SourceKind.REDDIT_APP }
            assertEquals(SourceDiagnostics.FailureKind.RATE_LIMITED, app.reason)
        }
    }

    @Test
    fun aReplyWithoutAPostIsNotAnAnswer() = runTest {
        // The fakes answer getPost with an empty listing, like the scraper on a block page.
        try {
            router.getPost("/r/kotlin/comments/abc/title/", null, Sort.BEST)
            fail()
        } catch (e: AllSourcesFailedException) {
            assertEquals(1, oauth.calls)
            assertEquals(1, legacy.calls)
            assertEquals(1, scraping.calls)
            assertEquals(
                listOf(SourceKind.REDDIT_APP, SourceKind.REDDIT_JSON, SourceKind.SCRAPER),
                e.failures.map { it.source }
            )
        }
    }

    @Test
    fun explicitBlockIsNotMistakenForAPrivateSubreddit() = runTest {
        choice = RedditSource.REDDIT_APP
        oauth.failWith = http(403)
        try {
            fetch()
            fail()
        } catch (e: AllSourcesFailedException) {
            assertEquals(SourceDiagnostics.FailureKind.REFUSED, e.failures.single().reason)
        }
    }

    private class FakeSource(name: String) : BaseRedditSource {
        val listing = Listing(name, ListingData(null, null, emptyList(), null, null))
        var failWith: Throwable? = null
        var unsupported = false
        var calls = 0

        private fun answer(): Listing {
            if (unsupported) throw NoRedlibInstanceException()
            calls++
            failWith?.let { throw it }
            return listing
        }

        override suspend fun getSubreddit(subreddit: String, sort: Sort, timeSorting: TimeSorting?, after: String?) = answer()
        override suspend fun getSubredditInfo(subreddit: String): Child = throw UnsupportedOperationException()
        override suspend fun searchInSubreddit(subreddit: String, query: String, sort: Sort?, timeSorting: TimeSorting?, after: String?) = answer()
        override suspend fun getPost(permalink: String, limit: Int?, sort: Sort) = listOf(answer())
        override suspend fun getMoreChildren(children: String, linkId: String): MoreChildren {
            answer()
            return MoreChildren(JsonMore(Data(emptyList())))
        }
        override suspend fun getUserInfo(user: String): Child = throw UnsupportedOperationException()
        override suspend fun getUserPosts(user: String, sort: Sort, timeSorting: TimeSorting?, after: String?) = answer()
        override suspend fun getUserComments(user: String, sort: Sort, timeSorting: TimeSorting?, after: String?) = answer()
        override suspend fun searchPost(query: String, sort: Sort?, timeSorting: TimeSorting?, after: String?) = answer()
        override suspend fun searchUser(query: String, sort: Sort?, timeSorting: TimeSorting?, after: String?) = answer()
        override suspend fun searchSubreddit(query: String, sort: Sort?, timeSorting: TimeSorting?, after: String?) = answer()
    }
}
