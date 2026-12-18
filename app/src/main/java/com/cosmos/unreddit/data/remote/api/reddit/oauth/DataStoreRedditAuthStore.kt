package com.cosmos.unreddit.data.remote.api.reddit.oauth

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.Moshi
import kotlinx.coroutines.flow.first
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Encrypts small secrets at rest. */
interface SecretCipher {
    fun encrypt(plain: ByteArray): ByteArray
    fun decrypt(sealed: ByteArray): ByteArray
}

/**
 * AES-256-GCM with a key that never leaves the Android Keystore. Data encrypted here
 * can't be read on another device, so a restored backup simply starts a new identity.
 */
class KeystoreSecretCipher(private val alias: String = DEFAULT_ALIAS) : SecretCipher {

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (keyStore.getKey(alias, null) as? SecretKey)?.let { return it }

        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).run {
            init(
                KeyGenParameterSpec.Builder(
                    alias,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
            generateKey()
        }
    }

    override fun encrypt(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
        return cipher.iv + cipher.doFinal(plain)
    }

    override fun decrypt(sealed: ByteArray): ByteArray {
        require(sealed.size > IV_SIZE) { "Sealed data is too short" }
        val cipher = Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, sealed, 0, IV_SIZE))
        }
        return cipher.doFinal(sealed, IV_SIZE, sealed.size - IV_SIZE)
    }

    companion object {
        private const val KEYSTORE = "AndroidKeyStore"
        private const val DEFAULT_ALIAS = "reddit_auth"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_SIZE = 12
        private const val TAG_BITS = 128
    }
}

/**
 * Stores the device identity and token in their own DataStore file, encrypted with
 * [cipher]. Anything that can't be read back (corrupt, or from another device) is
 * treated as missing.
 */
class DataStoreRedditAuthStore(
    private val dataStore: DataStore<Preferences>,
    private val cipher: SecretCipher,
    moshi: Moshi = Moshi.Builder().build()
) : RedditAuthStore {

    private val identityAdapter = moshi.adapter(DeviceIdentity::class.java)
    private val tokenAdapter = moshi.adapter(RedditToken::class.java)

    override suspend fun loadIdentity(): DeviceIdentity? = read(KEY_IDENTITY, identityAdapter)

    override suspend fun saveIdentity(identity: DeviceIdentity) =
        write(KEY_IDENTITY, identityAdapter.toJson(identity))

    override suspend fun loadToken(): RedditToken? = read(KEY_TOKEN, tokenAdapter)

    override suspend fun saveToken(token: RedditToken?) =
        write(KEY_TOKEN, token?.let { tokenAdapter.toJson(it) })

    private suspend fun <T> read(key: Preferences.Key<String>, adapter: JsonAdapter<T>): T? {
        val stored = dataStore.data.first()[key] ?: return null
        return try {
            val plain = cipher.decrypt(Base64.decode(stored, Base64.NO_WRAP))
            adapter.fromJson(plain.toString(Charsets.UTF_8))
        } catch (e: GeneralSecurityException) {
            null // Key gone (app data cleared, restored on another device).
        } catch (e: Exception) {
            null // Corrupt or outdated value; a new one is written on next save.
        }
    }

    private suspend fun write(key: Preferences.Key<String>, json: String?) {
        dataStore.edit { preferences ->
            if (json == null) {
                preferences.remove(key)
            } else {
                val sealed = cipher.encrypt(json.toByteArray(Charsets.UTF_8))
                preferences[key] = Base64.encodeToString(sealed, Base64.NO_WRAP)
            }
        }
    }

    companion object {
        /** File name of the DataStore; excluded from backups. */
        const val FILE_NAME = "reddit_auth"

        private val KEY_IDENTITY = stringPreferencesKey("identity")
        private val KEY_TOKEN = stringPreferencesKey("token")
    }
}
