package com.dantelin.healthjournal.ios

import app.cash.sqldelight.driver.native.NativeSqliteDriver
import co.touchlab.sqliter.DatabaseConfiguration
import co.touchlab.sqliter.JournalMode
import co.touchlab.sqliter.NO_VERSION_CHECK
import com.dantelin.healthjournal.data.NewAttachment
import com.dantelin.healthjournal.data.RecordDraft
import com.dantelin.healthjournal.data.UserError
import com.dantelin.healthjournal.i18n.En
import kotlinx.coroutines.runBlocking
import kotlinx.io.Buffer
import kotlinx.io.buffered
import kotlinx.io.readByteArray
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Backup files and old-server import on throw-away databases with synthetic data only. */
class TransferTest {
    private fun pdf(size: Int) = "%PDF-1.7\n".encodeToByteArray() + ByteArray(size) { (it % 251).toByte() }

    private fun source(bytes: ByteArray) = Buffer().apply { write(bytes) }

    @Test
    fun backupRoundTrip() = runBlocking {
        val repo = testRepository()
        repo.saveMember(null, "Kid", "Daughter", "2024-01-01", "synthetic note")
        val memberId = repo.allMembersNow().single().id
        val document = pdf(2_500_000) // spans three 1 MB chunks
        repo.saveRecord(
            null,
            RecordDraft(memberId, "", "2026-12-01T08:30", "38.5", "咳嗽\nat night", sleepTime = "21:00–06:30"),
            listOf(NewAttachment("report.pdf", document)),
            emptySet(),
        )
        repo.saveRecord(null, RecordDraft(memberId, "", "2026-12-02T09:00", "37.0"), emptyList(), emptySet())

        val out = Buffer()
        assertEquals(Triple(1, 2, 1), BackupCodec.export(repo, "secret-pass", out))
        val bytes = out.readByteArray()

        val wrong = assertFailsWith<UserError> { BackupCodec.import(testRepository(), "not-the-password", source(bytes)) }
        assertEquals(En.errBackupPassword, wrong.text(En))
        val cut = assertFailsWith<UserError> { BackupCodec.import(testRepository(), "secret-pass", source(bytes.copyOf(bytes.size - 100))) }
        assertEquals(En.errBackupIncomplete, cut.text(En))
        val notBackup = assertFailsWith<UserError> { BackupCodec.import(testRepository(), "x", source(document)) }
        assertEquals(En.errNotBackup, notBackup.text(En))

        val target = testRepository()
        assertEquals(ImportCounts(2, 1, 0, 1), BackupCodec.import(target, "secret-pass", source(bytes)))
        assertEquals(ImportCounts(0, 0, 2, 1), BackupCodec.import(target, "secret-pass", source(bytes)))
        val copied = target.allRecordsNow().sortedBy { it.occurred }
        assertEquals("咳嗽\nat night", copied[0].symptoms)
        assertEquals("21:00–06:30", copied[0].sleep_time)
        val file = target.attachmentsNow(copied[0].id).single()
        assertEquals("report.pdf", file.filename)
        assertContentEquals(document, target.readFile(file.file_key))
    }

    @Test
    fun readsBackupFromReferenceTool() {
        val repo = testRepository()
        assertEquals(ImportCounts(2, 2, 0, 2), BackupCodec.import(repo, FIXTURE_PASSWORD, source(FIXTURE)))
        assertEquals(listOf("测试小孩", "Test Adult"), repo.allMembersNow().map { it.name })
        val record = repo.allRecordsNow().single { it.uid == "fixture-1" }
        assertEquals("发烧、咳嗽\n夜里咳", record.symptoms)
        val files = repo.attachmentsNow(record.id)
        assertEquals(listOf("化验单.pdf", "photo.png"), files.map { it.filename })
        val pdf = "%PDF-1.4\n".encodeToByteArray() + ByteArray(3000) { ((it * 7) % 256).toByte() }
        assertContentEquals(pdf, repo.readFile(files[0].file_key))
    }

    @Test
    fun importsOldServerDatabase() = runBlocking {
        val dir = tempDir()
        val server = NativeSqliteDriver(
            DatabaseConfiguration(
                name = "health.sqlite3", version = NO_VERSION_CHECK, create = {}, journalMode = JournalMode.DELETE,
                extendedConfig = DatabaseConfiguration.Extended(basePath = dir),
            ),
        )
        listOf(
            "CREATE TABLE users (id INTEGER PRIMARY KEY, username TEXT)",
            "CREATE TABLE family_members (id INTEGER PRIMARY KEY, name TEXT UNIQUE, relationship TEXT, birthday TEXT, notes TEXT)",
            """CREATE TABLE records (id INTEGER PRIMARY KEY, child TEXT, occurred TEXT, temperature TEXT, symptoms TEXT,
               medication TEXT, care TEXT, notes TEXT, sleep_time TEXT, created TEXT, updated TEXT, member_id INTEGER, version INTEGER)""",
            "CREATE TABLE attachments (id INTEGER PRIMARY KEY, record_id INTEGER, filename TEXT, content BLOB, created TEXT)",
            "INSERT INTO family_members VALUES (1, '小明', '儿子', '2023-05-05', '')",
            """INSERT INTO records VALUES (10, '小明', '2026-10-01T21:00', '38.9', '发烧', '', '', '', '入睡 21:30', '2026-10-01 21:01:00', '2026-10-01 21:01:00', 1, 1)""",
            """INSERT INTO records VALUES (11, '旧名字', '2026-10-02T08:00', '', NULL, '', '', 'no member', '', '2026-10-02 08:00:00', '2026-10-02 08:00:00', NULL, 1)""",
        ).forEach { server.execute(null, it, 0) }
        val blob = pdf(40_000)
        server.execute(null, "INSERT INTO attachments VALUES (5, 10, 'scan.pdf', ?, '2026-10-01')", 1) { bindBytes(0, blob) }
        server.close()

        val repo = testRepository()
        assertEquals(ImportCounts(2, 1, 0, 1), ServerImport.import(repo, dir, "health.sqlite3"))
        assertEquals(ImportCounts(0, 0, 2, 1), ServerImport.import(repo, dir, "health.sqlite3"))
        assertEquals(setOf("小明", "旧名字"), repo.allMembersNow().map { it.name }.toSet())
        val record = repo.allRecordsNow().single { it.uid == "server-10-2026-10-01 21:01:00" }
        assertEquals("入睡 21:30", record.sleep_time)
        assertContentEquals(blob, repo.readFile(repo.attachmentsNow(record.id).single().file_key))

        val notSqlite = tempDir()
        kotlinx.io.files.SystemFileSystem.sink(kotlinx.io.files.Path("$notSqlite/x.sqlite3")).buffered().use { sink ->
            sink.write("hello, not a database".encodeToByteArray())
        }
        val failure = assertFailsWith<UserError> { ServerImport.import(repo, notSqlite, "x.sqlite3") }
        assertTrue(failure.text(En) == En.errNotSqlite)
    }
}
