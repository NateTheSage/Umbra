package com.cosmos.unreddit

import android.app.Application
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.gif.GifDecoder
import coil3.request.crossfade
import coil3.gif.AnimatedImageDecoder
import com.cosmos.unreddit.data.model.preferences.UiPreferences
import com.cosmos.unreddit.data.repository.PreferencesRepository
import com.cosmos.unreddit.util.CrashLogs
import com.cosmos.unreddit.util.FileUncaughtExceptionHandler
import com.cosmos.unreddit.data.remote.AppProxySelector
import com.cosmos.unreddit.data.remote.api.reddit.oauth.RedditTokenManager
import com.cosmos.unreddit.di.CoroutinesScopesModule
import com.cosmos.unreddit.di.NetworkModule
import kotlinx.coroutines.CoroutineScope
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.HiltAndroidApp
import dagger.hilt.components.SingletonComponent
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import okhttp3.OkHttpClient
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import javax.inject.Inject

@HiltAndroidApp
class UnredditApplication : Application(), SingletonImageLoader.Factory, Configuration.Provider {

    @Inject
    lateinit var preferencesRepository: PreferencesRepository

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var proxySelector: AppProxySelector

    @Inject
    lateinit var tokenManager: RedditTokenManager

    @Inject
    @CoroutinesScopesModule.ApplicationScope
    lateinit var applicationScope: CoroutineScope

    /** Read at start, before any screen draws; screens are recreated when they change. */
    var textScalePercent: Int = UiPreferences.TextScale.DEFAULT
    var secureScreen: Boolean = false
    var dynamicColor: Boolean = false

    var appTheme: Int = -1
        set(mode) {
            field = if (!UiPreferences.NightMode.isAmoled(mode)) {
                AppCompatDelegate.setDefaultNightMode(mode)
                R.style.AppTheme
            } else {
                // Force dark mode when amoled is set
                AppCompatDelegate.setDefaultNightMode(UiPreferences.NightMode.DARK.mode)
                R.style.AmoledAppTheme
            }
        }

    override fun onCreate() {
        super.onCreate()

        runBlocking {
            val nightMode = preferencesRepository.getNightMode().first()
            appTheme = nightMode
            textScalePercent = preferencesRepository.getTextScale().first()
            secureScreen = preferencesRepository.getSecureScreen().first()
            dynamicColor = preferencesRepository.getDynamicColor().first()
        }

        Thread.setDefaultUncaughtExceptionHandler(
            FileUncaughtExceptionHandler(this, Thread.getDefaultUncaughtExceptionHandler())
        )
        CrashLogs.removeLegacyLogs(this)
        proxySelector.follow(applicationScope)
        rotateIdentityIfDue()
    }

    /** Replaces the anonymous Reddit identity when the user's rotation period has passed. */
    private fun rotateIdentityIfDue() {
        applicationScope.launch {
            val days = preferencesRepository.getIdentityRotationDays().first()
            if (days > 0) tokenManager.rotateIfOlderThan(days * 24L * 60 * 60 * 1000)
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        val client = EntryPointAccessors
            .fromApplication(this, ImageLoaderEntryPoint::class.java)
            .imageOkHttpClient()
        return ImageLoader.Builder(context)
            .components {
                // Shared client: HTTPS upgrade (and, later, the user's proxy) apply to images.
                add(OkHttpNetworkFetcherFactory(callFactory = { client }))
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    add(AnimatedImageDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
            }
            .crossfade(true)
            .build()
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface ImageLoaderEntryPoint {
    @NetworkModule.ImageOkHttp
    fun imageOkHttpClient(): OkHttpClient
}
