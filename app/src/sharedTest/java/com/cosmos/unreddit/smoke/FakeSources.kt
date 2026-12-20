package com.cosmos.unreddit.smoke

import com.cosmos.unreddit.data.model.Sort
import com.cosmos.unreddit.data.model.TimeSorting
import com.cosmos.unreddit.data.model.preferences.DataPreferences
import com.cosmos.unreddit.data.remote.api.reddit.model.Child
import com.cosmos.unreddit.data.remote.api.reddit.model.Listing
import com.cosmos.unreddit.data.remote.api.reddit.model.MoreChildren
import com.cosmos.unreddit.data.remote.api.reddit.source.BaseRedditSource
import com.cosmos.unreddit.data.remote.api.reddit.source.SourceDiagnostics
import com.cosmos.unreddit.data.remote.api.reddit.source.SourceRouter
import com.cosmos.unreddit.data.remote.api.reddit.source.SourceRouter.RoutingPreferences
import com.cosmos.unreddit.di.NetworkModule
import com.cosmos.unreddit.di.SourcesModule
import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import kotlinx.coroutines.flow.flowOf
import javax.inject.Singleton

/** Replaces the real sources in every Hilt test: no network, the same two posts every time. */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [SourcesModule::class])
object FakeSourcesModule {

    @Provides
    @Singleton
    fun provideSourceDiagnostics(): SourceDiagnostics = SourceDiagnostics()

    @Provides
    @Singleton
    fun provideSourceRouter(diagnostics: SourceDiagnostics): SourceRouter {
        val fake = FakeRedditSource()
        return SourceRouter(
            { flowOf(RoutingPreferences(DataPreferences.RedditSource.REDDIT_APP.value)) },
            fake, fake, fake, fake, fake,
            diagnostics,
            System::currentTimeMillis
        )
    }
}

class FakeRedditSource : BaseRedditSource {

    private val moshi = NetworkModule.provideRedditMoshi()
    private fun listing(json: String): Listing = moshi.adapter(Listing::class.java).fromJson(json)!!
    private val empty get() = listing(SmokeFixtures.EMPTY)

    override suspend fun getSubreddit(subreddit: String, sort: Sort, timeSorting: TimeSorting?, after: String?) =
        if (after == null) listing(SmokeFixtures.FEED) else empty

    override suspend fun getPost(permalink: String, limit: Int?, sort: Sort): List<Listing> =
        listOf(listing(SmokeFixtures.POST), listing(SmokeFixtures.COMMENTS))

    override suspend fun getSubredditInfo(subreddit: String): Child = throw UnsupportedOperationException()
    override suspend fun searchInSubreddit(subreddit: String, query: String, sort: Sort?, timeSorting: TimeSorting?, after: String?) = empty
    override suspend fun getMoreChildren(children: String, linkId: String): MoreChildren = throw UnsupportedOperationException()
    override suspend fun getUserInfo(user: String): Child = throw UnsupportedOperationException()
    override suspend fun getUserPosts(user: String, sort: Sort, timeSorting: TimeSorting?, after: String?) = empty
    override suspend fun getUserComments(user: String, sort: Sort, timeSorting: TimeSorting?, after: String?) = empty
    override suspend fun searchPost(query: String, sort: Sort?, timeSorting: TimeSorting?, after: String?) = empty
    override suspend fun searchUser(query: String, sort: Sort?, timeSorting: TimeSorting?, after: String?) = empty
    override suspend fun searchSubreddit(query: String, sort: Sort?, timeSorting: TimeSorting?, after: String?) = empty
}
