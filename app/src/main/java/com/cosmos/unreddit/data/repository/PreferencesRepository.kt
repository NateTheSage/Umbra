package com.cosmos.unreddit.data.repository

import androidx.appcompat.app.AppCompatDelegate
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.cosmos.unreddit.data.local.RedditDatabase
import com.cosmos.unreddit.data.model.db.Redirect
import com.cosmos.unreddit.data.model.preferences.ContentPreferences
import com.cosmos.unreddit.data.model.preferences.DataPreferences
import com.cosmos.unreddit.data.model.preferences.MediaPreferences
import com.cosmos.unreddit.data.model.preferences.PolicyDisclaimerPreferences
import com.cosmos.unreddit.data.model.preferences.ProfilePreferences
import com.cosmos.unreddit.data.model.preferences.UiPreferences
import com.cosmos.unreddit.data.remote.api.reddit.source.SourceRouter
import com.cosmos.unreddit.util.extension.getValue
import com.cosmos.unreddit.util.extension.setValue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PreferencesRepository @Inject constructor(
    private val preferencesDatastore: DataStore<Preferences>,
    private val redditDatabase: RedditDatabase
) {

    //region Ui

    suspend fun setNightMode(nightMode: Int) {
        preferencesDatastore.setValue(UiPreferences.PreferencesKeys.NIGHT_MODE, nightMode)
    }

    fun getNightMode(defaultValue: Int = AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM): Flow<Int> {
        return preferencesDatastore.getValue(UiPreferences.PreferencesKeys.NIGHT_MODE, defaultValue)
    }

    suspend fun setTextScale(percent: Int) {
        preferencesDatastore.setValue(UiPreferences.PreferencesKeys.TEXT_SCALE, percent)
    }

    fun getTextScale(): Flow<Int> =
        preferencesDatastore.getValue(UiPreferences.PreferencesKeys.TEXT_SCALE, UiPreferences.TextScale.DEFAULT)

    suspend fun setSecureScreen(enabled: Boolean) {
        preferencesDatastore.setValue(UiPreferences.PreferencesKeys.SECURE_SCREEN, enabled)
    }

    fun getSecureScreen(): Flow<Boolean> =
        preferencesDatastore.getValue(UiPreferences.PreferencesKeys.SECURE_SCREEN, false)

    suspend fun setDynamicColor(enabled: Boolean) {
        preferencesDatastore.setValue(UiPreferences.PreferencesKeys.DYNAMIC_COLOR, enabled)
    }

    fun getDynamicColor(): Flow<Boolean> =
        preferencesDatastore.getValue(UiPreferences.PreferencesKeys.DYNAMIC_COLOR, false)

    suspend fun setRememberRead(enabled: Boolean) {
        preferencesDatastore.setValue(UiPreferences.PreferencesKeys.REMEMBER_READ, enabled)
    }

    fun getRememberRead(): Flow<Boolean> =
        preferencesDatastore.getValue(UiPreferences.PreferencesKeys.REMEMBER_READ, true)

    suspend fun setLeftHandedMode(leftHandedMode: Boolean) {
        preferencesDatastore.setValue(
            UiPreferences.PreferencesKeys.LEFT_HANDED_MODE,
            leftHandedMode
        )
    }

    fun getLeftHandedMode(defaultValue: Boolean = false): Flow<Boolean> {
        return preferencesDatastore.getValue(
            UiPreferences.PreferencesKeys.LEFT_HANDED_MODE,
            defaultValue
        )
    }

    //endregion

    //region Content

    suspend fun setShowNsfw(showNsfw: Boolean) {
        preferencesDatastore.setValue(ContentPreferences.PreferencesKeys.SHOW_NSFW, showNsfw)
    }

    fun getShowNsfw(defaultValue: Boolean = false): Flow<Boolean> {
        return preferencesDatastore.getValue(
            ContentPreferences.PreferencesKeys.SHOW_NSFW,
            defaultValue
        )
    }

    suspend fun setShowNsfwPreview(showNsfwPreview: Boolean) {
        preferencesDatastore.setValue(
            ContentPreferences.PreferencesKeys.SHOW_NSFW_PREVIEW,
            showNsfwPreview
        )
    }

    fun getShowNsfwPreview(defaultValue: Boolean = false): Flow<Boolean> {
        return preferencesDatastore.getValue(
            ContentPreferences.PreferencesKeys.SHOW_NSFW_PREVIEW,
            defaultValue
        )
    }

    suspend fun setShowSpoilerPreview(showSpoilerPreview: Boolean) {
        preferencesDatastore.setValue(
            ContentPreferences.PreferencesKeys.SHOW_SPOILER_PREVIEW,
            showSpoilerPreview
        )
    }

    fun getShowSpoilerPreview(defaultValue: Boolean = false): Flow<Boolean> {
        return preferencesDatastore.getValue(
            ContentPreferences.PreferencesKeys.SHOW_SPOILER_PREVIEW,
            defaultValue
        )
    }

    suspend fun setRedditSource(redditSource: Int) {
        preferencesDatastore.setValue(
            DataPreferences.PreferencesKeys.REDDIT_SOURCE,
            redditSource
        )
    }

    fun getRedditSource(defaultValue: Int = DataPreferences.RedditSource.DEFAULT.value): Flow<Int> {
        return preferencesDatastore.getValue(
            DataPreferences.PreferencesKeys.REDDIT_SOURCE,
            defaultValue
        )
    }

    suspend fun setAutoUseLegacyJson(enabled: Boolean) {
        preferencesDatastore.setValue(DataPreferences.PreferencesKeys.AUTO_USE_LEGACY_JSON, enabled)
    }

    fun getAutoUseLegacyJson(): Flow<Boolean> =
        preferencesDatastore.getValue(DataPreferences.PreferencesKeys.AUTO_USE_LEGACY_JSON, true)

    suspend fun setAutoUseScraper(enabled: Boolean) {
        preferencesDatastore.setValue(DataPreferences.PreferencesKeys.AUTO_USE_SCRAPER, enabled)
    }

    fun getAutoUseScraper(): Flow<Boolean> =
        preferencesDatastore.getValue(DataPreferences.PreferencesKeys.AUTO_USE_SCRAPER, true)

    fun getRoutingPreferences(): Flow<SourceRouter.RoutingPreferences> = combine(
        getRedditSource(),
        getRedlibInAuto(),
        getAutoUseLegacyJson(),
        getAutoUseScraper()
    ) { source, redlib, legacy, scraper ->
        SourceRouter.RoutingPreferences(source, redlib, legacy, scraper)
    }

    suspend fun setIdentityRotationDays(days: Int) {
        preferencesDatastore.setValue(DataPreferences.PreferencesKeys.IDENTITY_ROTATION_DAYS, days)
    }

    fun getIdentityRotationDays(): Flow<Int> =
        preferencesDatastore.getValue(DataPreferences.PreferencesKeys.IDENTITY_ROTATION_DAYS, 0)

    suspend fun setProxy(value: String) {
        preferencesDatastore.setValue(DataPreferences.PreferencesKeys.PROXY, value)
    }

    fun getProxy(): Flow<String> =
        preferencesDatastore.getValue(DataPreferences.PreferencesKeys.PROXY, "")

    suspend fun setRedlibInAuto(enabled: Boolean) {
        preferencesDatastore.setValue(DataPreferences.PreferencesKeys.REDLIB_IN_AUTO, enabled)
    }

    fun getRedlibInAuto(): Flow<Boolean> =
        preferencesDatastore.getValue(DataPreferences.PreferencesKeys.REDLIB_IN_AUTO, true)

    suspend fun setImagesViaRedlib(enabled: Boolean) {
        preferencesDatastore.setValue(DataPreferences.PreferencesKeys.IMAGES_VIA_REDLIB, enabled)
    }

    suspend fun setVideosViaRedlib(enabled: Boolean) {
        preferencesDatastore.setValue(DataPreferences.PreferencesKeys.VIDEOS_VIA_REDLIB, enabled)
    }

    /** Null while the user hasn't chosen; see RedlibMediaProxy. */
    fun getImagesViaRedlib(): Flow<Boolean?> = mediaSetting(DataPreferences.PreferencesKeys.IMAGES_VIA_REDLIB)

    /** Null while the user hasn't chosen; see RedlibMediaProxy. */
    fun getVideosViaRedlib(): Flow<Boolean?> = mediaSetting(DataPreferences.PreferencesKeys.VIDEOS_VIA_REDLIB)

    private fun mediaSetting(key: Preferences.Key<Boolean>): Flow<Boolean?> =
        preferencesDatastore.data
            .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
            .map { it[key] ?: it[DataPreferences.PreferencesKeys.LEGACY_MEDIA_VIA_REDLIB] }

    suspend fun setRedlibInstances(instances: String) {
        preferencesDatastore.setValue(DataPreferences.PreferencesKeys.REDLIB_INSTANCES, instances)
    }

    fun getRedlibInstances(defaultValue: String = ""): Flow<String> {
        return preferencesDatastore.getValue(DataPreferences.PreferencesKeys.REDLIB_INSTANCES, defaultValue)
    }

    suspend fun setPrivacyEnhancerEnabled(enablePrivacyEnhancer: Boolean) {
        preferencesDatastore.setValue(
            DataPreferences.PreferencesKeys.PRIVACY_ENHANCER,
            enablePrivacyEnhancer
        )
    }

    fun getPrivacyEnhancerEnabled(defaultValue: Boolean = false): Flow<Boolean> {
        return preferencesDatastore.getValue(
            DataPreferences.PreferencesKeys.PRIVACY_ENHANCER,
            defaultValue
        )
    }

    fun getAllRedirects(): Flow<List<Redirect>> {
        return redditDatabase.redirectDao().getAllRedirects()
    }

    suspend fun updateRedirect(redirect: Redirect) {
        redditDatabase.redirectDao().upsert(redirect)
    }

    fun getContentPreferences(): Flow<ContentPreferences> {
        return preferencesDatastore.data.catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }.map { preferences ->
            val showNsfw = preferences[ContentPreferences.PreferencesKeys.SHOW_NSFW] ?: false
            val showNsfwPreview =
                preferences[ContentPreferences.PreferencesKeys.SHOW_NSFW_PREVIEW] ?: false
            val showSpoilerPreview =
                preferences[ContentPreferences.PreferencesKeys.SHOW_SPOILER_PREVIEW] ?: false
            ContentPreferences(showNsfw, showNsfwPreview, showSpoilerPreview)
        }
    }

    //endregion

    //region Profile

    fun getCurrentProfile(): Flow<Int> {
        return preferencesDatastore.getValue(
            ProfilePreferences.PreferencesKeys.CURRENT_PROFILE,
            -1
        )
    }

    suspend fun setCurrentProfile(profileId: Int) {
        preferencesDatastore.setValue(ProfilePreferences.PreferencesKeys.CURRENT_PROFILE, profileId)
    }

    //endregion

    //region Media

    fun getMuteVideo(defaultValue: Boolean): Flow<Boolean> {
        return preferencesDatastore.getValue(
            MediaPreferences.PreferencesKeys.MUTE_VIDEO,
            defaultValue
        )
    }

    suspend fun setMuteVideo(muteVideo: Boolean) {
        preferencesDatastore.setValue(MediaPreferences.PreferencesKeys.MUTE_VIDEO, muteVideo)
    }

    //endregion

    //region Policy Disclaimer

    fun getPolicyDisclaimerShown(defaultValue: Boolean): Flow<Boolean> {
        return preferencesDatastore.getValue(
            PolicyDisclaimerPreferences.PreferencesKeys.POLICY_DISCLAIMER_SHOWN,
            defaultValue
        )
    }

    suspend fun setPolicyDisclaimerShown(shown: Boolean) {
        preferencesDatastore.setValue(
            PolicyDisclaimerPreferences.PreferencesKeys.POLICY_DISCLAIMER_SHOWN,
            shown
        )
    }

    //endregion
}
