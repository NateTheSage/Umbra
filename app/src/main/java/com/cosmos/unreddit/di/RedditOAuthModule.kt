package com.cosmos.unreddit.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import com.cosmos.unreddit.data.remote.api.reddit.RedditApi
import com.cosmos.unreddit.data.remote.api.reddit.SortingConverterFactory
import com.cosmos.unreddit.data.remote.api.reddit.oauth.DataStoreRedditAuthStore
import com.cosmos.unreddit.data.remote.api.reddit.oauth.KeystoreSecretCipher
import com.cosmos.unreddit.data.remote.api.reddit.oauth.RateLimitTracker
import com.cosmos.unreddit.data.remote.api.reddit.oauth.RedditAppVersions
import com.cosmos.unreddit.data.remote.api.reddit.oauth.RedditAuthStore
import com.cosmos.unreddit.data.remote.api.reddit.oauth.RedditOAuthInterceptor
import com.cosmos.unreddit.data.remote.api.reddit.oauth.RedditTokenFetcher
import com.cosmos.unreddit.data.remote.api.reddit.oauth.RedditTokenManager
import com.cosmos.unreddit.di.DispatchersModule.IoDispatcher
import com.cosmos.unreddit.di.NetworkModule.GenericOkHttp
import com.cosmos.unreddit.di.NetworkModule.RedditMoshi
import com.squareup.moshi.Moshi
import com.cosmos.unreddit.data.remote.AppProxySelector
import com.cosmos.unreddit.data.remote.BrowserTls
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Qualifier
import javax.inject.Singleton

/** Anonymous access to Reddit's API as the official Android app (no user login). */
@InstallIn(SingletonComponent::class)
@Module
object RedditOAuthModule {

    @Qualifier
    @Retention(AnnotationRetention.BINARY)
    annotation class RedditOAuth

    @Qualifier
    @Retention(AnnotationRetention.BINARY)
    annotation class RedditOAuthOkHttp

    @Qualifier
    @Retention(AnnotationRetention.BINARY)
    annotation class RedditOAuthBrowser

    @Qualifier
    @Retention(AnnotationRetention.BINARY)
    annotation class RedditOAuthBrowserOkHttp

    @Qualifier
    @Retention(AnnotationRetention.BINARY)
    private annotation class RedditAuthDataStore

    private const val TIMEOUT_SECONDS = 30L

    private val Context.redditAuthDataStore by preferencesDataStore(
        name = DataStoreRedditAuthStore.FILE_NAME
    )

    @RedditAuthDataStore
    @Provides
    @Singleton
    fun provideRedditAuthDataStore(@ApplicationContext context: Context): DataStore<Preferences> {
        return context.redditAuthDataStore
    }

    @Provides
    @Singleton
    fun provideRedditAuthStore(
        @RedditAuthDataStore dataStore: DataStore<Preferences>
    ): RedditAuthStore {
        return DataStoreRedditAuthStore(dataStore, KeystoreSecretCipher())
    }

    @Provides
    @Singleton
    fun provideRateLimitTracker(): RateLimitTracker = RateLimitTracker()

    @Provides
    @Singleton
    fun provideRedditTokenManager(
        @ApplicationContext context: Context,
        @GenericOkHttp okHttpClient: OkHttpClient,
        store: RedditAuthStore,
        @IoDispatcher ioDispatcher: CoroutineDispatcher
    ): RedditTokenManager {
        return RedditTokenManager(
            fetcher = RedditTokenFetcher(okHttpClient),
            store = store,
            appVersions = {
                withContext(ioDispatcher) {
                    context.assets.open(RedditAppVersions.ASSET).use(RedditAppVersions::parse)
                }
            }
        )
    }

    @RedditOAuthOkHttp
    @Provides
    @Singleton
    fun provideRedditOAuthOkHttpClient(
        tokenManager: RedditTokenManager,
        rateLimitTracker: RateLimitTracker,
        proxySelector: AppProxySelector
    ): OkHttpClient {
        return OkHttpClient.Builder()
            .proxySelector(proxySelector)
            .addInterceptor(RedditOAuthInterceptor(tokenManager, rateLimitTracker))
            // The interceptor follows redirects itself so the token stays attached.
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
    }

    @RedditOAuth
    @Provides
    @Singleton
    fun provideRedditOAuthApi(
        @RedditMoshi moshi: Moshi,
        @RedditOAuthOkHttp okHttpClient: OkHttpClient
    ): RedditApi {
        return Retrofit.Builder()
            .baseUrl(OAUTH_BASE_URL)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .addConverterFactory(SortingConverterFactory())
            .client(okHttpClient)
            .build()
            .create(RedditApi::class.java)
    }

    /** Same client (token, proxy, timeouts) with the browser-like handshake. */
    @RedditOAuthBrowserOkHttp
    @Provides
    @Singleton
    fun provideRedditOAuthBrowserOkHttpClient(@RedditOAuthOkHttp okHttpClient: OkHttpClient): OkHttpClient =
        BrowserTls.apply(okHttpClient)

    @RedditOAuthBrowser
    @Provides
    @Singleton
    fun provideRedditOAuthBrowserApi(
        @RedditMoshi moshi: Moshi,
        @RedditOAuthBrowserOkHttp okHttpClient: OkHttpClient
    ): RedditApi {
        return Retrofit.Builder()
            .baseUrl(OAUTH_BASE_URL)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .addConverterFactory(SortingConverterFactory())
            .client(okHttpClient)
            .build()
            .create(RedditApi::class.java)
    }

    private const val OAUTH_BASE_URL = "https://oauth.reddit.com/"
}
