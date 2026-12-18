package com.cosmos.unreddit.data.remote.api.reddit.oauth

import com.cosmos.unreddit.data.model.Sort
import com.cosmos.unreddit.data.model.TimeSorting
import com.cosmos.unreddit.data.remote.api.reddit.RedditApi
import com.cosmos.unreddit.data.remote.api.reddit.SortingConverterFactory
import com.cosmos.unreddit.data.remote.api.reddit.model.AboutChild
import com.cosmos.unreddit.data.remote.api.reddit.model.AboutUserChild
import com.cosmos.unreddit.data.remote.api.reddit.model.CommentChild
import com.cosmos.unreddit.data.remote.api.reddit.model.MoreChild
import com.cosmos.unreddit.data.remote.api.reddit.model.PostChild
import com.cosmos.unreddit.data.remote.api.reddit.model.PostData
import com.cosmos.unreddit.data.remote.api.reddit.source.RedditOAuthSource
import com.cosmos.unreddit.di.NetworkModule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.BeforeClass
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory

/**
 * Talks to the real Reddit API with an anonymous app token, through the same source
 * the app uses, one test per feature so the report shows exactly what works from the
 * network it runs on. Reddit treats data-center IPs more strictly than home and mobile
 * connections, so run it from the kind of network the app will be used on.
 *
 * Off by default; never runs in CI:
 *
 *     STEALTH_LIVE_TESTS=1 ./gradlew testDebugUnitTest --tests '*LiveRedditOAuthTest' --rerun
 */
class LiveRedditOAuthTest {

    companion object {
        private lateinit var source: RedditOAuthSource
        private lateinit var tracker: RateLimitTracker
        private lateinit var askReddit: List<PostData>

        @BeforeClass
        @JvmStatic
        fun setUp() {
            assumeTrue("Set STEALTH_LIVE_TESTS=1 to run", System.getenv("STEALTH_LIVE_TESTS") == "1")

            val versions = java.io.File("src/main/assets/${RedditAppVersions.ASSET}")
                .inputStream().use(RedditAppVersions::parse)
            val manager = RedditTokenManager(
                RedditTokenFetcher(OkHttpClient()), FakeAuthStore(), { versions }
            )
            tracker = RateLimitTracker()
            val client = OkHttpClient.Builder()
                .addInterceptor(RedditOAuthInterceptor(manager, tracker))
                .followRedirects(false)
                .followSslRedirects(false)
                .build()
            val moshi = NetworkModule.provideRedditMoshi()
            val api = Retrofit.Builder()
                .baseUrl("https://oauth.reddit.com/")
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .addConverterFactory(SortingConverterFactory())
                .client(client)
                .build()
                .create(RedditApi::class.java)
            source = RedditOAuthSource(api, moshi, Dispatchers.IO)

            askReddit = runBlocking { source.getSubreddit("AskReddit", Sort.HOT, null) }
                .data.children.filterIsInstance<PostChild>().map { it.data }
        }

        private fun log(message: String) = println("[live] $message")
    }

    @Test
    fun subredditFeedAndPaging() = runBlocking {
        assertTrue(askReddit.size >= 10)
        val page2 = source.getSubreddit("AskReddit", Sort.HOT, null, askReddit.last().name)
        val top = source.getSubreddit("pics", Sort.TOP, TimeSorting.WEEK)
        log("feed: ${askReddit.size} posts, page 2: ${page2.data.children.size}, top/week: ${top.data.children.size}")
        assertTrue(page2.data.children.isNotEmpty())
        assertTrue(top.data.children.isNotEmpty())
    }

    @Test
    fun subredditInfo() = runBlocking {
        val about = source.getSubredditInfo("AskReddit") as AboutChild
        log("about: ${about.data.displayName}, ${about.data.subscribers} subscribers")
        assertEquals("AskReddit", about.data.displayName)
    }

    @Test
    fun postWithCommentsAndMore() = runBlocking {
        val post = askReddit.maxBy { it.commentsNumber }
        val thread = source.getPost(post.permalink, sort = Sort.BEST)
        val comments = thread[1].data.children
        log("thread: ${comments.count { it is CommentChild }} comments, ${comments.count { it is MoreChild }} 'more' stubs")
        assertEquals(post.name, (thread[0].data.children.first() as PostChild).data.name)
        assertTrue(comments.any { it is CommentChild })

        val more = comments.filterIsInstance<MoreChild>().firstOrNull { it.data.children.isNotEmpty() }
        if (more != null) {
            val loaded = source.getMoreChildren(more.data.children.take(20).joinToString(","), post.name)
            log("morechildren: ${loaded.json.data.things.size} items")
            assertTrue(loaded.json.data.things.isNotEmpty())
        }
    }

    @Test
    fun userPage() = runBlocking {
        val author = askReddit.map { it.author }.first { it != "[deleted]" && it != "AutoModerator" }
        val user = source.getUserInfo(author) as AboutUserChild
        val posts = source.getUserPosts(author, Sort.NEW, null)
        val comments = source.getUserComments(author, Sort.NEW, null)
        log("user ${user.data.name}: ${posts.data.children.size} posts, ${comments.data.children.size} comments")
    }

    @Test
    fun searches() = runBlocking {
        val posts = source.searchPost("android", Sort.RELEVANCE, TimeSorting.ALL)
        val subs = source.searchSubreddit("android", null, null)
        val users = source.searchUser("android", null, null)
        val inSub = source.searchInSubreddit("Android", "pixel", Sort.RELEVANCE, TimeSorting.ALL)
        log("search: posts=${posts.data.children.size} subs=${subs.data.children.size} " +
            "users=${users.data.children.size} in-sub=${inSub.data.children.size}; rate limit ${tracker.state}")
        assertTrue(posts.data.children.isNotEmpty())
        assertTrue(subs.data.children.isNotEmpty())
    }
}
