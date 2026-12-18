package com.cosmos.unreddit.data.remote.api.reddit.source

import com.cosmos.unreddit.data.remote.api.reddit.RedditApi
import com.cosmos.unreddit.di.DispatchersModule.IoDispatcher
import com.cosmos.unreddit.di.NetworkModule.RedditMoshi
import com.cosmos.unreddit.di.NetworkModule.RedditOfficial
import com.squareup.moshi.Moshi
import kotlinx.coroutines.CoroutineDispatcher
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reddit's public `.json` pages on www.reddit.com, without a token. Reddit blocks most
 * of these requests now; kept as a last resort.
 */
@Singleton
class RedditSource @Inject constructor(
    @RedditOfficial redditApi: RedditApi,
    @RedditMoshi moshi: Moshi,
    @IoDispatcher ioDispatcher: CoroutineDispatcher
) : RedditJsonSource(redditApi, moshi, ioDispatcher)
