package com.cosmos.unreddit.data.remote.api.reddit.source

import com.cosmos.unreddit.data.model.Sort
import com.cosmos.unreddit.data.model.TimeSorting
import com.cosmos.unreddit.data.model.preferences.DataPreferences.RedditSource as SourceChoice
import com.cosmos.unreddit.data.remote.api.reddit.model.Child
import com.cosmos.unreddit.data.remote.api.reddit.model.Listing
import com.cosmos.unreddit.data.remote.api.reddit.model.MoreChildren
import com.cosmos.unreddit.data.remote.api.reddit.model.PostChild
import com.cosmos.unreddit.data.remote.api.redlib.RedlibParser
import com.cosmos.unreddit.data.remote.api.redlib.RedlibSource
import com.cosmos.unreddit.data.repository.PreferencesRepository
import com.squareup.moshi.JsonDataException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import retrofit2.HttpException
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException

/**
 * Sends each request to the source the user picked. In [SourceChoice.AUTO] it tries
 * the sources in order (Reddit's app API, the user's Redlib instances, the legacy JSON
 * pages, old.reddit scraping, and if
 * turned on Reddit's app API over a browser-like handshake) and moves on when one fails in a way another source might not
 * (blocked, rate-limited, token trouble, unreadable reply), so a Reddit-side change
 * degrades the app instead of breaking it. A source that failed is skipped for a
 * while for that kind of request, with a growing delay, unless no other source is left.
 *
 * Errors about the content itself (not found, private or banned subreddit) are passed
 * straight to the caller: another source would only say the same.
 *
 * Provided by [com.cosmos.unreddit.di.SourcesModule], so tests can swap it for a fake.
 */
class SourceRouter internal constructor(
    private val preferences: () -> Flow<RoutingPreferences>,
    private val oauthSource: BaseRedditSource,
    private val browserSource: BaseRedditSource,
    private val redlibSource: BaseRedditSource,
    private val legacySource: BaseRedditSource,
    private val scrapingSource: BaseRedditSource,
    private val diagnostics: SourceDiagnostics,
    private val clock: () -> Long
) : BaseRedditSource {

    constructor(
        preferencesRepository: PreferencesRepository,
        oauthSource: RedditOAuthSource,
        browserSource: RedditOAuthBrowserSource,
        redlibSource: RedlibSource,
        legacySource: RedditSource,
        scrapingSource: RedditScrapingSource,
        diagnostics: SourceDiagnostics
    ) : this(
        { preferencesRepository.getRoutingPreferences() },
        oauthSource,
        browserSource,
        redlibSource,
        legacySource,
        scrapingSource,
        diagnostics,
        System::currentTimeMillis
    )

    /** What the router reads from Settings on every request. */
    data class RoutingPreferences(
        val source: Int,
        /** In Automatic, as a last resort, retry Reddit's app API over a browser-like handshake. */
        val browserInAuto: Boolean = false,
        /** In Automatic, fall back to the user's Redlib instances (if any were added). */
        val redlibInAuto: Boolean = true,
        /** In Automatic, fall back to the public www.reddit.com JSON pages. */
        val legacyInAuto: Boolean = true,
        /** In Automatic, fall back to old.reddit.com scraping. */
        val scraperInAuto: Boolean = true
    )

    private val kinds = mapOf(
        oauthSource to SourceKind.REDDIT_APP,
        browserSource to SourceKind.REDDIT_APP_BROWSER,
        redlibSource to SourceKind.REDLIB,
        legacySource to SourceKind.REDDIT_JSON,
        scrapingSource to SourceKind.SCRAPER
    )

    private class Health {
        var failures = 0
        var retryAtMillis = 0L
        var lastKind: SourceDiagnostics.FailureKind = SourceDiagnostics.FailureKind.OTHER
    }

    /** Per source and operation: Reddit may refuse posts while feeds still work. */
    private val health = HashMap<Pair<BaseRedditSource, String>, Health>()

    private fun health(source: BaseRedditSource, operation: String): Health =
        synchronized(health) { health.getOrPut(source to operation) { Health() } }

    /**
     * @param scrapingSupported false for operations the old.reddit scraper doesn't
     * implement (it returns an empty result for those, which must not count as an answer).
     */
    private suspend fun <T> route(
        operation: String,
        scrapingSupported: Boolean = true,
        request: suspend BaseRedditSource.() -> T
    ): T {
        val settings = preferences().first()
        val chain = chain(settings, scrapingSupported)
        val now = clock()
        val ready = chain.filter { health(it, operation).retryAtMillis <= now }
        val backingOff = chain - ready.toSet()

        var lastFailure: Throwable? = null
        var firstFailure: Pair<BaseRedditSource, Throwable>? = null
        var attempted = false
        val attempts = mutableListOf<AllSourcesFailedException.Attempt>()
        suspend fun tryAll(sources: List<BaseRedditSource>): T? {
            for (source in sources) {
                val started = clock()
                fun log(outcome: SourceDiagnostics.Outcome, error: Throwable? = null, pausedUntil: Long? = null) =
                    diagnostics.record(kinds.getValue(source), operation, outcome, clock() - started, error, pausedUntil)
                try {
                    return source.request().also {
                        recordSuccess(source, operation)
                        log(SourceDiagnostics.Outcome.OK)
                        firstFailure?.let { (failed, error) ->
                            // Still Reddit, just another handshake: nothing to tell the user.
                            if (!(failed === oauthSource && source === browserSource)) {
                                diagnostics.reportFallback(kinds.getValue(failed), error, kinds.getValue(source))
                            }
                        }
                    }
                } catch (e: UnsupportedBySourceException) {
                    // Not a failure: this source never does this. Try the next one.
                    log(SourceDiagnostics.Outcome.UNSUPPORTED, e)
                    if (lastFailure == null) lastFailure = e
                    attempts += AllSourcesFailedException.Attempt(
                        kinds.getValue(source), null, skippedForNoInstance = e is NoRedlibInstanceException
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    if (!isSourceFailure(e)) {
                        log(SourceDiagnostics.Outcome.CONTENT_ERROR, e)
                        throw e
                    }
                    attempted = true
                    log(SourceDiagnostics.Outcome.FAILED, e, recordFailure(source, operation, e))
                    lastFailure = e
                    attempts += AllSourcesFailedException.Attempt(
                        kinds.getValue(source), SourceDiagnostics.failureKind(e)
                    )
                    if (firstFailure == null) firstFailure = source to e
                }
            }
            return null
        }

        tryAll(ready)?.let { return it }
        // No ready source could even try: better a source that failed a moment ago than none.
        if (!attempted) {
            tryAll(backingOff)?.let { return it }
        } else {
            // Paused sources weren't tried this time; report why they were paused.
            backingOff.forEach { source ->
                attempts += AllSourcesFailedException.Attempt(
                    kinds.getValue(source), synchronized(health) { health(source, operation).lastKind }
                )
            }
        }
        // Always the summary, even for one source: a 403 that got here is Reddit blocking
        // the app (content refusals were thrown above), and must not read as "private".
        val redlibTurnedOff = SourceChoice.fromValue(settings.source) == SourceChoice.AUTO && !settings.redlibInAuto
        throw AllSourcesFailedException(operation, attempts, lastFailure, redlibTurnedOff)
    }

    private fun chain(settings: RoutingPreferences, scrapingSupported: Boolean): List<BaseRedditSource> {
        return when (SourceChoice.fromValue(settings.source)) {
            SourceChoice.AUTO -> listOfNotNull(
                oauthSource,
                // Skipped too when no instance was added.
                redlibSource.takeIf { settings.redlibInAuto },
                legacySource.takeIf { settings.legacyInAuto },
                scrapingSource.takeIf { scrapingSupported && settings.scraperInAuto },
                // Last resort: it rarely gets further than the usual connection.
                browserSource.takeIf { settings.browserInAuto }
            )
            SourceChoice.REDDIT_APP -> listOf(oauthSource)
            SourceChoice.REDLIB -> listOf(redlibSource)
            SourceChoice.REDDIT -> listOf(legacySource)
            // The scraper has no implementation for these; upstream used the JSON
            // source for them as well.
            SourceChoice.REDDIT_SCRAP -> listOf(if (scrapingSupported) scrapingSource else legacySource)
        }
    }

    private fun recordSuccess(source: BaseRedditSource, operation: String) = synchronized(health) {
        health(source, operation).apply {
            failures = 0
            retryAtMillis = 0
        }
    }

    /** Returns when the source may be tried again. */
    private fun recordFailure(source: BaseRedditSource, operation: String, error: Throwable): Long = synchronized(health) {
        health(source, operation).run {
            failures++
            lastKind = SourceDiagnostics.failureKind(error)
            val delay = (BASE_BACKOFF_MILLIS shl (failures - 1).coerceAtMost(5))
                .coerceAtMost(MAX_BACKOFF_MILLIS)
            retryAtMillis = clock() + delay
            retryAtMillis
        }
    }

    //region BaseRedditSource

    override suspend fun getSubreddit(
        subreddit: String,
        sort: Sort,
        timeSorting: TimeSorting?,
        after: String?
    ): Listing = route("subreddit") { getSubreddit(RedditNames.subreddit(subreddit), sort, timeSorting, after) }

    override suspend fun getSubredditInfo(subreddit: String): Child =
        route("subreddit info") { getSubredditInfo(RedditNames.subreddit(subreddit)) }

    override suspend fun searchInSubreddit(
        subreddit: String,
        query: String,
        sort: Sort?,
        timeSorting: TimeSorting?,
        after: String?
    ): Listing = route("search in subreddit", scrapingSupported = false) {
        searchInSubreddit(RedditNames.subreddit(subreddit), query, sort, timeSorting, after)
    }

    override suspend fun getPost(permalink: String, limit: Int?, sort: Sort): List<Listing> =
        route("post") { getPost(RedditNames.permalink(permalink), limit, sort).also(::requirePost) }

    override suspend fun getMoreChildren(children: String, linkId: String): MoreChildren {
        RedditNames.moreChildren(children, linkId)
        if (!children.startsWith(RedlibParser.MORE_PREFIX)) {
            return route("more comments", scrapingSupported = false) { getMoreChildren(children, linkId) }
        }

        // A "More replies" stub from a Redlib page: only Redlib can expand it.
        val started = clock()
        try {
            return redlibSource.getMoreChildren(children, linkId).also {
                diagnostics.record(SourceKind.REDLIB, "more comments", SourceDiagnostics.Outcome.OK, clock() - started)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            val outcome = if (isSourceFailure(e)) SourceDiagnostics.Outcome.FAILED else SourceDiagnostics.Outcome.CONTENT_ERROR
            diagnostics.record(SourceKind.REDLIB, "more comments", outcome, clock() - started, e)
            throw e
        }
    }

    override suspend fun getUserInfo(user: String): Child = route("user info") { getUserInfo(RedditNames.user(user)) }

    override suspend fun getUserPosts(
        user: String,
        sort: Sort,
        timeSorting: TimeSorting?,
        after: String?
    ): Listing = route("user posts") { getUserPosts(RedditNames.user(user), sort, timeSorting, after) }

    override suspend fun getUserComments(
        user: String,
        sort: Sort,
        timeSorting: TimeSorting?,
        after: String?
    ): Listing = route("user comments") { getUserComments(RedditNames.user(user), sort, timeSorting, after) }

    override suspend fun searchPost(
        query: String,
        sort: Sort?,
        timeSorting: TimeSorting?,
        after: String?
    ): Listing = route("search posts", scrapingSupported = false) { searchPost(query, sort, timeSorting, after) }

    override suspend fun searchUser(
        query: String,
        sort: Sort?,
        timeSorting: TimeSorting?,
        after: String?
    ): Listing = route("search users", scrapingSupported = false) { searchUser(query, sort, timeSorting, after) }

    override suspend fun searchSubreddit(
        query: String,
        sort: Sort?,
        timeSorting: TimeSorting?,
        after: String?
    ): Listing = route("search subreddits") { searchSubreddit(query, sort, timeSorting, after) }

    //endregion

    companion object {
        private const val BASE_BACKOFF_MILLIS = 30_000L
        private const val MAX_BACKOFF_MILLIS = 10 * 60_000L

        /** Reddit's reasons for refusing content to everyone, whatever the client. */
        private val CONTENT_REASONS = setOf("private", "banned", "quarantined", "gated")

        /**
         * A reply with no post in it is the source failing (e.g. old.reddit serving a block
         * page the scraper reads as empty), not an answer: try the next source.
         */
        internal fun requirePost(listings: List<Listing>) {
            val post = listings.firstOrNull()?.data?.children?.firstOrNull()
            if (post !is PostChild || listings.size < 2) {
                throw IOException("The reply had no post in it")
            }
        }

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
