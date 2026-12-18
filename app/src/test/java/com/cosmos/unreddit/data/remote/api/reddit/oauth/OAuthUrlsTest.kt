package com.cosmos.unreddit.data.remote.api.reddit.oauth

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Test

class OAuthUrlsTest {

    private fun oauth(url: String) = OAuthUrls.toOAuthUrl(url.toHttpUrl()).toString()

    @Test
    fun listingMovesToApiHostWithJsonAndRawJson() {
        assertEquals(
            "https://oauth.reddit.com/r/pics/hot.json?geo_filter=GLOBAL&raw_json=1",
            oauth("https://www.reddit.com/r/pics/hot?geo_filter=GLOBAL")
        )
    }

    @Test
    fun rawJsonIsNotAddedTwice() {
        assertEquals(
            "https://oauth.reddit.com/r/pics/hot.json?raw_json=1",
            oauth("https://oauth.reddit.com/r/pics/hot.json?raw_json=1")
        )
    }

    @Test
    fun postPermalinkEncodesTheSlashBeforeComments() {
        val url = OAuthUrls.toOAuthUrl(
            "https://www.reddit.com/r/rust/comments/18t5968/some_title/?sort=new".toHttpUrl()
        )
        assertEquals("/r/rust%2Fcomments/18t5968/some_title/.json", url.encodedPath)
        assertEquals("new", url.queryParameter("sort"))
    }

    @Test
    fun commentPermalinkIsEncodedToo() {
        assertEquals(
            "/r/rust%2Fcomments/18t5968/_/kfbqlbc.json",
            OAuthUrls.commentsTransportPath("/r/rust/comments/18t5968/_/kfbqlbc.json")
        )
    }

    @Test
    fun shortCommentsRouteEncodesTheSlashAfterComments() {
        assertEquals(
            "/comments%2F18t5968.json",
            OAuthUrls.commentsTransportPath("/comments/18t5968.json")
        )
    }

    @Test
    fun otherRoutesAreLeftAlone() {
        listOf(
            "/r/popular/hot.json",
            "/r/rust/comments.json",
            "/r/rust/commentsXYZ/abc.json",
            "/r/rust/wiki/comments/abc.json",
            "/r//comments/abc.json",
            "/comments/.json",
            "/comments.json",
            "/user/example/comments.json",
            "/user/example/comments/abc.json",
            "/api/morechildren.json",
            "/r/x/comments/abc/slug/cid/extra.json"
        ).forEach { path ->
            assertEquals(path, OAuthUrls.commentsTransportPath(path))
        }
    }

    @Test
    fun logicalPathUndoesTheEncoding() {
        assertEquals(
            "/r/rust/comments/18t5968/t/.json",
            OAuthUrls.logicalPath("/r/rust%2Fcomments/18t5968/t/.json")
        )
        assertEquals("/comments/abc.json", OAuthUrls.logicalPath("/comments%2Fabc.json"))
    }

    @Test
    fun redditHostsAreRecognised() {
        assertEquals(true, OAuthUrls.isRedditHost("www.reddit.com"))
        assertEquals(true, OAuthUrls.isRedditHost("reddit.com"))
        assertEquals(false, OAuthUrls.isRedditHost("notreddit.com"))
        assertEquals(false, OAuthUrls.isRedditHost("reddit.com.evil.example"))
    }
}
