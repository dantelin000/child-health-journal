package com.dantelin.healthjournal.android

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.dantelin.healthjournal.data.NewAttachment
import com.dantelin.healthjournal.data.RecordDraft
import com.dantelin.healthjournal.data.Repository
import com.dantelin.healthjournal.data.UserError
import com.dantelin.healthjournal.db.HealthDb
import com.dantelin.healthjournal.i18n.En
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Backup files and old-server import, on separate throw-away databases with synthetic data only. */
@RunWith(AndroidJUnit4::class)
class DataTransferTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun freshRepo(name: String): Repository {
        val dir = File(context.cacheDir, "test-$name-${System.nanoTime()}")
        val driver = AndroidSqliteDriver(HealthDb.Schema, context, null)
        return Repository(HealthDb(driver), EncryptedFileStore(dir, ByteArray(32) { it.toByte() }))
    }

    private fun pdf(size: Int) = "%PDF-1.7\n".toByteArray() + ByteArray(size) { (it % 251).toByte() }

    @Test
    fun backupRoundTrip() = runBlocking {
        val source = freshRepo("source")
        source.saveMember(null, "Kid", "Daughter", "2024-01-01", "synthetic note")
        val memberId = source.allMembersNow().single().id
        val document = pdf(1_500_000)
        source.saveRecord(
            null,
            RecordDraft(memberId, "", "2026-12-01T08:30", "38.5", "咳嗽\nat night", sleepTime = "21:00–06:30"),
            listOf(NewAttachment("report.pdf", document)),
            emptySet(),
        )
        source.saveRecord(null, RecordDraft(memberId, "", "2026-12-02T09:00", "37.0"), emptyList(), emptySet())

        val out = ByteArrayOutputStream()
        assertEquals(Triple(1, 2, 1), BackupCodec.export(source, "secret-pass", out))
        val bytes = out.toByteArray()

        val wrong = assertFailsWith<UserError> { BackupCodec.import(freshRepo("wrong"), "not-the-password", bytes.inputStream()) }
        assertEquals(En.errBackupPassword, wrong.text(En))

        val cut = assertFailsWith<UserError> {
            BackupCodec.import(freshRepo("cut"), "secret-pass", bytes.copyOf(bytes.size - 100).inputStream())
        }
        assertEquals(En.errBackupIncomplete, cut.text(En))

        val target = freshRepo("target")
        assertEquals(ImportCounts(2, 1, 0, 1), BackupCodec.import(target, "secret-pass", bytes.inputStream()))
        val again = BackupCodec.import(target, "secret-pass", bytes.inputStream())
        assertEquals(0, again.added)
        assertEquals(2, again.skipped)

        val record = target.allRecordsNow().first { it.occurred == "2026-12-01T08:30" }
        assertEquals("21:00–06:30", record.sleep_time)
        assertEquals("咳嗽\nat night", record.symptoms)
        val file = target.attachmentsNow(record.id).single()
        assertEquals("report.pdf", file.filename)
        assertContentEquals(document, target.readFile(file.file_key))
        assertEquals("Kid", target.allMembersNow().single().name)
    }

    @Test
    fun importsWebVersionDatabase() {
        val file = File(context.cacheDir, "server-test.sqlite3").also { it.delete() }
        val document = pdf(3_000_000) // larger than Android's 2 MB cursor window
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL("CREATE TABLE users (username TEXT PRIMARY KEY, password TEXT NOT NULL, generation INTEGER NOT NULL DEFAULT 0)")
            db.execSQL(
                """CREATE TABLE records (id INTEGER PRIMARY KEY, child TEXT NOT NULL, occurred TEXT NOT NULL,
                temperature TEXT, symptoms TEXT, medication TEXT, care TEXT, notes TEXT, created TEXT NOT NULL,
                updated TEXT NOT NULL, version INTEGER NOT NULL DEFAULT 1, sleep_time TEXT, member_id INTEGER)""",
            )
            db.execSQL(
                """CREATE TABLE family_members (id INTEGER PRIMARY KEY, name TEXT NOT NULL UNIQUE,
                relationship TEXT NOT NULL DEFAULT '', birthday TEXT NOT NULL DEFAULT '', notes TEXT NOT NULL DEFAULT '',
                version INTEGER NOT NULL DEFAULT 1)""",
            )
            db.execSQL(
                """CREATE TABLE attachments (id INTEGER PRIMARY KEY, record_id INTEGER NOT NULL, filename TEXT NOT NULL,
                size INTEGER NOT NULL, content BLOB NOT NULL, created TEXT NOT NULL)""",
            )
            db.execSQL("INSERT INTO family_members(id, name, relationship) VALUES (1, '合成家人A', '女儿'), (2, '合成家人B', '本人')")
            db.execSQL(
                """INSERT INTO records(id, child, occurred, temperature, symptoms, created, updated, member_id)
                VALUES (1, '合成家人A', '2026-11-01T08:00', '38.1', '低烧、咳嗽', 't1', 't1', 1)""",
            )
            db.execSQL(
                """INSERT INTO records(id, child, occurred, notes, sleep_time, created, updated, member_id)
                VALUES (2, '合成家人B', '2026-11-02T21:00', NULL, '21:30–06:45', 't2', 't2', 2)""",
            )
            db.execSQL(
                """INSERT INTO records(id, child, occurred, notes, created, updated, member_id)
                VALUES (3, '旧称呼', '2026-10-01T10:00', '合成备注', 't3', 't3', NULL)""",
            )
            db.insert("attachments", null, ContentValues().apply {
                put("record_id", 1); put("filename", "检查.pdf"); put("size", document.size)
                put("content", document); put("created", "t1")
            })
        }

        val repo = freshRepo("server")
        assertEquals(ImportCounts(3, 1, 0, 2), ServerImport.import(repo, file))
        val again = ServerImport.import(repo, file)
        assertEquals(0, again.added)
        assertEquals(3, again.skipped)

        val names = repo.allMembersNow().map { it.name }
        assertTrue(names.containsAll(listOf("合成家人A", "合成家人B", "旧称呼")))
        val first = repo.allRecordsNow().first { it.occurred == "2026-11-01T08:00" }
        val stored = repo.attachmentsNow(first.id).single()
        assertContentEquals(document, repo.readFile(stored.file_key))
        val second = repo.allRecordsNow().first { it.occurred == "2026-11-02T21:00" }
        assertEquals("", second.notes)
        assertEquals("21:30–06:45", second.sleep_time)

        val wrong = File(context.cacheDir, "not-a-db.sqlite3").apply { writeText("hello") }
        val error = assertFailsWith<UserError> { ServerImport.import(repo, wrong) }
        assertEquals(En.errNotSqlite, error.text(En))
    }
}
