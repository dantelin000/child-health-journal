package com.dantelin.healthjournal.ui

import com.dantelin.healthjournal.data.NewAttachment
import com.dantelin.healthjournal.i18n.AppLanguage

/** Things only the phone's own system can do; Android implements it now, iOS later. */
interface PlatformActions {
    /** Lets the user pick PDF or image files. */
    suspend fun pickFiles(): List<NewAttachment>

    /** Opens the camera; null when cancelled. */
    suspend fun takePhoto(): NewAttachment?

    /** Shows a decrypted document in another app (viewer). */
    fun openAttachment(filename: String, bytes: ByteArray)

    /** Writes an encrypted backup file to a place the user chooses. Returns a summary, or null if cancelled. */
    suspend fun exportBackup(password: String): String?

    /** Reads an encrypted backup file chosen by the user and merges it. Returns a summary, or null if cancelled. */
    suspend fun importBackup(password: String): String?

    /** Imports the web version's SQLite database file. Returns a summary, or null if cancelled. */
    suspend fun importServerDatabase(): String?

    /** True when the phone has a screen lock, so the app lock can be used. */
    val lockSupported: Boolean

    var lockEnabled: Boolean

    /** The language chosen in Settings; SYSTEM follows the phone. */
    var language: AppLanguage
}
