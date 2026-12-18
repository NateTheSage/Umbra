package com.cosmos.unreddit.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** S-01: links from posts and comments must never reach Android unchecked. */
class LinkSafetyTest {

    @Test
    fun redditRelativeLinksBecomeAbsolute() {
        assertEquals(
            "https://www.reddit.com/message/compose/?to=/r/pics",
            LinkUtil.normalizeLink("/message/compose/?to=/r/pics")
        )
        assertEquals("https://www.reddit.com/wiki/index", LinkUtil.normalizeLink("/wiki/index"))
        assertEquals("https://www.reddit.com/user/someone", LinkUtil.normalizeLink("/user/someone"))
        assertEquals("https://example.com/x", LinkUtil.normalizeLink("//example.com/x"))
    }

    @Test
    fun inAppShortFormsAreKept() {
        assertEquals("/r/pics", LinkUtil.normalizeLink("/r/pics"))
        assertEquals("/u/someone", LinkUtil.normalizeLink("/u/someone"))
        assertEquals("/r/pics/comments/abc/t/", LinkUtil.normalizeLink(" /r/pics/comments/abc/t/ "))
    }

    @Test
    fun webAndMailLinksPass() {
        assertEquals("https://example.com/a?b=c", LinkUtil.normalizeLink("https://example.com/a?b=c"))
        assertEquals("http://example.com/", LinkUtil.normalizeLink("http://example.com/"))
        assertEquals("HTTPS://EXAMPLE.COM/", LinkUtil.normalizeLink("HTTPS://EXAMPLE.COM/"))
        assertEquals("mailto:mod@example.com", LinkUtil.normalizeLink("mailto:mod@example.com"))
        assertEquals("https://example.com/page", LinkUtil.normalizeLink("example.com/page"))
    }

    @Test
    fun everythingElseIsRefused() {
        listOf(
            "javascript:alert(1)",
            "JavaScript:alert(1)",
            "file:///sdcard/secret.txt",
            "intent://scan/#Intent;scheme=zxing;end",
            "content://reddit/subreddit/pics",
            "market://details?id=x",
            "tel:123",
            "data:text/html,hi",
            "mailto:",
            "",
            "   ",
            "not a link"
        ).forEach { assertNull(it, LinkUtil.normalizeLink(it)) }
    }
}

class TrackingParametersTest {

    @Test
    fun trackingParametersAreRemoved() {
        assertEquals(
            "https://www.reddit.com/r/pics/comments/abc/t/?context=3",
            LinkUtil.stripTracking(
                "https://www.reddit.com/r/pics/comments/abc/t/?utm_source=share&utm_medium=android_app" +
                    "&share_id=XyZ&context=3&rdt=12345"
            )
        )
        assertEquals(
            "https://example.com/article?id=7",
            LinkUtil.stripTracking("https://example.com/article?id=7&fbclid=abc&gclid=def&UTM_Campaign=x")
        )
        assertEquals("https://youtu.be/xyz", LinkUtil.stripTracking("https://youtu.be/xyz?si=tracker"))
    }

    @Test
    fun cleanLinksAreUntouched() {
        val link = "https://example.com/page?q=kotlin&page=2#top"
        assertEquals(link, LinkUtil.stripTracking(link))
        assertEquals("/r/pics", LinkUtil.stripTracking("/r/pics"))
    }
}
