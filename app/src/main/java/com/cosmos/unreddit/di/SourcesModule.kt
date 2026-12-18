package com.cosmos.unreddit.di

import com.cosmos.unreddit.data.remote.api.reddit.source.SourceDiagnostics
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@InstallIn(SingletonComponent::class)
@Module
object SourcesModule {

    @Provides
    @Singleton
    fun provideSourceDiagnostics(): SourceDiagnostics = SourceDiagnostics()
}
