package com.cosmos.unreddit.data.remote.api.redlib

import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class RedlibUrlsAndInstancesTest {

    private val instance = "https://redlib.example.org/".toHttpUrl()

    @Test
    fun mediaGoesBackToReddit() {
        val cases = mapOf(
            "/img/abc.jpeg" to "https://i.redd.it/abc.jpeg",
            "/preview/pre/abc.jpg?width=640&s=x" to "https://preview.redd.it/abc.jpg?width=640&s=x",
            "/preview/external-pre/abc.png?s=1" to "https://external-preview.redd.it/abc.png?s=1",
            "/vid/xyz/720.mp4" to "https://v.redd.it/xyz/DASH_720.mp4",
            "/hls/xyz/HLSPlaylist.m3u8?a=1" to "https://v.redd.it/xyz/HLSPlaylist.m3u8?a=1",
            "/thumb/a/t.jpg" to "https://a.thumbs.redditmedia.com/t.jpg",
            "/emoji/123/smile" to "https://emoji.redditmedia.com/123/smile",
            "/style/icon.png" to "https://styles.redditmedia.com/icon.png",
            "/static/x.png" to "https://www.redditstatic.com/x.png",
            "https://redlib.example.org/img/abs.png" to "https://i.redd.it/abs.png",
            "/r/pics/comments/abc/t/" to "/r/pics/comments/abc/t/",
            "https://example.com/page" to "https://example.com/page"
        )
        cases.forEach { (from, to) -> assertEquals(from, to, RedlibUrls.toReddit(from, instance)) }
    }

    @Test
    fun instanceAddressesAreNormalised() {
        assertEquals("https://redlib.example.org/", RedlibInstances.normalize("redlib.example.org").toString())
        assertEquals("https://redlib.example.org/", RedlibInstances.normalize(" https://redlib.example.org/r/pics?x=1 ").toString())
        assertNull(RedlibInstances.normalize("http://redlib.example.org"))
        assertEquals("http://abc.onion/", RedlibInstances.normalize("http://abc.onion").toString())
        assertEquals("http://192.168.1.5:8080/", RedlibInstances.normalize("http://192.168.1.5:8080").toString())
        assertNull(RedlibInstances.normalize("not a url at all"))
        assertEquals(
            listOf("https://a.example/", "https://b.example/"),
            RedlibInstances.parseList("a.example\n\nb.example\na.example").map { it.toString() }
        )
    }

    @Test
    fun noConfiguredInstanceMeansNoCandidates() = runTest {
        val instances = RedlibInstances({ flowOf("") })
        assertFalse(instances.isConfigured())
        assertTrue(instances.candidates().isEmpty())
    }

    @Test
    fun workingInstanceGoesFirstAndFailingOneBacksOff() = runTest {
        var now = 0L
        val instances = RedlibInstances({ flowOf("a.example\nb.example") }, { now })
        val a = "https://a.example/".toHttpUrl()
        val b = "https://b.example/".toHttpUrl()

        assertEquals(listOf(a, b), instances.candidates())
        instances.recordSuccess(b)
        assertEquals(listOf(b, a), instances.candidates())

        instances.recordFailure(b)
        assertEquals(listOf(a), instances.candidates())
        now += 61_000
        assertEquals(listOf(a, b), instances.candidates())

        // If every instance is backing off, try them anyway.
        instances.recordFailure(a)
        instances.recordFailure(b)
        assertEquals(2, instances.candidates().size)
    }

    @Test
    fun bundledListParses() {
        val list = File("src/main/assets/${RedlibInstances.ASSET}").inputStream()
            .use(RedlibInstances::parseBundled)
        assertTrue(list.isNotEmpty())
        assertTrue(list.all { it.url.startsWith("https://") })
    }
}
