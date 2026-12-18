package com.cosmos.unreddit.data.local.backup

import java.io.IOException
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Passphrase encryption for backup files (S-05).
 *
 * File layout (all integers big-endian):
 * ```
 * "STEALTH-BACKUP" (14 bytes) | version (1) | PBKDF2 iterations (4) | salt (16) | nonce (12)
 * | AES-256-GCM ciphertext + 16-byte tag
 * ```
 * The key is PBKDF2-HMAC-SHA256 of the passphrase (UTF-8) and salt. The header up to the
 * nonce is authenticated as associated data, so tampering with it fails decryption.
 *
 * PBKDF2 is implemented here on `HmacSHA256`, because Android only has
 * `PBKDF2WithHmacSHA256` from API 26 and the app supports API 24.
 */
object BackupCrypto {

    private val MAGIC = "STEALTH-BACKUP".toByteArray(Charsets.US_ASCII)
    private const val VERSION: Byte = 1
    const val DEFAULT_ITERATIONS = 600_000
    private const val MIN_ITERATIONS = 100_000
    private const val MAX_ITERATIONS = 10_000_000
    private const val SALT_SIZE = 16
    private const val NONCE_SIZE = 12
    private const val TAG_BITS = 128
    private const val HEADER_SIZE = 14 + 1 + 4 + SALT_SIZE + NONCE_SIZE

    class WrongPassphraseException : IOException("Wrong passphrase or damaged file")
    class PassphraseRequiredException : IOException("This backup is encrypted")
    class UnsupportedFormatException(message: String) : IOException(message)

    /** Whether [start] (the first bytes of a file) is an encrypted backup. */
    fun isEncrypted(start: ByteArray): Boolean =
        start.size >= MAGIC.size && MAGIC.indices.all { start[it] == MAGIC[it] }

    fun encrypt(
        plain: ByteArray,
        passphrase: CharArray,
        iterations: Int = DEFAULT_ITERATIONS,
        random: SecureRandom = SecureRandom()
    ): ByteArray {
        require(passphrase.isNotEmpty()) { "Empty passphrase" }
        val salt = ByteArray(SALT_SIZE).also(random::nextBytes)
        val nonce = ByteArray(NONCE_SIZE).also(random::nextBytes)
        val header = ByteBuffer.allocate(HEADER_SIZE)
            .put(MAGIC).put(VERSION).putInt(iterations).put(salt).put(nonce)
            .array()

        val key = deriveKey(passphrase, salt, iterations)
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonce))
                updateAAD(header)
            }
            return header + cipher.doFinal(plain)
        } finally {
            key.fill(0)
        }
    }

    fun decrypt(sealed: ByteArray, passphrase: CharArray): ByteArray {
        if (!isEncrypted(sealed) || sealed.size < HEADER_SIZE + TAG_BITS / 8) {
            throw UnsupportedFormatException("Not an encrypted Stealth backup")
        }
        val buffer = ByteBuffer.wrap(sealed)
        buffer.position(MAGIC.size)
        val version = buffer.get()
        if (version != VERSION) throw UnsupportedFormatException("Backup format version $version is newer than this app")
        val iterations = buffer.int
        if (iterations !in MIN_ITERATIONS..MAX_ITERATIONS) throw UnsupportedFormatException("Bad key parameters")
        val salt = ByteArray(SALT_SIZE).also { buffer.get(it) }
        val nonce = ByteArray(NONCE_SIZE).also { buffer.get(it) }

        val key = deriveKey(passphrase, salt, iterations)
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonce))
                updateAAD(sealed, 0, HEADER_SIZE)
            }
            return cipher.doFinal(sealed, HEADER_SIZE, sealed.size - HEADER_SIZE)
        } catch (e: AEADBadTagException) {
            throw WrongPassphraseException()
        } catch (e: GeneralSecurityException) {
            throw WrongPassphraseException()
        } finally {
            key.fill(0)
        }
    }

    /** PBKDF2-HMAC-SHA256 with a 32-byte output (one block), RFC 8018 §5.2. */
    internal fun deriveKey(passphrase: CharArray, salt: ByteArray, iterations: Int, length: Int = 32): ByteArray {
        val password = String(passphrase).toByteArray(Charsets.UTF_8)
        val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(password, "HmacSHA256")) }
        password.fill(0)

        val blocks = (length + 31) / 32
        val output = ByteArray(blocks * 32)
        for (block in 1..blocks) {
            mac.update(salt)
            mac.update(ByteBuffer.allocate(4).putInt(block).array())
            var u = mac.doFinal()
            val t = u.copyOf()
            repeat(iterations - 1) {
                u = mac.doFinal(u)
                for (i in t.indices) t[i] = (t[i].toInt() xor u[i].toInt()).toByte()
            }
            t.copyInto(output, (block - 1) * 32)
        }
        return output.copyOf(length)
    }
}
