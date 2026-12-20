package com.cosmos.unreddit.data.remote.api.reddit.oauth

import com.cosmos.unreddit.data.remote.BrowserTls
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Asks oauth.reddit.com the same things over the usual and the browser-like handshake
 * and prints what each got. This runs on the JVM's TLS, not Android's, so it shows
 * whether the handshake matters from this network, not exactly what a phone sees.
 *
 *     UMBRA_LIVE_TESTS=1 ./gradlew testDebugUnitTest --tests '*LiveBrowserTlsTest' --rerun -i
 */
class LiveBrowserTlsTest {

    @Test
    fun compareHandshakes() {
        assumeTrue("Set UMBRA_LIVE_TESTS=1 to run", System.getenv("UMBRA_LIVE_TESTS") == "1")
        val versions = java.io.File("src/main/assets/${RedditAppVersions.ASSET}")
            .inputStream().use(RedditAppVersions::parse)
        val manager = RedditTokenManager(RedditTokenFetcher(OkHttpClient()), FakeAuthStore(), { versions })
        val usual = OkHttpClient.Builder()
            .addInterceptor(RedditOAuthInterceptor(manager, RateLimitTracker()))
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
        val browser = BrowserTls.apply(usual)

        val paths = listOf(
            "r/pics/hot?raw_json=1&limit=5",
            "subreddits/search?q=kotlin&raw_json=1",
            "users/search?q=spez&raw_json=1",
            "search?q=kotlin&raw_json=1",
            "r/AskReddit/comments%2F1"
        )
        for (path in paths) {
            val codes = listOf(usual, browser).map { client ->
                client.newCall(Request.Builder().url("https://oauth.reddit.com/$path").build())
                    .execute().use { it.code }
            }
            println("[live] usual=${codes[0]} browser=${codes[1]}  $path")
        }
    }
}
