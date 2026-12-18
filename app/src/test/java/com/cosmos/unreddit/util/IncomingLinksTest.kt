package com.cosmos.unreddit.util

import com.cosmos.unreddit.util.IncomingLinks.Result.Browser
import com.cosmos.unreddit.util.IncomingLinks.Result.Open
import com.cosmos.unreddit.util.IncomingLinks.Result.Resolve
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IncomingLinksTest {

    private fun classify(link: String) = IncomingLinks.classify(link)

    @Test
    fun postsAndCommentsOpenInTheApp() {
        assertEquals(
            Open("https://www.reddit.com/r/pics/comments/abc123/a_title"),
            classify("https://old.reddit.com/r/pics/comments/abc123/a_title/?utm_source=share&utm_medium=web2x")
        )
        assertEquals(
            Open("https://www.reddit.com/r/pics/comments/abc123/a_title/def456"),
            classify("https://reddit.com/r/pics/comments/abc123/a_title/def456/")
        )
        assertEquals(Open("https://redd.it/abc123"), classify("https://redd.it/abc123"))
        assertEquals(Open("https://www.reddit.com/gallery/abc123"), classify("https://www.reddit.com/gallery/abc123"))
    }

    @Test
    fun subredditsAndUsersOpenInTheApp() {
        assertEquals(Open("https://www.reddit.com/r/pics"), classify("https://np.reddit.com/r/pics/"))
        assertEquals(Open("https://www.reddit.com/r/pics"), classify("https://www.reddit.com/r/pics/top/?t=week"))
        assertEquals(Open("https://www.reddit.com/user/someone"), classify("https://reddit.com/u/someone"))
        assertEquals(Open("https://www.reddit.com/user/someone"), classify("https://m.reddit.com/user/someone/comments/"))
    }

    @Test
    fun shareLinksAreResolved() {
        assertEquals(
            Resolve("https://www.reddit.com/r/pics/s/AbCdEf123"),
            classify("https://www.reddit.com/r/pics/s/AbCdEf123")
        )
        assertEquals(
            "https://www.reddit.com/r/pics/comments/abc123/a_title",
            IncomingLinks.fromRedirect(
                "https://www.reddit.com/r/pics/comments/abc123/a_title/?share_id=x&utm_source=share",
                "https://www.reddit.com/r/pics/s/AbCdEf123"
            )
        )
        assertEquals(
            "https://www.reddit.com/r/pics/comments/abc123/t",
            IncomingLinks.fromRedirect("/r/pics/comments/abc123/t/", "https://www.reddit.com/r/pics/s/x")
        )
        assertNull(IncomingLinks.fromRedirect("https://www.reddit.com/login/", "https://www.reddit.com/r/pics/s/x"))
        assertNull(IncomingLinks.fromRedirect(null, "https://www.reddit.com/r/pics/s/x"))
    }

    @Test
    fun pagesTheAppDoesNotShowGoToTheBrowser() {
        assertEquals(Browser("https://www.reddit.com/r/pics/wiki/index"), classify("https://www.reddit.com/r/pics/wiki/index"))
        assertEquals(Browser("https://www.reddit.com/message/compose"), classify("https://www.reddit.com/message/compose"))
        assertEquals(Browser("https://example.com/article"), classify("https://example.com/article?utm_source=x"))
        assertNull(classify("not a link"))
        assertNull(classify("https://redd.it/"))
    }

    @Test
    fun sharedTextYieldsItsFirstLink() {
        assertEquals(
            "https://www.reddit.com/r/pics/comments/abc/t/",
            IncomingLinks.fromSharedText("Look at this! https://www.reddit.com/r/pics/comments/abc/t/.")
        )
        assertEquals("https://redd.it/abc", IncomingLinks.fromSharedText("(https://redd.it/abc)"))
        assertNull(IncomingLinks.fromSharedText("no links here"))
    }
}
