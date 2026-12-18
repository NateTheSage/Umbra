package com.cosmos.unreddit.data.remote.api.reddit.oauth

import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import kotlin.random.Random

/**
 * Sends the app's Reddit requests the way the official Android app does: to
 * `oauth.reddit.com`, with the anonymous app token and the app's header set.
 *
 * Also handles what OkHttp can't do for this client on its own:
 * - a 401 gets one retry with a fresh token;
 * - redirects stay on the API host and keep the token (OkHttp's own redirect
 *   handling would drop the Authorization header when Reddit points at www);
 * - a low rate limit marks the token stale, so the next request gets a fresh one.
 *
 * The client using this must have `followRedirects(false)`.
 */
class RedditOAuthInterceptor(
    private val tokens: RedditTokenManager,
    private val rateLimit: RateLimitTracker,
    private val random: Random = Random.Default,
    private val apiBase: HttpUrl = OAuthUrls.API_BASE
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        var request = original.newBuilder().url(OAuthUrls.toOAuthUrl(original.url, apiBase)).build()

        val identity = runBlocking { tokens.identity() }
        var token = runBlocking { tokens.token() }
        var response = chain.proceed(signed(request, identity, token))

        if (response.code == 401) {
            response.close()
            token = runBlocking { tokens.refreshAfterRejection(token.accessToken) }
            response = chain.proceed(signed(request, identity, token))
        }

        var redirects = 0
        while (response.isRedirect) {
            val target = response.header("Location")?.let { request.url.resolve(it) } ?: break
            if (!OAuthUrls.isRedditHost(target.host) && target.host != apiBase.host) break
            if (++redirects > MAX_REDIRECTS) throw IOException("Too many redirects from Reddit")

            response.close()
            val logical = target.newBuilder().encodedPath(OAuthUrls.logicalPath(target.encodedPath)).build()
            request = request.newBuilder().url(OAuthUrls.toOAuthUrl(logical, apiBase)).build()
            response = chain.proceed(signed(request, identity, token))
        }

        rateLimit.update(response)
        if (rateLimit.isLow) tokens.markStale(token.accessToken)

        return response
    }

    private fun signed(request: Request, identity: DeviceIdentity, token: RedditToken): Request {
        val headers = buildList {
            addAll(identity.headers().toList())
            add("Authorization" to "Bearer ${token.accessToken}")
            token.loid?.let { add(RedditTokenFetcher.HEADER_LOID to it) }
            token.session?.let { add(RedditTokenFetcher.HEADER_SESSION to it) }
        }.shuffled(random) // A fixed header order is an easy fingerprint.

        return request.newBuilder()
            .apply { headers.forEach { (name, value) -> header(name, value) } }
            .build()
    }

    companion object {
        private const val MAX_REDIRECTS = 5
    }
}
