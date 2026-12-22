package com.dantelin.healthjournal.ios

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** Expected values were computed with Python's hashlib / cryptography (same algorithms as Android's javax). */
class CryptoTest {
    @Test
    fun aesGcmMatchesReference() {
        val gcm = Gcm(ByteArray(32) { it.toByte() })
        val nonce = ByteArray(12) { (100 + it).toByte() }
        val aad = "0123456789abcdef0123456789abcdef".encodeToByteArray()
        val plain = "病例单 test %PDF".encodeToByteArray()
        val sealed = gcm.seal(nonce, plain, aad)
        assertEquals("af8c5b82c762b313ab422b8da9114ad812864065cdcdbd1246c53aed01b4933ed92ee6", sealed.toHex())
        assertContentEquals(plain, gcm.open(nonce, sealed, aad))
        assertFailsWith<AuthenticationFailed> { gcm.open(nonce, sealed, "other".encodeToByteArray()) }
        sealed[3] = (sealed[3] + 1).toByte()
        assertFailsWith<AuthenticationFailed> { gcm.open(nonce, sealed, aad) }
    }

    @Test
    fun hmacAndPbkdf2MatchReference() {
        assertEquals(
            "9fdc85bb6929aee40a449260b7e097857fa0d95bc436867fa10ff11184bec438",
            Hashes.hmacSha256("master-key-bytes".encodeToByteArray(), "database".encodeToByteArray()).toHex(),
        )
        assertEquals(
            "c8e717b0790aa1f46f1f3b79a60e6d521b1c0a76bea81f1e1174c3051d0e8ca6",
            Hashes.pbkdf2Sha256("密码-pass", "saltsaltsaltsalt".encodeToByteArray(), 1000).toHex(),
        )
    }

    @Test
    fun randomBytesDiffer() {
        assertEquals(32, secureRandom(32).size)
        assertEquals(false, secureRandom(16).contentEquals(secureRandom(16)))
    }

    @Test
    fun documentStoreRoundTrip() {
        val store = IosEncryptedFileStore(tempDir(), ByteArray(32) { 7 })
        val key = "0123456789abcdef0123456789abcdef"
        val data = ByteArray(200_000) { (it % 13).toByte() }
        store.write(key, data)
        assertContentEquals(data, store.read(key))
        store.delete(key)
        assertFailsWith<IllegalStateException> { store.read(key) }
        assertFailsWith<IllegalArgumentException> { store.write("../escape", data) }
    }
}
