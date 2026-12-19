package com.cosmos.unreddit.data.local

import android.app.Application
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Installs that update from any earlier version of the app keep their data. The database has
 * been at version 4 since upstream 2.3.1; versions 2 to 4 are checked against the exported
 * schemas, version 1 (never exported) is built from upstream's entities of that time.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class DatabaseMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        RedditDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory()
    )

    private val all = arrayOf(
        RedditDatabase.MIGRATION_1_2,
        RedditDatabase.MIGRATION_2_3,
        RedditDatabase.MIGRATION_3_4
    )

    @Test
    fun version1KeepsSubscriptionsAndHistory() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        context.deleteDatabase(DB)
        val v1 = FrameworkSQLiteOpenHelperFactory().create(
            androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(DB)
                .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        db.execSQL(
                            "CREATE TABLE `subscription` (`name` TEXT NOT NULL COLLATE NOCASE, " +
                                "`time` INTEGER NOT NULL, `icon` TEXT, PRIMARY KEY(`name`))"
                        )
                        db.execSQL(
                            "CREATE TABLE `history` (`post_id` TEXT NOT NULL, " +
                                "`time` INTEGER NOT NULL, PRIMARY KEY(`post_id`))"
                        )
                    }

                    override fun onUpgrade(
                        db: androidx.sqlite.db.SupportSQLiteDatabase,
                        oldVersion: Int,
                        newVersion: Int
                    ) = Unit
                })
                .build()
        )
        v1.writableDatabase.apply {
            execSQL("INSERT INTO subscription VALUES ('AskScience', 10, 'https://icon')")
            execSQL("INSERT INTO history VALUES ('abc123', 20)")
        }
        v1.close()

        helper.runMigrationsAndValidate(DB, 4, true, *all).close()

        openWithAppMigrations().use { db ->
            runBlocking {
                val subs = db.subscriptionDao().getSubscriptionsFromProfile(1).first()
                assertEquals(listOf("AskScience"), subs.map { it.name })
                assertEquals(listOf("abc123"), db.historyDao().getHistoryIdsFromProfile(1).first())
                assertEquals("Stealth", db.profileDao().getAllProfiles().first().single().name)
            }
        }
    }

    @Test
    fun version2KeepsEverythingThroughToTheCurrentSchema() {
        helper.createDatabase(DB, 2).apply {
            execSQL("INSERT INTO profile (id, name) VALUES (1, 'Stealth'), (2, 'Work')")
            execSQL("INSERT INTO subscription (name, time, icon, profile_id) VALUES ('pics', 1, NULL, 2)")
            execSQL("INSERT INTO history (post_id, time, profile_id) VALUES ('p1', 2, 1)")
            close()
        }

        helper.runMigrationsAndValidate(DB, 4, true, *all).apply {
            query("SELECT COUNT(*) FROM redirect").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
            close()
        }

        openWithAppMigrations().use { db ->
            runBlocking {
                assertEquals(listOf("Stealth", "Work"), db.profileDao().getAllProfiles().first().map { it.name })
                assertEquals(listOf("pics"), db.subscriptionDao().getSubscriptionsFromProfile(2).first().map { it.name })
            }
        }
    }

    @Test
    fun version3AddsTheRedirectTable() {
        helper.createDatabase(DB, 3).close()
        helper.runMigrationsAndValidate(DB, 4, true, RedditDatabase.MIGRATION_3_4).close()
    }

    /** Opens the file the way the app does, so Room checks it against the current entities. */
    private fun openWithAppMigrations(): RedditDatabase = Room.databaseBuilder(
        ApplicationProvider.getApplicationContext(),
        RedditDatabase::class.java,
        DB
    )
        .addMigrations(*all)
        .allowMainThreadQueries()
        .build()
        .also { it.openHelper.writableDatabase }

    private inline fun <R> RedditDatabase.use(block: (RedditDatabase) -> R): R =
        try { block(this) } finally { close() }

    private companion object {
        const val DB = "migration-test"
    }
}
