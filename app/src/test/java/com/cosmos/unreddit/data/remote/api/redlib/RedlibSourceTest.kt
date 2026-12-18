package com.cosmos.unreddit.data.remote.api.redlib

import com.cosmos.unreddit.data.model.Sort
import com.cosmos.unreddit.data.model.TimeSorting
import com.cosmos.unreddit.data.remote.api.reddit.source.UnsupportedBySourceException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException

class RedlibSourceTest {

    private lateinit var first: MockWebServer
    private lateinit var second: MockWebServer

    @Before
    fun setUp() {
        first = MockWebServer().apply { start() }
        second = MockWebServer().apply { start() }
    }

    @After
    fun tearDown() {
        first.close()
        second.close()
    }

    private fun fixture(name: String) = javaClass.classLoader!!.getResource("redlib/$name")!!.readText()

    private fun html(name: String, code: Int = 200) =
        MockResponse.Builder().code(code).addHeader("Content-Type", "text/html").body(fixture(name)).build()

    private fun source(vararg servers: MockWebServer): RedlibSource {
        // Local test servers are plain HTTP on localhost, which the instance list allows.
        val list = servers.joinToString("\n") { it.url("/").toString() }
        return RedlibSource(OkHttpClient(), RedlibInstances({ flowOf(list) }), Dispatchers.Unconfined)
    }

    @Test
    fun readsASubredditWithPreferenceCookies() = runTest {
        first.enqueue(html("subreddit.html"))

        val listing = source(first).getSubreddit("AskReddit", Sort.TOP, TimeSorting.WEEK, "t3_x")

        assertEquals(5, listing.data.children.size)
        val request = first.takeRequest()
        assertEquals("/r/AskReddit/top?t=week&after=t3_x", request.target)
        val cookies = request.headers["Cookie"].orEmpty()
        assertTrue(cookies, cookies.contains("show_nsfw=on"))
        assertTrue(cookies, cookies.contains("use_hls=on"))
    }

    @Test
    fun decoyOrBotWallMovesToTheNextInstance() = runTest {
        first.enqueue(html("decoy.html"))
        second.enqueue(html("subreddit.html"))

        val listing = source(first, second).getSubreddit("AskReddit", Sort.HOT, null)

        assertEquals(5, listing.data.children.size)
        assertEquals(1, first.requestCount)
        assertEquals(1, second.requestCount)
    }

    @Test
    fun serverErrorAndUpstreamRateLimitAlsoMoveOn() = runTest {
        first.enqueue(MockResponse.Builder().code(502).build())
        second.enqueue(html("error_ratelimit.html", code = 404))

        try {
            source(first, second).getSubreddit("AskReddit", Sort.HOT, null)
            fail("Both instances failed")
        } catch (e: RedlibInstanceException) {
            assertTrue(e.message!!.contains("rate limit"))
        }
    }

    @Test
    fun contentErrorsDoNotFailOver() = runTest {
        first.enqueue(html("error_private.html", code = 404))

        try {
            source(first, second).getSubreddit("secretclub", Sort.HOT, null)
            fail("Expected 403")
        } catch (e: HttpException) {
            assertEquals(403, e.code())
        }
        assertEquals(0, second.requestCount)
    }

    @Test
    fun moreRepliesFetchTheSubThread() = runTest {
        first.enqueue(html("thread_continuation.html"))

        val more = source(first).getMoreChildren("redlib:c0002:2", "t3_1abc005")

        assertEquals("/comments/1abc005/_/c0002", first.takeRequest().target)
        assertEquals(3, more.json.data.things.size)
    }

    @Test
    fun unsupportedRequestsSaySo() = runTest {
        val source = source(first)
        for (call in listOf<suspend () -> Unit>(
            { source.getMoreChildren("abc,def", "t3_x") },
            { source.searchUser("x", null, null) },
            { source(/* none */).getSubreddit("x", Sort.HOT, null) }
        )) {
            try {
                call()
                fail("Expected UnsupportedBySourceException")
            } catch (e: UnsupportedBySourceException) {
                // Expected: the router moves on without counting a failure.
            }
        }
        assertEquals(0, first.requestCount)
    }

    @Test
    fun userCommentsGetTheirAuthor() = runTest {
        first.enqueue(html("user.html"))
        val listing = source(first).getUserComments("gallery_poster", Sort.NEW, null)
        val comment = listing.data.children[1] as com.cosmos.unreddit.data.remote.api.reddit.model.CommentChild
        assertEquals("gallery_poster", comment.data.author)
    }
}
