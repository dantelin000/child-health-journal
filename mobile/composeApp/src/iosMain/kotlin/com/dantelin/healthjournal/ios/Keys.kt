@file:OptIn(ExperimentalForeignApi::class)

package com.dantelin.healthjournal.ios

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFMutableDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFTypeRef
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.errSecItemNotFound
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecReturnData
import platform.Security.kSecValueData

/**
 * One random 32-byte master secret per install, kept in the iOS Keychain for this device only
 * (never synced to iCloud or put in backups). The database key and the document-file key are
 * derived from it, like the Android version does with its Keystore-wrapped secret.
 */
internal object DeviceKeys {
    private const val SERVICE = "com.dantelin.healthjournal.master"

    /** Returns the master secret for [account]; creates it only when [mayCreate] (no encrypted data yet). */
    fun master(account: String, mayCreate: Boolean): ByteArray {
        read(account)?.let { return it }
        check(mayCreate) { "设备密钥丢失，无法读取本机加密数据。" }
        val secret = secureRandom(32)
        add(account, secret)
        return read(account) ?: error("无法保存设备密钥。")
    }

    fun derive(master: ByteArray, purpose: String): ByteArray = Hashes.hmacSha256(master, purpose.encodeToByteArray())

    fun delete(account: String) {
        withQuery(account) { SecItemDelete(it) }
    }

    private fun read(account: String): ByteArray? = withQuery(account) { query ->
        CFDictionaryAddValue(query, kSecReturnData, kCFBooleanTrue)
        CFDictionaryAddValue(query, kSecMatchLimit, kSecMatchLimitOne)
        memScoped {
            val result = alloc<CFTypeRefVar>()
            when (val status = SecItemCopyMatching(query, result.ptr)) {
                errSecSuccess -> (CFBridgingRelease(result.value) as NSData).toByteArray()
                errSecItemNotFound -> null
                else -> error("Keychain read failed: $status")
            }
        }
    }

    private fun add(account: String, secret: ByteArray) {
        withQuery(account) { query ->
            val data = CFBridgingRetain(secret.toNSData())
            try {
                CFDictionaryAddValue(query, kSecValueData, data)
                CFDictionaryAddValue(query, kSecAttrAccessible, kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly)
                val status = SecItemAdd(query, null)
                check(status == errSecSuccess) { "Keychain write failed: $status" }
            } finally {
                CFRelease(data)
            }
        }
    }

    private fun <T> withQuery(account: String, block: (CFMutableDictionaryRef?) -> T): T {
        val query = CFDictionaryCreateMutable(null, 0, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)
        val service: CFTypeRef? = CFBridgingRetain(SERVICE)
        val name: CFTypeRef? = CFBridgingRetain(account)
        try {
            CFDictionaryAddValue(query, kSecClass, kSecClassGenericPassword)
            CFDictionaryAddValue(query, kSecAttrService, service)
            CFDictionaryAddValue(query, kSecAttrAccount, name)
            return block(query)
        } finally {
            CFRelease(service)
            CFRelease(name)
            CFRelease(query)
        }
    }
}
