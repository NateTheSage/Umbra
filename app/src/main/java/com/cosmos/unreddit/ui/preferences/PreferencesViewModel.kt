package com.cosmos.unreddit.ui.preferences

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cosmos.unreddit.data.model.preferences.DataPreferences
import com.cosmos.unreddit.data.repository.PreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PreferencesViewModel @Inject constructor(
    private val preferencesRepository: PreferencesRepository
) : ViewModel() {

    val nightMode: SharedFlow<Int> = preferencesRepository.getNightMode()
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(), 1)

    val leftHandedMode: Flow<Boolean> = preferencesRepository.getLeftHandedMode()

    val showNsfw: Flow<Boolean> = preferencesRepository.getShowNsfw()

    val showNsfwPreview: Flow<Boolean> = preferencesRepository.getShowNsfwPreview()

    val showSpoilerPreview: Flow<Boolean> = preferencesRepository.getShowSpoilerPreview()

    val redditSource: SharedFlow<Int> = preferencesRepository.getRedditSource()
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(), 1)

    val privacyEnhancerEnabled: SharedFlow<Boolean> = preferencesRepository
        .getPrivacyEnhancerEnabled()
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(), 1)

    fun setNightMode(nightMode: Int) {
        viewModelScope.launch {
            preferencesRepository.setNightMode(nightMode)
        }
    }

    fun setLeftHandedMode(leftHandedMode: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setLeftHandedMode(leftHandedMode)
        }
    }

    fun setShowNsfw(showNsfw: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setShowNsfw(showNsfw)
        }
    }

    fun setShowNsfwPreview(showNsfwPreview: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setShowNsfwPreview(showNsfwPreview)
        }
    }

    fun setShowSpoilerPreview(showSpoilerPreview: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setShowSpoilerPreview(showSpoilerPreview)
        }
    }

    /** Takes effect on the next request; the source router reads the preference each time. */
    val proxy: SharedFlow<String> = preferencesRepository.getProxy()
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(), 1)

    fun setProxy(value: String) {
        viewModelScope.launch { preferencesRepository.setProxy(value) }
    }

    val redlibInAuto: SharedFlow<Boolean> = preferencesRepository.getRedlibInAuto()
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(), 1)

    /** Effective values: an unset setting follows the source (on in "Redlib only"). */
    val imagesViaRedlib: SharedFlow<Boolean> = effective(preferencesRepository.getImagesViaRedlib())
    val videosViaRedlib: SharedFlow<Boolean> = effective(preferencesRepository.getVideosViaRedlib())

    private fun effective(setting: Flow<Boolean?>): SharedFlow<Boolean> =
        combine(setting, preferencesRepository.getRedditSource()) { value, source ->
            value ?: (DataPreferences.RedditSource.fromValue(source) == DataPreferences.RedditSource.REDLIB)
        }.shareIn(viewModelScope, SharingStarted.WhileSubscribed(), 1)

    fun setRedlibInAuto(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setRedlibInAuto(enabled) }
    }

    fun setImagesViaRedlib(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setImagesViaRedlib(enabled) }
    }

    fun setVideosViaRedlib(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setVideosViaRedlib(enabled) }
    }

    val redlibInstances: SharedFlow<String> = preferencesRepository.getRedlibInstances()
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(), 1)

    fun setRedlibInstances(instances: String) {
        viewModelScope.launch {
            preferencesRepository.setRedlibInstances(instances)
        }
    }

    fun setRedditSource(source: Int) {
        viewModelScope.launch {
            preferencesRepository.setRedditSource(source)
        }
    }
}
