package com.cosmos.unreddit.data.model.preferences

import androidx.datastore.core.DataMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

data class DataPreferences(
    val redditSource: Int,
    val enablePrivacyEnhancer: Boolean
) {
    object PreferencesKeys {
        val REDDIT_SOURCE = intPreferencesKey("reddit_source")
        val PRIVACY_ENHANCER = booleanPreferencesKey("privacy_enhancer")

        /** Redlib instances the user added, one URL per line. Empty: Redlib isn't used. */
        val REDLIB_INSTANCES = stringPreferencesKey("redlib_instances")

        /** Whether Automatic may fall back to the legacy JSON pages and to scraping. */
        val AUTO_USE_LEGACY_JSON = booleanPreferencesKey("auto_use_legacy_json")
        val AUTO_USE_BROWSER_TLS = booleanPreferencesKey("auto_use_browser_tls")
        val AUTO_USE_SCRAPER = booleanPreferencesKey("auto_use_scraper")

        /** Days after which the anonymous device identity is replaced; 0: never. */
        val IDENTITY_ROTATION_DAYS = intPreferencesKey("identity_rotation_days")

        /** Proxy for all connections; see ProxyConfig. Empty: direct. */
        val PROXY = stringPreferencesKey("proxy")

        /** Whether Automatic tries the user's Redlib instances. */
        val REDLIB_IN_AUTO = booleanPreferencesKey("redlib_in_auto")

        /**
         * Load Reddit images / videos through the Redlib instance. Unset: on only in
         * "Redlib only" mode.
         */
        val IMAGES_VIA_REDLIB = booleanPreferencesKey("images_via_redlib")
        val VIDEOS_VIA_REDLIB = booleanPreferencesKey("videos_via_redlib")

        /** Earlier single setting for both; read as the default for the two above. */
        internal val LEGACY_MEDIA_VIA_REDLIB = booleanPreferencesKey("media_via_redlib")

        /** Teddit instance, no longer used; removed by [RedditSourceMigration]. */
        internal val LEGACY_TEDDIT_INSTANCE = stringPreferencesKey("reddit_source_instance")
        internal val REDDIT_SOURCE_MIGRATED = booleanPreferencesKey("reddit_source_migrated_v2")
    }

    /**
     * Where Reddit content comes from. Values are stored, so never reuse one: 1 was
     * Teddit (shut down) and now reads as [AUTO].
     */
    enum class RedditSource(val value: Int) {
        /**
         * The app-token API first, then the user's Redlib instances (if any), then the
         * other sources if it fails.
         */
        AUTO(3),

        /** Only Reddit's API with the anonymous app token. */
        REDDIT_APP(4),

        /**
         * Only the user's Redlib instances for pages. Media still loads from Reddit's CDN,
         * so Reddit does see the phone's IP for images and videos.
         */
        REDLIB(5),

        /** Only the public www.reddit.com JSON pages (legacy, mostly blocked now). */
        REDDIT(0),

        /** Only old.reddit.com scraping. */
        REDDIT_SCRAP(2);

        companion object {
            val DEFAULT = AUTO

            /** Order shown in Settings. */
            val SELECTABLE = listOf(AUTO, REDDIT_APP, REDLIB, REDDIT, REDDIT_SCRAP)

            fun fromValue(value: Int): RedditSource = entries.find { it.value == value } ?: DEFAULT
        }
    }

    /**
     * One-time move to the new sources: Teddit and the old default (www.reddit.com JSON,
     * which Reddit now mostly blocks) become [RedditSource.AUTO]. An explicit choice of
     * the scraper is kept.
     */
    object RedditSourceMigration : DataMigration<Preferences> {
        override suspend fun shouldMigrate(currentData: Preferences): Boolean =
            currentData[PreferencesKeys.REDDIT_SOURCE_MIGRATED] != true

        override suspend fun migrate(currentData: Preferences): Preferences {
            val preferences = currentData.toMutablePreferences()
            when (preferences[PreferencesKeys.REDDIT_SOURCE]) {
                RedditSource.REDDIT.value, LEGACY_TEDDIT ->
                    preferences[PreferencesKeys.REDDIT_SOURCE] = RedditSource.AUTO.value
            }
            preferences.remove(PreferencesKeys.LEGACY_TEDDIT_INSTANCE)
            preferences[PreferencesKeys.REDDIT_SOURCE_MIGRATED] = true
            return preferences.toPreferences()
        }

        override suspend fun cleanUp() = Unit

        private const val LEGACY_TEDDIT = 1
    }
}
