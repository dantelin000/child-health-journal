@file:OptIn(ExperimentalForeignApi::class, DelicateCryptographyApi::class)

package com.dantelin.healthjournal.ios

import dev.whyoleg.cryptography.CryptographyProvider
import dev.whyoleg.cryptography.DelicateCryptographyApi
import dev.whyoleg.cryptography.algorithms.AES
import dev.whyoleg.cryptography.providers.openssl3.Openssl3
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UByteVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import platform.CoreCrypto.CCHmac
import platform.CoreCrypto.CCKeyDerivationPBKDF
import platform.CoreCrypto.kCCHmacAlgSHA256
import platform.CoreCrypto.kCCPBKDF2
import platform.CoreCrypto.kCCPRFHmacAlgSHA256
import platform.CoreCrypto.kCCSuccess

/** Thrown when AES-GCM authentication fails (wrong key or changed data). */
internal class AuthenticationFailed : Exception("authentication failed")

/** AES-256-GCM with a 12-byte nonce and 16-byte tag appended, like javax "AES/GCM/NoPadding". */
internal class Gcm(key: ByteArray) {
    private val cipher = CryptographyProvider.Openssl3.get(AES.GCM)
        .keyDecoder().decodeFromByteArrayBlocking(AES.Key.Format.RAW, key)
        .cipher()

    init {
        require(key.size == 32) { "AES-256 key expected" }
    }

    fun seal(nonce: ByteArray, plain: ByteArray, aad: ByteArray): ByteArray =
        cipher.encryptWithIvBlocking(nonce, plain, aad)

    fun open(nonce: ByteArray, sealed: ByteArray, aad: ByteArray): ByteArray =
        try {
            cipher.decryptWithIvBlocking(nonce, sealed, aad)
        } catch (failure: Throwable) {
            throw AuthenticationFailed()
        }
}

internal object Hashes {
    fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray {
        val out = ByteArray(32)
        val safeKey = if (key.isEmpty()) ByteArray(1) else key
        val safeData = if (data.isEmpty()) ByteArray(1) else data
        safeKey.usePinned { k ->
            safeData.usePinned { d ->
                out.usePinned { o ->
                    CCHmac(kCCHmacAlgSHA256, k.addressOf(0), key.size.convert(), d.addressOf(0), data.size.convert(), o.addressOf(0))
                }
            }
        }
        return out
    }

    /** PBKDF2-HMAC-SHA256 over the UTF-8 password, as Java's PBKDF2WithHmacSHA256 does. */
    fun pbkdf2Sha256(password: String, salt: ByteArray, iterations: Int, size: Int = 32): ByteArray {
        val out = ByteArray(size)
        val passwordBytes = password.encodeToByteArray()
        val status = salt.usePinned { s ->
            out.usePinned { o ->
                CCKeyDerivationPBKDF(
                    kCCPBKDF2,
                    password,
                    passwordBytes.size.convert(),
                    s.addressOf(0).reinterpret<UByteVar>(),
                    salt.size.convert(),
                    kCCPRFHmacAlgSHA256,
                    iterations.convert(),
                    o.addressOf(0).reinterpret<UByteVar>(),
                    size.convert(),
                )
            }
        }
        check(status == kCCSuccess) { "PBKDF2 failed: $status" }
        return out
    }
}
