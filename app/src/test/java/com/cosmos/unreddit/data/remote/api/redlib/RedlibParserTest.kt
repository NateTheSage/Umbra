package com.cosmos.unreddit.data.remote.api.redlib

import com.cosmos.unreddit.data.model.MediaType
import com.cosmos.unreddit.data.remote.api.reddit.model.AboutChild
import com.cosmos.unreddit.data.remote.api.reddit.model.CommentChild
import com.cosmos.unreddit.data.remote.api.reddit.model.MoreChild
import com.cosmos.unreddit.data.remote.api.reddit.model.PostChild
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import retrofit2.HttpException

class RedlibParserTest {

    private val instance = "https://redlib.example.org/".toHttpUrl()
    private val parser = RedlibParser(instance)

    private fun page(name: String) = Jsoup.parse(
        javaClass.classLoader!!.getResource("redlib/$name")!!.readText(),
        instance.toString()
    )

    // region Listing

    private val posts by lazy {
        parser.listing(page("subreddit.html")).data.children.map { (it as PostChild).data }
    }

    @Test
    fun listingHasAllPostsAndNextPage() {
        val listing = parser.listing(page("subreddit.html"))
        assertEquals(5, listing.data.children.size)
        assertEquals("t3_1abc005", listing.data.after)
    }

    @Test
    fun textPost() {
        val post = posts[0]
        assertEquals("t3_1abc001", post.name)
        assertEquals("AskReddit", post.subreddit)
        assertEquals("r/AskReddit", post.prefixedSubreddit)
        assertEquals("Rules reminder & FAQ", post.title)
        assertEquals("Mod Post", post.flair)
        assertEquals("AskRedditMod", post.author)
        assertEquals("moderator", post.distinguished)
        assertEquals("/r/AskReddit/comments/1abc001/rules_reminder/", post.permalink)
        assertEquals(1234, post.score)
        assertEquals(56, post.commentsNumber)
        assertEquals(1_796_117_400L, post.created) // Dec 01 2026, 09:30:00 UTC
        assertTrue(post.isStickied)
        assertTrue(post.isSelf)
        assertEquals(MediaType.NO_MEDIA, post.mediaType)
        assertTrue(post.selfTextHtml!!.contains("""href="/r/AskReddit/wiki/rules""""))
    }

    @Test
    fun imagePostPointsAtRedditCdn() {
        val post = posts[1]
        assertEquals("https://i.redd.it/abcd1234.jpeg", post.url)
        assertEquals("i.redd.it", post.domain)
        assertEquals(MediaType.IMAGE, post.mediaType)
        assertEquals(1080, post.mediaPreview!!.images[0].imageSource.width)
        assertTrue(post.isOver18)
        assertEquals(2345, post.commentsNumber)
        assertNull(post.selfTextHtml)
    }

    @Test
    fun redditVideoBecomesAVRedditPost() {
        val post = posts[2]
        assertEquals("https://v.redd.it/vid12345", post.url)
        assertEquals("v.redd.it", post.domain)
        assertTrue(post.isVideo)
        assertEquals(MediaType.REDDIT_VIDEO, post.mediaType)
        assertEquals("https://v.redd.it/vid12345/DASH_720.mp4", post.mediaUrl)
        assertTrue(post.isSpoiler)
        assertEquals(1, post.commentsNumber)
        assertTrue(post.thumbnail!!.startsWith("https://preview.redd.it/vidposter.jpeg"))
    }

    @Test
    fun linkPostKeepsOutboundUrl() {
        val post = posts[3]
        assertEquals("https://example.com/article?id=7", post.url)
        assertEquals("example.com", post.domain)
        assertEquals(MediaType.LINK, post.mediaType)
        assertEquals("https://b.thumbs.redditmedia.com/thumbabc.jpg", post.thumbnail)
    }

    @Test
    fun galleryInListIsMarkedAsGallery() {
        val post = posts[4]
        assertEquals(true, post.isRedditGallery)
        assertEquals(MediaType.REDDIT_GALLERY, post.mediaType)
        assertEquals("https://a.thumbs.redditmedia.com/galthumb.jpg", post.previewUrl)
    }

    // endregion

    // region Post page

    @Test
    fun postPageHasGalleryAndRatio() {
        val (postListing, _) = parser.postPage(page("post.html"))
        val post = (postListing.data.children.single() as PostChild).data
        assertEquals("t3_1abc005", post.name)
        assertEquals("My trip", post.title)
        assertEquals("Travel", post.flair)
        assertEquals("Traveller", post.authorFlair)
        assertEquals(0.93, post.ratio!!, 0.0001)
        assertEquals(10, post.commentsNumber)
        assertEquals(MediaType.REDDIT_GALLERY, post.mediaType)
        assertEquals(
            listOf(
                "https://preview.redd.it/gal1.jpg?width=1080&format=pjpg&s=111",
                "https://i.redd.it/gal2.png"
            ),
            post.gallery.map { it.url }
        )
        assertTrue(post.selfTextHtml!!.contains("https://example.org/trip"))
    }

    @Test
    fun commentTreeIsNested() {
        val (_, comments) = parser.postPage(page("post.html"))
        val top = comments.data.children
        assertEquals(3, top.size)

        val first = (top[0] as CommentChild).data
        assertEquals("t1_c0001", first.name)
        assertEquals("first_commenter", first.author)
        assertEquals("Local", first.flair)
        assertEquals(250, first.score)
        assertEquals(0, first.depth)
        assertEquals("t3_1abc005", first.linkId)
        assertTrue(first.edited > 0)
        assertTrue(first.bodyHtml.contains("<strong>this</strong>"))
        assertEquals("/r/AskReddit/comments/1abc005/my_trip/c0001/", first.permalink)

        val reply = (first.replies!!.data.children.single() as CommentChild).data
        assertEquals("gallery_poster", reply.author)
        assertTrue(reply.isSubmitter)
        assertEquals(1, reply.depth)
        assertEquals(-1L, reply.edited)

        val more = (reply.replies!!.data.children.single() as MoreChild).data
        assertEquals(4, more.count)
        assertEquals(2, more.depth)
        assertEquals("t1_c0002", more.parentId)
        assertEquals(listOf("redlib:c0002:2"), more.children)
    }

    @Test
    fun deletedAndModeratorComments() {
        val (_, comments) = parser.postPage(page("post.html"))
        val deleted = (comments.data.children[1] as CommentChild).data
        assertEquals("[deleted]", deleted.author)
        assertEquals(-3, deleted.score)

        val mod = (comments.data.children[2] as CommentChild).data
        assertEquals("moderator", mod.distinguished)
        assertTrue(mod.bodyHtml.contains("https://i.redd.it/inline.jpg"))
    }

    @Test
    fun moreRepliesAreFlattenedWithDepths() {
        val result = parser.moreReplies(page("thread_continuation.html"), "c0002", 2)
        val things = result.json.data.things.map { (it as CommentChild).data }
        assertEquals(listOf("c0005", "c0006", "c0007"), things.map { it.id })
        assertEquals(listOf(2, 3, 2), things.map { it.depth })
        assertTrue(things.all { it.replies == null })
        assertEquals("t3_1abc005", things[0].linkId)
    }

    @Test
    fun moreTokenRoundTrip() {
        assertEquals("c0002" to 2, RedlibParser.parseMoreToken(RedlibParser.moreToken("c0002", 2)))
        assertNull(RedlibParser.parseMoreToken("abc,def"))
        assertNull(RedlibParser.parseMoreToken("redlib::2"))
    }

    // endregion

    // region Subreddit, user, search

    @Test
    fun subredditAboutFromSidebar() {
        val about = parser.subredditAbout(page("subreddit.html"), "askreddit").data
        assertEquals("AskReddit", about.displayName)
        assertEquals("Ask Reddit...", about.title)
        assertEquals(60_424_673, about.subscribers)
        assertEquals(12_345, about.activeUserCount)
        assertEquals("https://styles.redditmedia.com/5x9mzx9o1fsc1.png", about.iconImg)
        assertEquals(true, about.wikiEnabled)
        assertTrue(about.descriptionHtml!!.contains("Ask a question"))
        assertTrue(about.publicDescriptionHtml!!.contains("thought-provoking"))
    }

    @Test
    fun userPage() {
        val user = parser.userAbout(page("user.html"), "gallery_poster").data
        assertEquals("gallery_poster", user.name)
        assertEquals(15432, user.totalKarma)
        assertEquals(1_551_744_000L, user.created) // Mar 05 '19
        assertEquals("https://styles.redditmedia.com/avatar_default_3.png", user.iconImg)

        val listing = parser.listing(page("user.html"))
        assertEquals("t1_c0002", listing.data.after)
        assertTrue(listing.data.children[0] is PostChild)
        val comment = (listing.data.children[1] as CommentChild).data
        assertEquals("c0002", comment.id)
        assertEquals("t3_1abc005", comment.linkId)
        assertEquals("My trip", comment.linkTitle)
        assertEquals("r/AskReddit", comment.subreddit)
        assertEquals(120, comment.score)
        assertEquals("/r/AskReddit/comments/1abc005/my_trip/", comment.linkPermalink)
        // Redlib nests a <div> in a <p> here; the body must survive the parser closing the <p>.
        assertTrue(comment.bodyHtml, comment.bodyHtml.contains("The Alps."))
    }

    @Test
    fun searchResults() {
        val listing = parser.listing(page("search.html"))
        val post = (listing.data.children.single() as PostChild).data
        assertEquals("Android 17 released", post.title)
        assertEquals("https://blog.example.com/android-17", post.url)
        assertEquals("t3_1xyz001", listing.data.after)

        val subreddits = parser.subredditResults(page("search_subreddits.html")).data.children
        val names = subreddits.map { (it as AboutChild).data.displayName }
        assertEquals(listOf("Android", "androiddev"), names)
        assertEquals(4_012_345, (subreddits[0] as AboutChild).data.subscribers)
    }

    // endregion

    // region Errors and impostor pages

    private fun expectHttp(page: String, code: Int, reason: String?) {
        try {
            parser.listing(page(page))
            fail("Expected HTTP $code")
        } catch (e: HttpException) {
            assertEquals(code, e.code())
            val body = e.response()!!.errorBody()!!.string()
            if (reason != null) assertTrue(body, body.contains("\"$reason\""))
        }
    }

    @Test
    fun contentErrorsLookLikeReddits() {
        expectHttp("error_private.html", 403, "private")
        expectHttp("error_banned.html", 403, "banned")
        expectHttp("error_notfound.html", 404, null)
    }

    @Test
    fun instanceTroubleIsAnInstanceError() {
        for (name in listOf("error_ratelimit.html", "anubis.html", "decoy.html")) {
            try {
                parser.listing(page(name))
                fail("$name should be rejected")
            } catch (e: RedlibInstanceException) {
                // Expected: try another instance.
            }
        }
    }

    // endregion

    @Test
    fun numberAndDateParsing() {
        assertEquals(15432, RedlibParser.parseCount("15432"))
        assertEquals(12_300, RedlibParser.parseCount("12.3k"))
        assertEquals(1_200_000, RedlibParser.parseCount("1.2m"))
        assertNull(RedlibParser.parseCount("lots"))
        assertEquals(1_797_542_592L, RedlibParser.parseTimestamp("Dec 17 2026, 21:23:12 UTC"))
        assertNull(RedlibParser.parseTimestamp("yesterday"))
        assertFalse(RedlibParser.parseShortDate("Mar 05 '19") == null)
    }
}
