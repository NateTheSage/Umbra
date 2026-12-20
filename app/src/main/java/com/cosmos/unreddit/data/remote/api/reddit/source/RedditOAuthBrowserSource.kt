package com.cosmos.unreddit.data.remote.api.reddit.source

import com.cosmos.unreddit.data.remote.api.reddit.RedditApi
import com.cosmos.unreddit.di.DispatchersModule.IoDispatcher
import com.cosmos.unreddit.di.NetworkModule.RedditMoshi
import com.cosmos.unreddit.di.RedditOAuthModule.RedditOAuthBrowser
import com.squareup.moshi.Moshi
import kotlinx.coroutines.CoroutineDispatcher
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [RedditOAuthSource] over a browser-like TLS handshake
 * ([com.cosmos.unreddit.data.remote.BrowserTls]): tried in Automatic mode when Reddit
 * refuses the app's usual connection.
 */
@Singleton
class RedditOAuthBrowserSource @Inject constructor(
    @RedditOAuthBrowser redditApi: RedditApi,
    @RedditMoshi moshi: Moshi,
    @IoDispatcher ioDispatcher: CoroutineDispatcher
) : RedditJsonSource(redditApi, moshi, ioDispatcher)
