package com.cosmos.unreddit.data.remote

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.cosmos.unreddit.data.remote.api.reddit.source.RedditNames
import com.cosmos.unreddit.data.remote.api.redlib.RedlibParser
import com.cosmos.unreddit.data.remote.api.reddit.model.PostChild
import com.cosmos.unreddit.util.CrashLogs
import com.cosmos.unreddit.util.FileUncaughtExceptionHandler
import com.cosmos.unreddit.util.LinkValidator
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.HttpException

/** Phase 4 quick fixes: S-02, S-08, S-09, S-10 and the HTTPS-only validator. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class HardeningTest {

    @Test
    fun httpIsUpgradedButOnionIsNot() {
        assertEquals("https://i.imgur.com/a.jpg", HttpsUpgrade.upgrade("http://i.imgur.com/a.jpg"))
        assertEquals("https://example.com:8080/x", HttpsUpgrade.upgrade("http://example.com:8080/x"))
        assertEquals("https://example.com/", HttpsUpgrade.upgrade("https://example.com/"))
        assertEquals("http://abc.onion/", HttpsUpgrade.upgrade("http://abc.onion/"))
        assertEquals("not a url", HttpsUpgrade.upgrade("not a url"))
    }

    @Test
    fun namesAndPathsAreChecked() {
        assertEquals("pics", RedditNames.subreddit("pics"))
        assertEquals("pics+aww", RedditNames.subreddit("pics+aww"))
        assertEquals("u_someone", RedditNames.subreddit("u_someone"))
        assertEquals("some-user_1", RedditNames.user("some-user_1"))
        assertEquals(
            "/r/pics/comments/abc123/a_title/?context=3",
            RedditNames.permalink("/r/pics/comments/abc123/a_title/?context=3")
        )

        listOf<() -> Unit>(
            { RedditNames.subreddit("../user/x") },
            { RedditNames.subreddit("pics/../../api") },
            { RedditNames.subreddit("pics?x=1") },
            { RedditNames.subreddit("") },
            { RedditNames.user("a/b") },
            { RedditNames.permalink("/r/pics/../../api/v1/me") },
            { RedditNames.permalink("/r/pics/%2e%2e/x") },
            { RedditNames.permalink("//evil.example/x") },
            { RedditNames.permalink("https://evil.example/x") },
            { RedditNames.moreChildren("a,b", "nope") }
        ).forEach { check ->
            try {
                check()
                fail("Should be refused")
            } catch (e: HttpException) {
                assertEquals(404, e.code())
            }
        }
    }

    @Test
    fun redlibMediaFromOtherServersIsDropped() {
        val instance = "https://redlib.example.org/".toHttpUrl()
        val html = javaClass.classLoader!!.getResource("redlib/subreddit.html")!!.readText()
            .replace("/img/abcd1234.jpeg", "https://tracker.example/pixel.jpeg")
            .replace("/thumb/b/thumbabc.jpg", "https://tracker.example/t.jpg")
            .replace("/style/5x9mzx9o1fsc1.png", "https://tracker.example/icon.png")
        val document = Jsoup.parse(html, instance.toString())
        val parser = RedlibParser(instance)

        val posts = parser.listing(document).data.children.map { (it as PostChild).data }
        val image = posts[1]
        assertFalse(image.url.contains("tracker"))
        assertNull(image.mediaPreview)
        assertNull(posts[3].thumbnail)
        // Outbound article links are links, not media: kept.
        assertEquals("https://example.com/article?id=7", posts[3].url)
        assertNull(parser.subredditAbout(document, "AskReddit").data.iconImg)
    }

    @Test
    fun crashLogsArePrivateRedactedAndCapped() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        CrashLogs.clear(context)
        repeat(FileUncaughtExceptionHandler.MAX_LOGS + 3) { index ->
            CrashLogs.write(context, IllegalStateException("boom $index Bearer secret$index"))
            Thread.sleep(1_050) // File names have one-second resolution.
        }
        val dir = java.io.File(context.filesDir, "crash")
        assertEquals(FileUncaughtExceptionHandler.MAX_LOGS, dir.listFiles()!!.size)
        val latest = CrashLogs.latest(context)!!.readText()
        assertTrue(latest.contains("boom 7"))
        assertFalse(latest.contains("secret7"))
        assertTrue(dir.absolutePath.startsWith(context.filesDir.absolutePath))
    }

    @Test
    fun crashHandlerChainsToThePreviousOne() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        var passedOn: Throwable? = null
        val handler = FileUncaughtExceptionHandler(context) { _, e -> passedOn = e }
        val crash = RuntimeException("x")
        handler.uncaughtException(Thread.currentThread(), crash)
        assertNotNull(passedOn)
    }

    @Test
    fun privacyEnhancerInstancesMustBeHttps() {
        assertTrue(LinkValidator("libredd.it").isValid)
        assertTrue(LinkValidator("https://libredd.it").isValid)
        assertFalse(LinkValidator("http://libredd.it").isValid)
    }
}
