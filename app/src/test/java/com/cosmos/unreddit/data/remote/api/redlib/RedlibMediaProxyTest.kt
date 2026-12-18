package com.cosmos.unreddit.data.remote.api.redlib

import com.cosmos.unreddit.data.model.preferences.DataPreferences.RedditSource
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.IOException

/** S-04: Reddit media through the user's Redlib instance. */
class RedlibMediaProxyTest {

    private lateinit var instance: MockWebServer

    @Before
    fun setUp() {
        instance = MockWebServer().apply { start() }
    }

    @After
    fun tearDown() {
        instance.close()
    }

    private fun proxy(setting: Boolean?, source: RedditSource, videos: Boolean? = setting) = RedlibMediaProxy(
        RedlibInstances({ flowOf(instance.url("/").toString()) }),
        { flowOf(setting) },
        { flowOf(videos) },
        { flowOf(source.value) }
    )

    @Test
    fun redditMediaMapsToInstanceRoutes() {
        val base = "https://redlib.example.org/".toHttpUrl()
        val cases = mapOf(
            "https://i.redd.it/abc.jpeg" to "https://redlib.example.org/img/abc.jpeg",
            "https://preview.redd.it/abc.jpg?width=640&s=x" to "https://redlib.example.org/preview/pre/abc.jpg?width=640&s=x",
            "https://external-preview.redd.it/e.png?s=1" to "https://redlib.example.org/preview/external-pre/e.png?s=1",
            "https://v.redd.it/vid1/DASH_720.mp4?source=fallback" to "https://redlib.example.org/vid/vid1/720.mp4?source=fallback",
            "https://v.redd.it/vid1/HLSPlaylist.m3u8" to "https://redlib.example.org/hls/vid1/HLSPlaylist.m3u8",
            "https://v.redd.it/vid1/HLS_540.m3u8" to "https://redlib.example.org/hls/vid1/HLS_540.m3u8",
            "https://b.thumbs.redditmedia.com/t.jpg" to "https://redlib.example.org/thumb/b/t.jpg",
            "https://styles.redditmedia.com/t5_x/styles/icon.png" to "https://redlib.example.org/style/t5_x/styles/icon.png"
        )
        cases.forEach { (from, to) ->
            assertEquals(from, to, RedlibUrls.toInstance(from.toHttpUrl(), base).toString())
            // And back: the two mappings are inverses for media.
            if (!from.contains("HLS_540") && !from.contains("source=")) {
                assertEquals(from, RedlibUrls.toReddit(to, base))
            }
        }
        assertNull(RedlibUrls.toInstance("https://example.com/a.jpg".toHttpUrl(), base))
        assertNull(RedlibUrls.toInstance("https://v.redd.it/".toHttpUrl(), base))
    }

    @Test
    fun onByDefaultOnlyInRedlibOnlyMode() = runTest {
        val image = RedlibMediaProxy.Kind.IMAGE
        assertTrue(proxy(null, RedditSource.REDLIB).isEnabled(image))
        assertFalse(proxy(null, RedditSource.AUTO).isEnabled(image))
        assertTrue(proxy(true, RedditSource.AUTO).isEnabled(image))
        assertFalse(proxy(false, RedditSource.REDLIB).isEnabled(image))
    }

    @Test
    fun imagesAndVideosAreSeparateSettings() = runTest {
        val proxy = proxy(setting = true, source = RedditSource.AUTO, videos = false)
        assertTrue(proxy.isEnabled(RedlibMediaProxy.Kind.IMAGE))
        assertFalse(proxy.isEnabled(RedlibMediaProxy.Kind.VIDEO))
    }

    @Test
    fun mediaKindIsRecognised() {
        fun kind(url: String) = RedlibMediaProxy.kindOf(url.toHttpUrl())
        val video = RedlibMediaProxy.Kind.VIDEO
        val image = RedlibMediaProxy.Kind.IMAGE
        assertEquals(video, kind("https://v.redd.it/abc/HLSPlaylist.m3u8"))
        assertEquals(video, kind("https://v.redd.it/abc/DASH_720.mp4"))
        assertEquals(video, kind("https://preview.redd.it/abc.gif?format=mp4&s=x"))
        assertEquals(video, kind("https://external-preview.redd.it/abc.mp4?s=x"))
        assertEquals(image, kind("https://preview.redd.it/abc.gif?width=640&s=x"))
        assertEquals(image, kind("https://i.redd.it/abc.jpeg"))
        assertEquals(image, kind("https://styles.redditmedia.com/t5_x/icon.png"))
    }

    @Test
    fun videoIsDirectWhenOnlyImagesAreProxied() = runTest {
        val proxy = proxy(setting = true, source = RedditSource.AUTO, videos = false)
        assertNull(proxy.instance(RedlibMediaProxy.Kind.VIDEO))
        assertEquals(instance.url("/"), proxy.instance(RedlibMediaProxy.Kind.IMAGE))
    }

    @Test
    fun requestsForRedditMediaGoToTheInstance() {
        instance.enqueue(MockResponse.Builder().code(200).body("jpeg-bytes").build())
        val client = OkHttpClient.Builder()
            .addInterceptor(proxy(true, RedditSource.AUTO).interceptor)
            .build()

        val body = client.newCall(Request.Builder().url("https://i.redd.it/abc.jpeg").build())
            .execute().use { it.body.string() }

        assertEquals("jpeg-bytes", body)
        assertEquals("/img/abc.jpeg", instance.takeRequest().target)
    }

    @Test
    fun otherHostsAreUntouched() {
        val other = MockWebServer().apply { start() }
        other.enqueue(MockResponse.Builder().code(200).body("ok").build())
        val client = OkHttpClient.Builder()
            .addInterceptor(proxy(true, RedditSource.AUTO).interceptor)
            .build()

        client.newCall(Request.Builder().url(other.url("/image.png")).build()).execute().close()

        assertEquals(1, other.requestCount)
        assertEquals(0, instance.requestCount)
        other.close()
    }

    @Test
    fun redditMediaRedlibCannotCarryIsRefusedNotLeaked() {
        val client = OkHttpClient.Builder()
            .addInterceptor(proxy(true, RedditSource.AUTO).interceptor)
            .build()
        try {
            client.newCall(Request.Builder().url("https://v.redd.it/").build()).execute()
            fail("Expected refusal")
        } catch (e: IOException) {
            assertTrue(e.message!!.contains("Redlib"))
        }
    }
}
