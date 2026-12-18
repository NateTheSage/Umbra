package com.cosmos.unreddit.ui.sources

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cosmos.unreddit.BuildConfig
import com.cosmos.unreddit.data.model.preferences.DataPreferences.RedditSource
import com.cosmos.unreddit.data.remote.api.reddit.oauth.RateLimitTracker
import com.cosmos.unreddit.data.remote.api.reddit.oauth.RedditTokenManager
import com.cosmos.unreddit.data.remote.api.reddit.source.SourceDiagnostics
import com.cosmos.unreddit.data.remote.api.redlib.RedlibInstances
import com.cosmos.unreddit.data.remote.api.redlib.RedlibMediaProxy
import com.cosmos.unreddit.data.repository.PreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

@HiltViewModel
class SourcesViewModel @Inject constructor(
    private val preferencesRepository: PreferencesRepository,
    private val diagnostics: SourceDiagnostics,
    private val rateLimitTracker: RateLimitTracker,
    private val tokenManager: RedditTokenManager,
    private val redlibInstances: RedlibInstances,
    private val mediaProxy: RedlibMediaProxy
) : ViewModel() {

    /** Ticks while the screen is shown, so countdowns and "ago" times stay current. */
    private val ticker = flow {
        while (true) {
            emit(Unit)
            delay(REFRESH_MILLIS)
        }
    }

    private val refresh = MutableStateFlow(0)

    val snapshot: StateFlow<SourcesSnapshot?> = combine(
        preferencesRepository.getRoutingPreferences(),
        diagnostics.status,
        diagnostics.attempts,
        ticker,
        refresh
    ) { routing, status, attempts, _, _ ->
        val identity = try {
            tokenManager.identity()
        } catch (e: IOException) {
            null
        }
        SourcesSnapshot(
            nowMillis = System.currentTimeMillis(),
            appVersion = BuildConfig.VERSION_NAME,
            choice = RedditSource.fromValue(routing.source),
            legacyInAuto = routing.legacyInAuto,
            scraperInAuto = routing.scraperInAuto,
            mediaViaRedlib = mediaProxy.isEnabled(),
            status = status,
            rateLimit = rateLimitTracker.state,
            identityAppVersion = identity?.appVersion,
            identityAndroidVersion = identity?.androidVersion,
            tokenExpiresAtMillis = tokenManager.tokenExpiry(),
            redlib = redlibInstances.status(),
            attempts = attempts
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setLegacyInAuto(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAutoUseLegacyJson(enabled) }
    }

    fun setMediaViaRedlib(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setMediaViaRedlib(enabled)
            refresh.value++
        }
    }

    fun setScraperInAuto(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAutoUseScraper(enabled) }
    }

    /** New random device identity; the next Reddit request fetches a fresh token. */
    fun resetIdentity() {
        viewModelScope.launch {
            tokenManager.resetIdentity()
            refresh.value++
        }
    }

    fun clearLog() {
        diagnostics.clear()
    }

    companion object {
        private const val REFRESH_MILLIS = 5_000L
    }
}
