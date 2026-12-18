package com.cosmos.unreddit.data.local.backup

import android.content.Context
import android.net.Uri
import com.cosmos.unreddit.data.local.RedditDatabase
import com.cosmos.unreddit.data.local.mapper.BackupCommentMapper
import com.cosmos.unreddit.data.local.mapper.BackupPostMapper
import com.cosmos.unreddit.data.local.mapper.ProfileMapper
import com.cosmos.unreddit.data.local.mapper.SubscriptionMapper
import com.cosmos.unreddit.data.model.backup.Profile
import com.cosmos.unreddit.di.DispatchersModule.DefaultDispatcher
import com.cosmos.unreddit.di.DispatchersModule.IoDispatcher
import com.cosmos.unreddit.di.NetworkModule.BasicMoshi
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okio.Buffer
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

typealias ProfileDb = com.cosmos.unreddit.data.model.db.Profile

@Singleton
class StealthBackupManager @Inject constructor(
    @ApplicationContext private val appContext: Context,
    redditDatabase: RedditDatabase,
    profileMapper: ProfileMapper,
    subscriptionMapper: SubscriptionMapper,
    backupPostMapper: BackupPostMapper,
    backupCommentMapper: BackupCommentMapper,
    @BasicMoshi private val moshi: Moshi,
    @DefaultDispatcher defaultDispatcher: CoroutineDispatcher,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : BackupManager(
    redditDatabase,
    profileMapper,
    subscriptionMapper,
    backupPostMapper,
    backupCommentMapper,
    defaultDispatcher
) {

    override suspend fun import(uri: Uri, passphrase: CharArray?): Result<List<Profile>> {
        val adapter = moshi.adapter<List<Profile>>(
            Types.newParameterizedType(List::class.java, Profile::class.java)
        )

        return runCatching {
            withContext(ioDispatcher) {
                val bytes = appContext.contentResolver.openInputStream(uri)?.use { input ->
                    readLimited(input)
                } ?: return@withContext emptyList()

                val json = if (BackupCrypto.isEncrypted(bytes)) {
                    val key = passphrase?.takeIf { it.isNotEmpty() }
                        ?: throw BackupCrypto.PassphraseRequiredException()
                    BackupCrypto.decrypt(bytes, key)
                } else {
                    bytes
                }
                adapter.fromJson(Buffer().write(json)) ?: emptyList()
            }
        }.onSuccess { profiles ->
            insertProfiles(profiles)
        }
    }

    /** Refuses files over [MAX_IMPORT_BYTES] before parsing anything. */
    private fun readLimited(input: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val chunk = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(chunk)
            if (read < 0) break
            out.write(chunk, 0, read)
            if (out.size() > MAX_IMPORT_BYTES) throw IOException("Backup file is too large")
        }
        return out.toByteArray()
    }

    override suspend fun export(uri: Uri, passphrase: CharArray?): Result<List<Profile>> {
        val profiles = getProfiles()

        val adapter = moshi.adapter<List<Profile>>(
            Types.newParameterizedType(List::class.java, Profile::class.java)
        ).indent("  ")

        return runCatching {
            withContext(ioDispatcher) {
                val json = Buffer().also { adapter.toJson(it, profiles) }.readByteArray()
                val content = if (passphrase != null && passphrase.isNotEmpty()) {
                    BackupCrypto.encrypt(json, passphrase).also { json.fill(0) }
                } else {
                    json
                }
                appContext.contentResolver.openOutputStream(uri, "wt")?.use { it.write(content) }
                    ?: throw IOException("Can't write to the chosen file")
            }
            profiles
        }
    }

    companion object {
        /** Far above any real backup; stops a huge file from exhausting memory. */
        const val MAX_IMPORT_BYTES = 50 * 1024 * 1024
    }
}
