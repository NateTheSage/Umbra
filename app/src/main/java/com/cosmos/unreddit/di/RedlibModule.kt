package com.cosmos.unreddit.di

import com.cosmos.unreddit.BuildConfig
import com.cosmos.unreddit.data.remote.api.redlib.RedlibInstances
import com.cosmos.unreddit.data.remote.api.redlib.RedlibMediaProxy
import com.cosmos.unreddit.data.remote.api.redlib.RedlibSource
import com.cosmos.unreddit.data.repository.PreferencesRepository
import com.cosmos.unreddit.di.DispatchersModule.IoDispatcher
import com.cosmos.unreddit.data.remote.AppProxySelector
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@InstallIn(SingletonComponent::class)
@Module
object RedlibModule {

    private const val TIMEOUT_SECONDS = 20L

    @Provides
    @Singleton
    fun provideRedlibInstances(preferencesRepository: PreferencesRepository): RedlibInstances {
        return RedlibInstances({ preferencesRepository.getRedlibInstances() })
    }

    @Provides
    @Singleton
    fun provideRedlibMediaProxy(
        instances: RedlibInstances,
        preferencesRepository: PreferencesRepository
    ): RedlibMediaProxy {
        return RedlibMediaProxy(
            instances,
            { preferencesRepository.getImagesViaRedlib() },
            { preferencesRepository.getVideosViaRedlib() },
            { preferencesRepository.getRedditSource() }
        )
    }

    @Provides
    @Singleton
    fun provideRedlibSource(
        instances: RedlibInstances,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
        proxySelector: AppProxySelector
    ): RedlibSource {
        val client = OkHttpClient.Builder()
            .proxySelector(proxySelector)
            // Says plainly what it is: instance operators decide whether to serve apps.
            .addInterceptor { chain ->
                chain.proceed(
                    chain.request().newBuilder()
                        .header("User-Agent", "Stealth/${BuildConfig.VERSION_NAME} (Android; Redlib client)")
                        .build()
                )
            }
            .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
        return RedlibSource(client, instances, ioDispatcher)
    }
}
