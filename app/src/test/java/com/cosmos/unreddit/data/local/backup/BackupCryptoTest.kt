package com.cosmos.unreddit.data.local.backup

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BackupCryptoTest {

    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }

    /** Test vectors from RFC 7914 §11 (PBKDF2-HMAC-SHA256). */
    @Test
    fun pbkdf2MatchesRfc7914() {
        assertEquals(
            "55ac046e56e3089fec1691c22544b605f94185216dde0465e68b9d57c20dacbc" +
                "49ca9cccf179b645991664b39d77ef317c71b845b1e30bd509112041d3a19783",
            hex(BackupCrypto.deriveKey("passwd".toCharArray(), "salt".toByteArray(), 1, 64))
        )
        assertEquals(
            "4ddcd8f60b98be21830cee5ef22701f9641a4418d04c0414aeff08876b34ab56" +
                "a1d425a1225833549adb841b51c9b3176a272bdebba1d078478f62b397f33c8d",
            hex(BackupCrypto.deriveKey("Password".toCharArray(), "NaCl".toByteArray(), 80000, 64))
        )
    }

    private val json = """[{"name":"Default","subscriptions":[{"name":"pics"}]}]""".toByteArray()

    @Test
    fun roundTrip() {
        val sealed = BackupCrypto.encrypt(json, "correct horse".toCharArray(), iterations = 100_000)
        assertTrue(BackupCrypto.isEncrypted(sealed))
        assertFalse(String(sealed, Charsets.ISO_8859_1).contains("pics"))
        assertArrayEquals(json, BackupCrypto.decrypt(sealed, "correct horse".toCharArray()))
    }

    @Test
    fun wrongPassphraseAndTamperingAreDetected() {
        val sealed = BackupCrypto.encrypt(json, "right".toCharArray(), iterations = 100_000)
        try {
            BackupCrypto.decrypt(sealed, "wrong".toCharArray())
            fail()
        } catch (e: BackupCrypto.WrongPassphraseException) {
            // Expected.
        }

        val tampered = sealed.copyOf().also { it[it.size - 1] = (it[it.size - 1].toInt() xor 1).toByte() }
        try {
            BackupCrypto.decrypt(tampered, "right".toCharArray())
            fail()
        } catch (e: BackupCrypto.WrongPassphraseException) {
            // Expected.
        }

        // The header is authenticated too: lowering the iteration count is caught.
        val weakened = sealed.copyOf().also { it[17] = (it[17].toInt() xor 1).toByte() }
        try {
            BackupCrypto.decrypt(weakened, "right".toCharArray())
            fail()
        } catch (e: java.io.IOException) {
            // Expected: wrong passphrase or bad parameters.
        }
    }

    @Test
    fun plainJsonIsNotMistakenForEncrypted() {
        assertFalse(BackupCrypto.isEncrypted(json))
        try {
            BackupCrypto.decrypt(json, "x".toCharArray())
            fail()
        } catch (e: BackupCrypto.UnsupportedFormatException) {
            // Expected.
        }
    }

    @Test
    fun everyFileIsDifferent() {
        val a = BackupCrypto.encrypt(json, "p".toCharArray(), iterations = 100_000)
        val b = BackupCrypto.encrypt(json, "p".toCharArray(), iterations = 100_000)
        assertFalse(a.contentEquals(b))
    }
}
