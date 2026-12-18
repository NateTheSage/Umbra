package com.cosmos.unreddit.data.remote.api.reddit.source

import com.cosmos.unreddit.data.remote.api.reddit.RedditApi
import com.cosmos.unreddit.di.DispatchersModule.IoDispatcher
import com.cosmos.unreddit.di.NetworkModule.RedditMoshi
import com.cosmos.unreddit.di.RedditOAuthModule.RedditOAuth
import com.squareup.moshi.Moshi
import kotlinx.coroutines.CoroutineDispatcher
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reddit's API on oauth.reddit.com with an anonymous token, requested the way the
 * official Android app does before sign-in. Same JSON as the legacy source.
 */
@Singleton
class RedditOAuthSource @Inject constructor(
    @RedditOAuth redditApi: RedditApi,
    @RedditMoshi moshi: Moshi,
    @IoDispatcher ioDispatcher: CoroutineDispatcher
) : RedditJsonSource(redditApi, moshi, ioDispatcher)
