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
 * Images and videos are separate settings. Each has three states: on, off, or unset,
 * which means on in "Redlib only" mode and off otherwise.
 */
class RedlibMediaProxy(
    private val instances: RedlibInstances,
    private val imageSetting: () -> Flow<Boolean?>,
    private val videoSetting: () -> Flow<Boolean?>,
    private val source: () -> Flow<Int>
) {

    enum class Kind { IMAGE, VIDEO }

    suspend fun isEnabled(kind: Kind): Boolean {
        val setting = when (kind) {
            Kind.IMAGE -> imageSetting()
            Kind.VIDEO -> videoSetting()
        }.first()
        return setting ?: (RedditSource.fromValue(source().first()) == RedditSource.REDLIB)
    }

    /** The instance to fetch this kind of media through, or null to fetch it from Reddit. */
    suspend fun instance(kind: Kind): HttpUrl? =
        if (isEnabled(kind)) instances.candidates().firstOrNull() else null

    /**
     * Rewrites requests for Reddit media to the instance. When proxying is on for that
     * kind of media, Reddit media that Redlib can't proxy is refused rather than fetched
     * directly: the user asked for Reddit not to see their IP.
     */
    val interceptor = Interceptor { chain ->
        val request = chain.request()
        val url = request.url
        if (!RedlibUrls.isRedditMedia(url) && !isRedditMediaHost(url.host)) {
            return@Interceptor chain.proceed(request)
        }

        val instance = runBlocking { instance(kindOf(url)) } ?: return@Interceptor chain.proceed(request)
        val target = RedlibUrls.toInstance(url, instance)
            ?: throw IOException("Media from ${url.host} can't be loaded through Redlib")
        val response: Response = chain.proceed(request.newBuilder().url(target).build())
        response
    }

    companion object {
        private val VIDEO_EXTENSIONS = setOf("mp4", "m3u8", "ts", "m4s", "aac", "mpd", "webm")

        /**
         * Video: anything on v.redd.it, video file types, and previews rendered as MP4
         * (`format=mp4`, which Reddit uses for GIFs). Everything else is an image.
         */
        fun kindOf(url: HttpUrl): Kind {
            val extension = url.pathSegments.lastOrNull()?.substringAfterLast('.', "")?.lowercase()
            return when {
                url.host == "v.redd.it" -> Kind.VIDEO
                extension in VIDEO_EXTENSIONS -> Kind.VIDEO
                url.queryParameter("format")?.lowercase() == "mp4" -> Kind.VIDEO
                else -> Kind.IMAGE
            }
        }

        private fun isRedditMediaHost(host: String) =
            host == "redd.it" || host.endsWith(".redd.it") || host.endsWith(".redditmedia.com") ||
                host == "www.redditstatic.com"
    }
}
