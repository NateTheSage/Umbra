package com.cosmos.unreddit.util

import android.app.Application
import com.cosmos.unreddit.data.model.MediaType
import com.cosmos.unreddit.data.remote.api.streamable.model.Files
import com.cosmos.unreddit.data.remote.api.streamable.model.VideoFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Robolectric: link types use Android's MimeTypeMap. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class MediaLinksTest {

    @Test
    fun redditVideoPlaysFromItsHlsPlaylist() {
        assertEquals(
            "https://v.redd.it/abc123/HLSPlaylist.m3u8",
            LinkUtil.getRedditHlsPlaylist("https://v.redd.it/abc123/DASH_720.mp4?source=fallback")
        )
        assertEquals(
            "https://v.redd.it/abc123/HLSPlaylist.m3u8",
            LinkUtil.getRedditHlsPlaylist("https://v.redd.it/abc123")
        )
        assertNull(LinkUtil.getRedditHlsPlaylist("https://i.redd.it/abc.jpg"))
        assertNull(LinkUtil.getRedditHlsPlaylist("https://v.redd.it.example.com/abc/DASH_720.mp4"))
        assertTrue(LinkUtil.isHlsPlaylist("https://v.redd.it/abc/HLSPlaylist.m3u8?a=1"))
        assertFalse(LinkUtil.isHlsPlaylist("https://v.redd.it/abc/DASH_720.mp4"))
    }

    @Test
    fun linkTypes() {
        assertEquals(MediaType.STREAMABLE, LinkUtil.getLinkType("https://streamable.com/abc12"))
        assertEquals(MediaType.STREAMABLE, LinkUtil.getLinkType("https://www.streamable.com/abc12"))
        assertEquals(MediaType.REDDIT_LINK, LinkUtil.getLinkType("https://reddit.com/r/pics/comments/x/y/"))
        assertEquals(MediaType.REDDIT_LINK, LinkUtil.getLinkType("https://old.reddit.com/r/pics/"))
        assertEquals(MediaType.LINK, LinkUtil.getLinkType("https://notreddit.com/r/pics/"))
        assertEquals(MediaType.GFYCAT, LinkUtil.getLinkType("https://gfycat.com/happydog"))
        assertEquals(MediaType.REDGIFS, LinkUtil.getLinkType("https://www.redgifs.com/watch/happydog"))
        assertEquals(MediaType.IMGUR_ALBUM, LinkUtil.getLinkType("https://imgur.com/a/xyz"))
    }

    @Test
    fun mediaIdsAndArchive() {
        assertEquals("happydog", LinkUtil.getLastPathSegment("https://www.redgifs.com/watch/happydog"))
        assertEquals("happydog", LinkUtil.getLastPathSegment("https://www.redgifs.com/watch/happydog/"))
        assertEquals(
            "https://web.archive.org/web/2023/https://gfycat.com/happydog",
            LinkUtil.getArchiveLink("https://gfycat.com/happydog")
        )
    }

    @Test
    fun streamablePicksABestFileAndFixesSchemelessUrls() {
        assertEquals(
            "https://cdn.streamable.com/video/mp4/a.mp4",
            Files(VideoFile("//cdn.streamable.com/video/mp4/a.mp4", null, null)).bestUrl
        )
        assertEquals(
            "https://cdn.example/mobile.mp4",
            Files(null, VideoFile("https://cdn.example/mobile.mp4", 1, 2.0)).bestUrl
        )
        assertNull(Files(null, null).bestUrl)
    }
}
