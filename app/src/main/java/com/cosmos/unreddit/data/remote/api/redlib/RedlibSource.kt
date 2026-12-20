package com.cosmos.unreddit.data.remote.api.redlib

import com.cosmos.unreddit.data.model.Sort
import com.cosmos.unreddit.data.model.TimeSorting
import com.cosmos.unreddit.data.remote.api.reddit.model.Child
import com.cosmos.unreddit.data.remote.api.reddit.model.CommentChild
import com.cosmos.unreddit.data.remote.api.reddit.model.CommentData
import com.cosmos.unreddit.data.remote.api.reddit.model.Listing
import com.cosmos.unreddit.data.remote.api.reddit.model.ListingData
import com.cosmos.unreddit.data.remote.api.reddit.model.MoreChildren
import com.cosmos.unreddit.data.remote.api.reddit.oauth.await
import com.cosmos.unreddit.data.remote.api.reddit.source.BaseRedditSource
import com.cosmos.unreddit.data.remote.api.reddit.source.NoRedlibInstanceException
import com.cosmos.unreddit.data.remote.api.reddit.source.UnsupportedBySourceException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import retrofit2.HttpException
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException

/**
 * Reddit content through a Redlib instance, scraped from its HTML (Redlib has no JSON
 * API). Page requests never reach Reddit from the phone, so this keeps working when
 * Reddit rate-limits or blocks the phone's own IP, e.g. on a VPN. Media links are turned
 * back into Reddit CDN links (see [RedlibUrls]), so images and videos do come from Reddit.
 *
 * Gaps compared with Reddit's API: no "load more comments" for top-level comments
 * (Redlib shows what Reddit returns at first), no user search, and approximate counts
 * on some pages.
 */
class RedlibSource(
    private val client: OkHttpClient,
    private val instances: RedlibInstances,
    private val ioDispatcher: CoroutineDispatcher
) : BaseRedditSource {

    /**
     * Fetches [path] (with [query]) from the best instance and parses it, moving to the
     * next instance when one fails as an instance (bot wall, decoy, outage, upstream rate
     * limit), up to [MAX_INSTANCES_PER_REQUEST].
     */
    private suspend fun <T> load(
        path: String,
        query: Map<String, String?> = emptyMap(),
        parse: RedlibParser.(Document) -> T
    ): T {
        val candidates = instances.candidates().take(MAX_INSTANCES_PER_REQUEST)
        if (candidates.isEmpty()) throw NoRedlibInstanceException()
        var lastFailure: Exception? = null

        for (instance in candidates) {
            try {
                val document = fetch(instance, path, query)
                val result = withContext(ioDispatcher) { RedlibParser(instance).parse(document) }
                instances.recordSuccess(instance)
                return result
            } catch (e: CancellationException) {
                throw e
            } catch (e: HttpException) {
                // The content itself (not found, private, banned): every instance would agree.
                instances.recordSuccess(instance)
                throw e
            } catch (e: IOException) {
                instances.recordFailure(instance)
                lastFailure = e
            } catch (e: RuntimeException) {
                // Markup we can't read: a different Redlib version, or not Redlib at all.
                instances.recordFailure(instance)
                lastFailure = RedlibInstanceException("Unreadable page from ${instance.host}: $e")
            }
        }
        throw lastFailure as? IOException
            ?: RedlibInstanceException(lastFailure?.toString() ?: "No Redlib instance available")
    }

    private suspend fun fetch(instance: HttpUrl, path: String, query: Map<String, String?>): Document {
        val url = instance.newBuilder()
            .encodedPath(path)
            .apply { query.forEach { (key, value) -> if (value != null) addQueryParameter(key, value) } }
            .build()

        val request = Request.Builder()
            .url(url)
            .header("Cookie", PREFERENCE_COOKIES)
            .build()

        client.newCall(request).await().use { response ->
            val body = response.body.string()
            // Redlib answers errors with HTTP 404 and an error page; the parser reads it.
            // Anything else that isn't a success is about the instance.
            if (!response.isSuccessful && response.code != 404) {
                throw RedlibInstanceException("HTTP ${response.code} from ${instance.host}")
            }
            return withContext(ioDispatcher) { Jsoup.parse(body, url.toString()) }
        }
    }

    //region BaseRedditSource

    override suspend fun getSubreddit(
        subreddit: String,
        sort: Sort,
        timeSorting: TimeSorting?,
        after: String?
    ): Listing = load("/r/$subreddit/${sort.type}", mapOf("t" to timeSorting?.type, "after" to after)) {
        listing(it)
    }

    override suspend fun getSubredditInfo(subreddit: String): Child =
        load("/r/$subreddit") { subredditAbout(it, subreddit) }

    override suspend fun searchInSubreddit(
        subreddit: String,
        query: String,
        sort: Sort?,
        timeSorting: TimeSorting?,
        after: String?
    ): Listing = load(
        "/r/$subreddit/search",
        mapOf(
            "q" to query,
            "restrict_sr" to "on",
            "sort" to sort?.type,
            "t" to timeSorting?.type,
            "after" to after
        )
    ) { listing(it) }

    override suspend fun getPost(permalink: String, limit: Int?, sort: Sort): List<Listing> =
        load(permalink.substringBefore('?'), mapOf("sort" to sort.type)) { postPage(it) }

    override suspend fun getMoreChildren(children: String, linkId: String): MoreChildren {
        // Only stubs made by this source can be expanded: Redlib has no endpoint that
        // takes comment IDs.
        val (parentId, depth) = RedlibParser.parseMoreToken(children)
            ?: throw UnsupportedBySourceException("Redlib can't load comments by ID")
        val postId = linkId.removePrefix("t3_")
        return load("/comments/$postId/_/$parentId") { moreReplies(it, parentId, depth) }
    }

    override suspend fun getUserInfo(user: String): Child =
        load("/user/$user") { userAbout(it, user) }

    override suspend fun getUserPosts(
        user: String,
        sort: Sort,
        timeSorting: TimeSorting?,
        after: String?
    ): Listing = load(
        "/user/$user/submitted",
        mapOf("sort" to sort.type, "t" to timeSorting?.type, "after" to after)
    ) { listing(it) }

    override suspend fun getUserComments(
        user: String,
        sort: Sort,
        timeSorting: TimeSorting?,
        after: String?
    ): Listing = load(
        "/user/$user/comments",
        mapOf("sort" to sort.type, "t" to timeSorting?.type, "after" to after)
    ) { withAuthor(listing(it), user) }

    override suspend fun searchPost(
        query: String,
        sort: Sort?,
        timeSorting: TimeSorting?,
        after: String?
    ): Listing = load(
        "/search",
        mapOf("q" to query, "sort" to sort?.type, "t" to timeSorting?.type, "after" to after)
    ) { listing(it) }

    override suspend fun searchUser(
        query: String,
        sort: Sort?,
        timeSorting: TimeSorting?,
        after: String?
    ): Listing = throw UnsupportedBySourceException("Redlib can't search users")

    override suspend fun searchSubreddit(
        query: String,
        sort: Sort?,
        timeSorting: TimeSorting?,
        after: String?
    ): Listing = load("/search", mapOf("q" to query, "type" to "sr_user")) { subredditResults(it) }

    //endregion

    /** Comments on a user page don't name their author; it's the page's user. */
    private fun withAuthor(listing: Listing, user: String): Listing {
        val children = listing.data.children.map { child ->
            if (child is CommentChild &&
                child.data.author == RedlibParser.USER_PAGE_AUTHOR
            ) {
                CommentChild(child.data.copyAuthor(user))
            } else {
                child
            }
        }
        return Listing(listing.kind, listing.data.run {
            ListingData(modhash, dist, children, after, before)
        })
    }

    private fun CommentData.copyAuthor(user: String) =
        CommentData(
            totalAwards, authorFlairRichText, linkId, replies, user, score, awardings, bodyHtml,
            edited, isSubmitter, stickied, scoreHidden, permalink, id, name, created,
            controversiality, flair, depth, distinguished, subreddit, linkTitle, linkPermalink,
            linkAuthor
        )

    companion object {
        private const val MAX_INSTANCES_PER_REQUEST = 3

        /**
         * Redlib reads its settings from cookies, so nothing is stored on the instance:
         * show NSFW posts (the app has its own NSFW setting), offer HLS video, no blurring,
         * plain links to Reddit.
         */
        private const val PREFERENCE_COOKIES = "show_nsfw=on; use_hls=on; hide_hls_notification=on; " +
            "autoplay_videos=off; blur_nsfw=off; blur_spoiler=off; " +
            "disable_visit_reddit_confirmation=on; hide_sidebar_and_summary=off"
    }
}
