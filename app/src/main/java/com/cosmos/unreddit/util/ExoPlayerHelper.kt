package com.cosmos.unreddit.util

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import com.cosmos.unreddit.data.remote.HttpsUpgrade
import com.cosmos.unreddit.di.NetworkModule
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

@OptIn(UnstableApi::class)
class ExoPlayerHelper(context: Context) {

    private val cache: Cache = getCache(context.applicationContext)

    /**
     * The app's shared media client: HTTPS upgrade, media through Redlib when enabled
     * (and, later, the user's proxy) apply to video too. OkHttp never follows a redirect
     * from HTTPS down to cleartext, which is forbidden app-wide anyway.
     */
    private val client: OkHttpClient = EntryPointAccessors
        .fromApplication(context.applicationContext, MediaClientEntryPoint::class.java)
        .mediaOkHttpClient()

    private val httpDataSourceFactory = OkHttpDataSource.Factory(client)
        .setUserAgent(LinkUtil.USER_AGENT)

    private val cacheDataSourceFactory = CacheDataSource.Factory()
        .setCache(cache)
        .setUpstreamDataSourceFactory(httpDataSourceFactory)

    val defaultMediaSourceFactory by lazy { DefaultMediaSourceFactory(cacheDataSourceFactory) }

    fun getMediaItem(url: String): MediaItem {
        // HttpsUpgrade also runs in the client; upgrading here keeps cache keys stable.
        return MediaItem.fromUri(HttpsUpgrade.upgrade(url))
    }

    fun getMediaSource(url: String, headers: Map<String, String> = emptyMap()): MediaSource {
        return getMediaSource(getMediaItem(url), headers)
    }

    /**
     * @param headers extra request headers for this item only (Redgifs wants some). They
     * never leak into other items' requests.
     */
    fun getMediaSource(mediaItem: MediaItem, headers: Map<String, String> = emptyMap()): MediaSource {
        if (headers.isEmpty()) return defaultMediaSourceFactory.createMediaSource(mediaItem)

        val httpFactory = OkHttpDataSource.Factory(client)
            .setUserAgent(LinkUtil.USER_AGENT)
            .setDefaultRequestProperties(headers)
        val cacheFactory = CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(httpFactory)
        return DefaultMediaSourceFactory(cacheFactory).createMediaSource(mediaItem)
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
        /** Empties the shared video cache, e.g. from Settings. */
        fun clearSharedCache(context: Context) {
            val shared = getCache(context.applicationContext)
            ioScope.launch {
                for (key in shared.keys) shared.removeResource(key)
            }
        }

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

@EntryPoint
@InstallIn(SingletonComponent::class)
interface MediaClientEntryPoint {
    @NetworkModule.GenericOkHttp
    fun mediaOkHttpClient(): OkHttpClient
}
