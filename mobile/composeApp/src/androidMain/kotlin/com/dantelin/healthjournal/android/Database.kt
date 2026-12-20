package com.dantelin.healthjournal.android

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.dantelin.healthjournal.data.Repository
import com.dantelin.healthjournal.db.HealthDb
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.io.File

/** Opens the SQLCipher-encrypted database and the encrypted document folder. */
object Storage {
    @Volatile private var repository: Repository? = null

    fun repository(context: Context): Repository = repository ?: synchronized(this) {
        repository ?: create(context.applicationContext).also { repository = it }
    }

    private fun create(context: Context): Repository {
        System.loadLibrary("sqlcipher")
        val master = DeviceKeys.master(context)
        val passphrase = DeviceKeys.derive(master, "database")
        val fileKey = DeviceKeys.derive(master, "documents")
        master.fill(0)
        val driver = AndroidSqliteDriver(
            schema = HealthDb.Schema,
            context = context,
            name = "health.db",
            factory = SupportOpenHelperFactory(passphrase),
            callback = object : AndroidSqliteDriver.Callback(HealthDb.Schema) {
                override fun onConfigure(db: SupportSQLiteDatabase) {
                    db.setForeignKeyConstraintsEnabled(true)
                }
            },
            useNoBackupDirectory = true,
        )
        val db = HealthDb(driver)
        return Repository(db, EncryptedFileStore(File(context.noBackupFilesDir, "documents"), fileKey))
    }
}
