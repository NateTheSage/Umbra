package com.cosmos.unreddit.data.remote.api.reddit.oauth

import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.util.Base64
import kotlin.random.Random

/**
 * Token fetching, caching and request signing, against a local server standing in for
 * Reddit. No real Reddit request is made.
 */
class RedditTokenLayerTest {

    private lateinit var server: MockWebServer
    private val client = OkHttpClient()
    private var now = 1_000_000L
    private val DAY = 24 * 60 * 60 * 1000L

    private val identity = DeviceIdentity.generate(TEST_VERSIONS, Random(1))

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun tokenResponse(token: String, expiresIn: Long = 86_400, loid: String? = "loid-1") =
        MockResponse.Builder()
            .code(200)
            .addHeader("Content-Type", "application/json")
            .apply {
                loid?.let { addHeader("x-reddit-loid", it) }
                addHeader("x-reddit-session", "session-1")
            }
            .body("""{"access_token":"$token","expires_in":$expiresIn,"scope":["*"],"token_type":"bearer"}""")
            .build()

    private fun fetcher() = RedditTokenFetcher(client, { now }, server.url("/auth/v2/oauth/access-token/loid"))

    private fun manager(store: FakeAuthStore = FakeAuthStore()) =
        RedditTokenManager(fetcher(), store, { TEST_VERSIONS }, { now })

    // region Fetcher

    @Test
    fun fetcherSendsTheAppsTokenRequest() = runTest {
        server.enqueue(tokenResponse("abc"))

        val token = fetcher().fetch(identity)

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        val basic = request.headers["Authorization"]!!.removePrefix("Basic ")
        assertEquals("ohXpoqrZYub1kg:", String(Base64.getDecoder().decode(basic)))
        assertEquals("""{"scopes":["*","email","pii"]}""", request.body!!.utf8())
        assertEquals(identity.userAgent, request.headers["User-Agent"])
        assertEquals(identity.deviceId, request.headers["X-Reddit-Device-Id"])
        assertEquals(identity.deviceId, request.headers["client-vendor-id"])
        assertTrue(request.headers["User-Agent"]!!.matches(Regex("""Reddit/Version .+/Build \d+/Android \d+""")))

        assertEquals("abc", token.accessToken)
        assertEquals(now + 86_400_000, token.expiresAtMillis)
        assertEquals("loid-1", token.loid)
        assertEquals("session-1", token.session)
    }

    @Test
    fun fetcherSendsPreviousLoidOnRefresh() = runTest {
        server.enqueue(tokenResponse("new", loid = null))

        val token = fetcher().fetch(identity, RedditToken("old", 0, loid = "kept-loid", session = "s"))

        val request = server.takeRequest()
        assertEquals("kept-loid", request.headers["x-reddit-loid"])
        assertEquals("kept-loid", token.loid)
    }

    @Test
    fun fetcherFailsOnHttpErrorAndBadBodies() = runTest {
        server.enqueue(MockResponse.Builder().code(401).body("""{"message":"Unauthorized"}""").build())
        server.enqueue(MockResponse.Builder().code(200).body("<html>blocked</html>").build())
        server.enqueue(MockResponse.Builder().code(200).body("""{"expires_in":10}""").build())

        repeat(3) {
            try {
                fetcher().fetch(identity)
                fail("Expected TokenException")
            } catch (e: RedditTokenFetcher.TokenException) {
                // Expected.
            }
        }
    }

    // endregion

    // region Manager

    @Test
    fun managerCachesTheTokenUntilCloseToExpiry() = runTest {
        server.enqueue(tokenResponse("first", expiresIn = 3600))
        server.enqueue(tokenResponse("second", expiresIn = 3600))
        val manager = manager()

        assertEquals("first", manager.token().accessToken)
        now += 3600_000 - RedditToken.REFRESH_MARGIN_MILLIS - 1
        assertEquals("first", manager.token().accessToken)
        now += 2
        assertEquals("second", manager.token().accessToken)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun managerKeepsIdentityAndTokenAcrossRestarts() = runTest {
        server.enqueue(tokenResponse("persisted"))
        val store = FakeAuthStore()

        val first = manager(store)
        val token = first.token()
        val identity = first.identity()

        val second = manager(store)
        assertEquals(token, second.token())
        assertEquals(identity, second.identity())
        assertEquals(1, server.requestCount)
    }

    @Test
    fun rejectionRefreshesOnlyOnce() = runTest {
        server.enqueue(tokenResponse("first"))
        server.enqueue(tokenResponse("second"))
        val manager = manager()

        val first = manager.token()
        assertEquals("second", manager.refreshAfterRejection(first.accessToken).accessToken)
        // A second caller reporting the same old token gets the new one, no extra fetch.
        assertEquals("second", manager.refreshAfterRejection(first.accessToken).accessToken)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun staleTokenIsReplacedOnNextRequest() = runTest {
        server.enqueue(tokenResponse("first"))
        server.enqueue(tokenResponse("second"))
        val manager = manager()

        manager.markStale(manager.token().accessToken)
        assertEquals("second", manager.token().accessToken)
    }

    @Test
    fun failedFetchIsNotRetriedDuringCooldown() = runTest {
        server.enqueue(MockResponse.Builder().code(500).build())
        server.enqueue(tokenResponse("later"))
        val manager = manager()

        repeat(2) {
            try {
                manager.token()
                fail("Expected IOException")
            } catch (e: IOException) {
                // Expected.
            }
        }
        assertEquals(1, server.requestCount)

        now += RedditTokenManager.FAILURE_COOLDOWN_MILLIS + 1
        assertEquals("later", manager.token().accessToken)
    }

    @Test
    fun resetIdentityStartsOver() = runTest {
        server.enqueue(tokenResponse("first"))
        server.enqueue(tokenResponse("second", loid = "loid-2"))
        val store = FakeAuthStore()
        val manager = manager(store)

        val oldIdentity = manager.identity()
        manager.token()
        manager.resetIdentity()

        assertNotEquals(oldIdentity.deviceId, manager.identity().deviceId)
        assertNull(store.token)
        manager.token()
        server.takeRequest()
        val second = server.takeRequest()
        assertNull("A new device must not send the old loid", second.headers["x-reddit-loid"])
    }

    @Test
    fun identityRotatesOnlyWhenOld() = runTest {
        val store = FakeAuthStore()
        val manager = manager(store)
        val first = manager.identity()
        assertEquals(now, first.createdAtMillis)

        now += 6 * DAY
        assertEquals(false, manager.rotateIfOlderThan(7 * DAY))
        assertEquals(first.deviceId, manager.identity().deviceId)

        now += 2 * DAY
        assertEquals(true, manager.rotateIfOlderThan(7 * DAY))
        assertNotEquals(first.deviceId, manager.identity().deviceId)
        assertEquals(now, manager.identity().createdAtMillis)
    }

    @Test
    fun identityOfUnknownAgeCountsAsOld() = runTest {
        val legacy = DeviceIdentity.generate(TEST_VERSIONS, Random(3)).copy(createdAtMillis = 0)
        val manager = manager(FakeAuthStore(identity = legacy))
        assertEquals(true, manager.rotateIfOlderThan(30 * DAY))
    }

    // endregion

    // region Interceptor

    private fun apiClient(manager: RedditTokenManager, tracker: RateLimitTracker = RateLimitTracker()) =
        OkHttpClient.Builder()
            .addInterceptor(RedditOAuthInterceptor(manager, tracker, Random(2), server.url("/")))
            .followRedirects(false)
            .build()

    private fun get(client: OkHttpClient, url: String) =
        client.newCall(Request.Builder().url(url).build()).execute().use { it.code to it.body.string() }

    @Test
    fun interceptorSignsRequestsAsTheApp() = runTest {
        server.enqueue(tokenResponse("tok"))
        server.enqueue(MockResponse.Builder().code(200).body("{}").build())
        val manager = manager()

        get(apiClient(manager), "https://www.reddit.com/r/pics/hot?after=t3_x")

        server.takeRequest() // token
        val api = server.takeRequest()
        assertEquals("/r/pics/hot.json?after=t3_x&raw_json=1", api.target)
        assertEquals("Bearer tok", api.headers["Authorization"])
        assertEquals("loid-1", api.headers["x-reddit-loid"])
        assertEquals("session-1", api.headers["x-reddit-session"])
        assertEquals(manager.identity().userAgent, api.headers["User-Agent"])
        assertEquals(manager.identity().deviceId, api.headers["X-Reddit-Device-Id"])
    }

    @Test
    fun interceptorRetries401WithANewToken() = runTest {
        server.enqueue(tokenResponse("old"))
        server.enqueue(MockResponse.Builder().code(401).build())
        server.enqueue(tokenResponse("new"))
        server.enqueue(MockResponse.Builder().code(200).body("ok").build())

        val (code, body) = get(apiClient(manager()), "https://www.reddit.com/r/pics/hot")

        assertEquals(200, code)
        assertEquals("ok", body)
        server.takeRequest()
        assertEquals("Bearer old", server.takeRequest().headers["Authorization"])
        server.takeRequest()
        assertEquals("Bearer new", server.takeRequest().headers["Authorization"])
    }

    @Test
    fun interceptorFollowsRedditRedirectsWithTheToken() = runTest {
        server.enqueue(tokenResponse("tok"))
        server.enqueue(
            MockResponse.Builder().code(301)
                .addHeader("Location", "https://www.reddit.com/r/Pics/hot.json?raw_json=1").build()
        )
        server.enqueue(MockResponse.Builder().code(200).body("moved").build())

        val (code, body) = get(apiClient(manager()), "https://www.reddit.com/r/pics/hot")

        assertEquals(200, code)
        assertEquals("moved", body)
        server.takeRequest()
        server.takeRequest()
        val redirected = server.takeRequest()
        assertEquals("/r/Pics/hot.json?raw_json=1", redirected.target)
        assertEquals("Bearer tok", redirected.headers["Authorization"])
    }

    @Test
    fun interceptorDoesNotFollowRedirectsOffReddit() = runTest {
        server.enqueue(tokenResponse("tok"))
        server.enqueue(
            MockResponse.Builder().code(302).addHeader("Location", "https://example.com/x").build()
        )

        val (code, _) = get(apiClient(manager()), "https://www.reddit.com/r/pics/hot")

        assertEquals(302, code)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun lowRateLimitRotatesTheToken() = runTest {
        server.enqueue(tokenResponse("first"))
        server.enqueue(
            MockResponse.Builder().code(200).body("{}")
                .addHeader("x-ratelimit-remaining", "3.0")
                .addHeader("x-ratelimit-used", "97")
                .addHeader("x-ratelimit-reset", "120")
                .build()
        )
        server.enqueue(tokenResponse("second"))
        server.enqueue(MockResponse.Builder().code(200).body("{}").build())
        val tracker = RateLimitTracker { now }
        val client = apiClient(manager(), tracker)

        get(client, "https://www.reddit.com/r/a/hot")
        assertNotNull(tracker.state)
        assertEquals(3.0, tracker.state!!.remaining, 0.0)
        assertEquals(120, tracker.state!!.resetSeconds)

        get(client, "https://www.reddit.com/r/b/hot")
        server.takeRequest()
        server.takeRequest()
        server.takeRequest()
        assertEquals("Bearer second", server.takeRequest().headers["Authorization"])
    }

    // endregion

    @Test
    fun appVersionsAssetParses() {
        val versions = javaClass.classLoader!!
            .getResourceAsStream("assets/${RedditAppVersions.ASSET}")
            ?.let(RedditAppVersions::parse)
            ?: RedditAppVersions.parse(
                java.io.File("src/main/assets/${RedditAppVersions.ASSET}").inputStream()
            )
        assertTrue(versions.size > 10)
        assertTrue(versions.all { it.startsWith("Version ") })
    }

    @Test
    fun appVersionsFallBackOnGarbage() {
        assertEquals(1, RedditAppVersions.parse("nope".byteInputStream()).size)
    }
}
