package com.cosmos.unreddit.di

import com.cosmos.unreddit.data.remote.api.reddit.source.RedditOAuthBrowserSource
import com.cosmos.unreddit.data.remote.api.reddit.source.RedditOAuthSource
import com.cosmos.unreddit.data.remote.api.reddit.source.RedditScrapingSource
import com.cosmos.unreddit.data.remote.api.reddit.source.RedditSource
import com.cosmos.unreddit.data.remote.api.reddit.source.SourceDiagnostics
import com.cosmos.unreddit.data.remote.api.reddit.source.SourceRouter
import com.cosmos.unreddit.data.remote.api.redlib.RedlibSource
import com.cosmos.unreddit.data.repository.PreferencesRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Where posts and comments come from. The smoke test replaces this module with fixtures. */
@InstallIn(SingletonComponent::class)
@Module
object SourcesModule {

    @Provides
    @Singleton
    fun provideSourceDiagnostics(): SourceDiagnostics = SourceDiagnostics()

    @Provides
    @Singleton
    fun provideSourceRouter(
        preferencesRepository: PreferencesRepository,
        oauthSource: RedditOAuthSource,
        browserSource: RedditOAuthBrowserSource,
        redlibSource: RedlibSource,
        legacySource: RedditSource,
        scrapingSource: RedditScrapingSource,
        diagnostics: SourceDiagnostics
    ): SourceRouter = SourceRouter(
        preferencesRepository,
        oauthSource,
        browserSource,
        redlibSource,
        legacySource,
        scrapingSource,
        diagnostics
    )
}
