package com.cosmos.unreddit.data.remote.api.redlib

import com.cosmos.unreddit.data.model.preferences.DataPreferences.RedditSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

/**
 * Decides whether images and videos from Reddit's CDN are fetched through the user's
 * Redlib instance instead, so Reddit doesn't see the phone's IP for media either (S-04).
 *
 * The setting has three states: on, off, or unset, which means on in "Redlib only" mode
 * and off otherwise.
 */
class RedlibMediaProxy(
    private val instances: RedlibInstances,
    private val setting: () -> Flow<Boolean?>,
    private val source: () -> Flow<Int>
) {

    suspend fun isEnabled(): Boolean =
        setting().first() ?: (RedditSource.fromValue(source().first()) == RedditSource.REDLIB)

    /** The instance to fetch media through, or null to fetch it from Reddit directly. */
    suspend fun instance(): HttpUrl? =
        if (isEnabled()) instances.candidates().firstOrNull() else null

    /**
     * Rewrites requests for Reddit media to the instance. When proxying is on, Reddit
     * media that Redlib can't proxy is refused rather than fetched directly: the user
     * asked for Reddit not to see their IP.
     */
    val interceptor = Interceptor { chain ->
        val request = chain.request()
        val url = request.url
        if (!RedlibUrls.isRedditMedia(url) && !isRedditHost(url.host)) {
            return@Interceptor chain.proceed(request)
        }

        val instance = runBlocking { instance() } ?: return@Interceptor chain.proceed(request)
        val target = RedlibUrls.toInstance(url, instance)
            ?: throw IOException("Media from ${url.host} can't be loaded through Redlib")
        val response: Response = chain.proceed(request.newBuilder().url(target).build())
        response
    }

    private fun isRedditHost(host: String) =
        host == "redd.it" || host.endsWith(".redd.it") || host.endsWith(".redditmedia.com") ||
            host == "www.redditstatic.com"
}
