package com.cosmos.unreddit.util

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

@OptIn(UnstableApi::class)
class ExoPlayerHelper(context: Context) {

    private val cache: Cache = getCache(context.applicationContext)

    private val httpDataSourceFactory = DefaultHttpDataSource.Factory()
        .setAllowCrossProtocolRedirects(true)
        .setUserAgent(LinkUtil.USER_AGENT)

    private val cacheDataSourceFactory = CacheDataSource.Factory()
        .setCache(cache)
        .setUpstreamDataSourceFactory(httpDataSourceFactory)

    val defaultMediaSourceFactory by lazy { DefaultMediaSourceFactory(cacheDataSourceFactory) }

    fun setRequestProperties(requestProperties: Map<String, String>) {
        httpDataSourceFactory.setDefaultRequestProperties(requestProperties)
    }

    fun getMediaItem(url: String): MediaItem {
        return MediaItem.fromUri(url)
    }

    fun getMediaSource(url: String): MediaSource {
        return getMediaSource(getMediaItem(url))
    }

    fun getMediaSource(mediaItem: MediaItem): MediaSource {
        return defaultMediaSourceFactory.createMediaSource(mediaItem)
    }

    /**
     * Empties the video cache in the background. The cache itself stays open: only one
     * [SimpleCache] may use a folder at a time, so it is shared for the whole process.
     */
    fun clearCache() {
        ioScope.launch {
            for (key in cache.keys) {
                cache.removeResource(key)
            }
        }
    }

    companion object {
        /**
         * SimpleCache owns its folder: it deletes files it doesn't recognise there. It must
         * never be given the app's cache directory itself, which also holds the image and
         * HTTP caches.
         */
        private const val CACHE_DIR = "video_cache"

        private const val CACHE_SIZE = 100L * 1024 * 1024

        private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        @Volatile
        private var cache: Cache? = null

        private fun getCache(context: Context): Cache {
            return cache ?: synchronized(this) {
                cache ?: SimpleCache(
                    File(context.cacheDir, CACHE_DIR),
                    LeastRecentlyUsedCacheEvictor(CACHE_SIZE),
                    StandaloneDatabaseProvider(context)
                ).also { cache = it }
            }
        }
    }
}
