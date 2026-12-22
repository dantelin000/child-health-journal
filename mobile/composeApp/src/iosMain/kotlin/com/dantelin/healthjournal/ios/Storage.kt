@file:OptIn(ExperimentalForeignApi::class)

package com.dantelin.healthjournal.ios

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.native.NativeSqliteDriver
import co.touchlab.sqliter.DatabaseConfiguration
import com.dantelin.healthjournal.data.AttachmentStore
import com.dantelin.healthjournal.data.Repository
import com.dantelin.healthjournal.db.HealthDb
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSNumber
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUserDomainMask
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.writeToFile

internal fun applicationSupportDir(): String =
    NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).first() as String

internal fun ensureDir(path: String) {
    NSFileManager.defaultManager.createDirectoryAtPath(path, withIntermediateDirectories = true, attributes = null, error = null)
}

internal fun fileExists(path: String) = NSFileManager.defaultManager.fileExistsAtPath(path)

internal fun removePath(path: String) {
    if (fileExists(path)) NSFileManager.defaultManager.removeItemAtPath(path, error = null)
}

/** Keeps a folder out of iCloud and computer backups; records move only through the app's own backup file. */
internal fun excludeFromBackup(path: String) {
    NSURL.fileURLWithPath(path).setResourceValue(NSNumber(bool = true), forKey = NSURLIsExcludedFromBackupKey, error = null)
}

/** Reads one value from the first row, or null. */
internal fun SqlDriver.queryString(sql: String): String? =
    executeQuery(null, sql, { cursor ->
        QueryResult.Value(if (cursor.next().value) cursor.getString(0) else null)
    }, 0).value

/**
 * Opens the SQLCipher-encrypted database and the encrypted document folder.
 * [name] separates the app's real data ("main") from the launch self-test ("selftest").
 */
internal class IosStorage(val name: String = "main") {
    val dir = applicationSupportDir() + "/HealthJournal" + (if (name == "main") "" else "-$name")
    private val dbName = "health.db"

    fun open(requireCipher: Boolean = true): Repository {
        ensureDir(dir)
        excludeFromBackup(dir)
        val hasData = fileExists("$dir/$dbName")
        val master = DeviceKeys.master(name, mayCreate = !hasData)
        val dbKey = DeviceKeys.derive(master, "database")
        val fileKey = DeviceKeys.derive(master, "documents")
        master.fill(0)
        val driver = NativeSqliteDriver(HealthDb.Schema, dbName, onConfiguration = { config ->
            config.copy(
                extendedConfig = config.extendedConfig.copy(foreignKeyConstraints = true, basePath = dir),
                // A 64-hex-digit x'..' key is used as the raw 256-bit SQLCipher key.
                encryptionConfig = DatabaseConfiguration.Encryption(key = "x'${dbKey.toHex()}'"),
            )
        })
        dbKey.fill(0)
        if (requireCipher) {
            // Refuse to keep records in a plain database if SQLCipher is not linked into the app.
            val version = runCatching { driver.queryString("PRAGMA cipher_version") }.getOrNull()
            if (version.isNullOrBlank()) {
                driver.close()
                error("SQLCipher is not linked; refusing to store records unencrypted.")
            }
        }
        return Repository(HealthDb(driver), IosEncryptedFileStore("$dir/documents", fileKey))
    }

    /** Removes this storage and its key (only used for the self-test). */
    fun destroy() {
        removePath(dir)
        DeviceKeys.delete(name)
    }
}

/** Each document is one file: 12-byte nonce + AES-256-GCM ciphertext; the file name is bound as AAD (same as Android). */
internal class IosEncryptedFileStore(private val dir: String, keyBytes: ByteArray) : AttachmentStore {
    private val gcm = Gcm(keyBytes)

    init {
        ensureDir(dir)
    }

    private fun path(key: String): String {
        require(key.matches(Regex("[0-9a-f]{32}"))) { "bad key" }
        return "$dir/$key"
    }

    override fun write(key: String, bytes: ByteArray) {
        val nonce = secureRandom(12)
        val data = (nonce + gcm.seal(nonce, bytes, key.encodeToByteArray())).toNSData()
        check(data.writeToFile(path(key), atomically = true)) { "无法保存病例单文件。" }
    }

    override fun read(key: String): ByteArray {
        val data = NSData.dataWithContentsOfFile(path(key))?.toByteArray() ?: error("病例单文件不见了。")
        return gcm.open(data.copyOfRange(0, 12), data.copyOfRange(12, data.size), key.encodeToByteArray())
    }

    override fun delete(key: String) {
        removePath(path(key))
    }
}
