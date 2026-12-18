package com.cosmos.unreddit.data.model.preferences

import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import com.cosmos.unreddit.data.model.preferences.DataPreferences.PreferencesKeys
import com.cosmos.unreddit.data.model.preferences.DataPreferences.RedditSource
import com.cosmos.unreddit.data.model.preferences.DataPreferences.RedditSourceMigration
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RedditSourceMigrationTest {

    private suspend fun migrated(source: Int?) = RedditSourceMigration.migrate(
        mutablePreferencesOf().apply {
            source?.let { this[PreferencesKeys.REDDIT_SOURCE] = it }
            this[PreferencesKeys.LEGACY_TEDDIT_INSTANCE] = "teddit.net"
        }
    )

    @Test
    fun tedditAndOldDefaultBecomeAutomatic() = runTest {
        assertEquals(RedditSource.AUTO.value, migrated(1)[PreferencesKeys.REDDIT_SOURCE])
        assertEquals(RedditSource.AUTO.value, migrated(0)[PreferencesKeys.REDDIT_SOURCE])
        assertNull(migrated(1)[PreferencesKeys.LEGACY_TEDDIT_INSTANCE])
    }

    @Test
    fun scraperChoiceIsKept() = runTest {
        assertEquals(RedditSource.REDDIT_SCRAP.value, migrated(2)[PreferencesKeys.REDDIT_SOURCE])
    }

    @Test
    fun unsetStaysUnsetAndReadsAsAutomatic() = runTest {
        assertNull(migrated(null)[PreferencesKeys.REDDIT_SOURCE])
        assertEquals(RedditSource.AUTO, RedditSource.DEFAULT)
    }

    @Test
    fun runsOnlyOnce() = runTest {
        assertTrue(RedditSourceMigration.shouldMigrate(emptyPreferences()))
        assertFalse(RedditSourceMigration.shouldMigrate(migrated(0)))
        // A legacy choice made after the migration is respected.
        val later = migrated(0).toMutablePreferences().apply {
            this[PreferencesKeys.REDDIT_SOURCE] = RedditSource.REDDIT.value
        }
        assertFalse(RedditSourceMigration.shouldMigrate(later))
    }
}
