package com.cosmos.unreddit.data.remote.api.reddit.source

import com.cosmos.unreddit.data.model.Sort
import com.cosmos.unreddit.data.model.TimeSorting
import com.cosmos.unreddit.data.model.preferences.DataPreferences.RedditSource as SourceChoice
import com.cosmos.unreddit.data.remote.api.reddit.model.Child
import com.cosmos.unreddit.data.remote.api.reddit.model.Listing
import com.cosmos.unreddit.data.remote.api.reddit.model.MoreChildren
import com.cosmos.unreddit.data.remote.api.redlib.RedlibParser
import com.cosmos.unreddit.data.remote.api.redlib.RedlibSource
import com.cosmos.unreddit.data.repository.PreferencesRepository
import com.squareup.moshi.JsonDataException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException

/**
 * Sends each request to the source the user picked. In [SourceChoice.AUTO] it tries
 * the sources in order (Reddit's app API, the user's Redlib instances, the legacy JSON
 * pages, old.reddit scraping) and moves on when one fails in a way another source might not
 * (blocked, rate-limited, token trouble, unreadable reply), so a Reddit-side change
 * degrades the app instead of breaking it. A source that failed is skipped for a
 * while, with a growing delay, unless no other source is left.
 *
 * Errors about the content itself (not found, private or banned subreddit) are passed
 * straight to the caller: another source would only say the same.
 */
@Singleton
class SourceRouter internal constructor(
    private val selectedSource: () -> Flow<Int>,
    private val oauthSource: BaseRedditSource,
    private val redlibSource: BaseRedditSource,
    private val legacySource: BaseRedditSource,
    private val scrapingSource: BaseRedditSource,
    private val clock: () -> Long
) : BaseRedditSource {

    @Inject
    constructor(
        preferencesRepository: PreferencesRepository,
        oauthSource: RedditOAuthSource,
        redlibSource: RedlibSource,
        legacySource: RedditSource,
        scrapingSource: RedditScrapingSource
    ) : this(
        { preferencesRepository.getRedditSource() },
        oauthSource,
        redlibSource,
        legacySource,
        scrapingSource,
        System::currentTimeMillis
    )

    private class Health {
        var failures = 0
        var retryAtMillis = 0L
    }

    private val health = mapOf(
        oauthSource to Health(),
        redlibSource to Health(),
        legacySource to Health(),
        scrapingSource to Health()
    )

    /**
     * @param scrapingSupported false for operations the old.reddit scraper doesn't
     * implement (it returns an empty result for those, which must not count as an answer).
     */
    private suspend fun <T> route(
        scrapingSupported: Boolean = true,
        request: suspend BaseRedditSource.() -> T
    ): T {
        val chain = chain(scrapingSupported)
        val now = clock()
        val ready = chain.filter { health.getValue(it).retryAtMillis <= now }
        val backingOff = chain - ready.toSet()

        var lastFailure: Throwable? = null
        var attempted = false
        suspend fun tryAll(sources: List<BaseRedditSource>): T? {
            for (source in sources) {
                try {
                    return source.request().also { recordSuccess(source) }
                } catch (e: UnsupportedBySourceException) {
                    // Not a failure: this source never does this. Try the next one.
                    if (lastFailure == null) lastFailure = e
                } catch (e: Throwable) {
                    if (!isSourceFailure(e)) throw e
                    attempted = true
                    recordFailure(source)
                    lastFailure = e
                }
            }
            return null
        }

        tryAll(ready)?.let { return it }
        // No ready source could even try: better a source that failed a moment ago than none.
        if (!attempted) tryAll(backingOff)?.let { return it }
        throw lastFailure ?: IOException("No source available")
    }

    private suspend fun chain(scrapingSupported: Boolean): List<BaseRedditSource> {
        return when (SourceChoice.fromValue(selectedSource().first())) {
            SourceChoice.AUTO -> listOfNotNull(
                oauthSource,
                redlibSource, // Skipped unless the user added an instance.
                legacySource,
                scrapingSource.takeIf { scrapingSupported }
            )
            SourceChoice.REDDIT_APP -> listOf(oauthSource)
            SourceChoice.REDLIB -> listOf(redlibSource)
            SourceChoice.REDDIT -> listOf(legacySource)
            // The scraper has no implementation for these; upstream used the JSON
            // source for them as well.
            SourceChoice.REDDIT_SCRAP -> listOf(if (scrapingSupported) scrapingSource else legacySource)
        }
    }

    private fun recordSuccess(source: BaseRedditSource) = synchronized(health) {
        health.getValue(source).apply {
            failures = 0
            retryAtMillis = 0
        }
    }

    private fun recordFailure(source: BaseRedditSource) = synchronized(health) {
        health.getValue(source).apply {
            failures++
            val delay = (BASE_BACKOFF_MILLIS shl (failures - 1).coerceAtMost(5))
                .coerceAtMost(MAX_BACKOFF_MILLIS)
            retryAtMillis = clock() + delay
        }
    }

    //region BaseRedditSource

    override suspend fun getSubreddit(
        subreddit: String,
        sort: Sort,
        timeSorting: TimeSorting?,
        after: String?
    ): Listing = route { getSubreddit(subreddit, sort, timeSorting, after) }

    override suspend fun getSubredditInfo(subreddit: String): Child =
        route { getSubredditInfo(subreddit) }

    override suspend fun searchInSubreddit(
        subreddit: String,
        query: String,
        sort: Sort?,
        timeSorting: TimeSorting?,
        after: String?
    ): Listing = route(scrapingSupported = false) {
        searchInSubreddit(subreddit, query, sort, timeSorting, after)
    }

    override suspend fun getPost(permalink: String, limit: Int?, sort: Sort): List<Listing> =
        route { getPost(permalink, limit, sort) }

    override suspend fun getMoreChildren(children: String, linkId: String): MoreChildren =
        if (children.startsWith(RedlibParser.MORE_PREFIX)) {
            // A "More replies" stub from a Redlib page: only Redlib can expand it.
            redlibSource.getMoreChildren(children, linkId)
        } else {
            route(scrapingSupported = false) { getMoreChildren(children, linkId) }
        }

    override suspend fun getUserInfo(user: String): Child = route { getUserInfo(user) }

    override suspend fun getUserPosts(
        user: String,
        sort: Sort,
        timeSorting: TimeSorting?,
        after: String?
    ): Listing = route { getUserPosts(user, sort, timeSorting, after) }

    override suspend fun getUserComments(
        user: String,
        sort: Sort,
        timeSorting: TimeSorting?,
        after: String?
    ): Listing = route { getUserComments(user, sort, timeSorting, after) }

    override suspend fun searchPost(
        query: String,
        sort: Sort?,
        timeSorting: TimeSorting?,
        after: String?
    ): Listing = route(scrapingSupported = false) { searchPost(query, sort, timeSorting, after) }

    override suspend fun searchUser(
        query: String,
        sort: Sort?,
        timeSorting: TimeSorting?,
        after: String?
    ): Listing = route(scrapingSupported = false) { searchUser(query, sort, timeSorting, after) }

    override suspend fun searchSubreddit(
        query: String,
        sort: Sort?,
        timeSorting: TimeSorting?,
        after: String?
    ): Listing = route { searchSubreddit(query, sort, timeSorting, after) }

    //endregion

    companion object {
        private const val BASE_BACKOFF_MILLIS = 30_000L
        private const val MAX_BACKOFF_MILLIS = 10 * 60_000L

        /** Reddit's reasons for refusing content to everyone, whatever the client. */
        private val CONTENT_REASONS = setOf("private", "banned", "quarantined", "gated")

        /** Whether another source might succeed where this one failed with [e]. */
        internal fun isSourceFailure(e: Throwable): Boolean = when (e) {
            is CancellationException -> false
            is HttpException -> when (e.code()) {
                403 -> !isContentRestriction(e)
                401, 429, in 300..399, in 500..599 -> true
                else -> false // 404 and other client errors: the content, not the source.
            }
            // Includes failed token requests and HTML block pages where JSON was expected.
            is IOException -> true
            is JsonDataException -> true
            else -> false
        }

        private fun isContentRestriction(e: HttpException): Boolean {
            val body = try {
                e.response()?.errorBody()?.string()
            } catch (io: IOException) {
                null
            } ?: return false
            val reason = Regex(""""reason"\s*:\s*"([a-z_]+)"""").find(body)?.groupValues?.get(1)
            return reason in CONTENT_REASONS
        }
    }
}
