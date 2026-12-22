package com.dantelin.healthjournal.ios

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlCursor
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.native.NativeSqliteDriver
import co.touchlab.sqliter.DatabaseConfiguration
import co.touchlab.sqliter.JournalMode
import co.touchlab.sqliter.NO_VERSION_CHECK
import com.dantelin.healthjournal.data.RecordDraft
import com.dantelin.healthjournal.data.Repository
import com.dantelin.healthjournal.data.UserError
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readByteArray

/** Reads the web version's SQLite database (health.sqlite3 or a daily backup snapshot), from a private copy. */
internal object ServerImport {
    fun import(repository: Repository, dir: String, fileName: String): ImportCounts {
        val header = SystemFileSystem.source(Path("$dir/$fileName")).buffered().use { source ->
            if (source.request(16)) source.readByteArray(16) else ByteArray(0)
        }
        if (!header.decodeToString().startsWith("SQLite format 3")) throw UserError { it.errNotSqlite }
        val driver = try {
            NativeSqliteDriver(
                DatabaseConfiguration(
                    name = fileName,
                    version = NO_VERSION_CHECK,
                    create = {},
                    journalMode = JournalMode.DELETE,
                    extendedConfig = DatabaseConfiguration.Extended(basePath = dir),
                ),
            )
        } catch (failure: Exception) {
            throw UserError { it.errOpenDb(failure.message ?: "") }
        }
        try {
            return read(repository, driver)
        } finally {
            driver.close()
        }
    }

    private fun read(repository: Repository, source: SqlDriver): ImportCounts {
        val tables = source.strings("SELECT name FROM sqlite_master WHERE type='table'").toSet()
        if ("records" !in tables) throw UserError { it.errNoRecordsTable }
        val recordColumns = source.strings("SELECT name FROM pragma_table_info('records')").toSet()

        val members = mutableMapOf<Long, Long>()
        if ("family_members" in tables) {
            source.rows("SELECT id, name, relationship, birthday, notes FROM family_members ORDER BY id") { c ->
                c.getLong(0)!! to listOf(c.text(1), c.text(2), c.text(3), c.text(4))
            }.forEach { (id, m) -> members[id] = repository.importMember(m[0], m[1], m[2], m[3]) }
        }

        val sleep = if ("sleep_time" in recordColumns) "sleep_time" else "''"
        val member = if ("member_id" in recordColumns) "member_id" else "NULL"
        var added = 0
        var skipped = 0
        var documents = 0
        val records = source.rows(
            """SELECT id, child, occurred, temperature, symptoms, medication, care, notes, $sleep,
               created, updated, $member FROM records ORDER BY id""",
        ) { c -> List(11) { c.text(it) } + listOf(c.getLong(11)?.toString() ?: "") }
        records.forEach { c ->
            val serverId = c[0].toLong()
            val created = c[9]
            val uid = "server-$serverId-$created"
            if (repository.hasRecord(uid)) { skipped++; return@forEach }
            val child = c[1]
            val localMember = c[11].toLongOrNull()?.let { members[it] }
            val memberId = localMember ?: repository.importMember(child, "", "", "")
            val attachments = if ("attachments" in tables) {
                source.rows("SELECT id, filename FROM attachments WHERE record_id = $serverId ORDER BY id") { a ->
                    a.getLong(0)!! to a.text(1)
                }
            } else emptyList()
            repository.importRecord(
                uid = uid,
                memberId = memberId,
                child = child,
                fields = RecordDraft(memberId, child, c[2], c[3], c[4], c[5], c[6], c[7], c[8]),
                created = created,
                updated = c[10],
                files = attachments.map { (id, name) ->
                    name to { source.rows("SELECT content FROM attachments WHERE id = $id") { it.getBytes(0) ?: ByteArray(0) }.single() }
                },
            )
            added++
            documents += attachments.size
        }
        return ImportCounts(added, documents, skipped, members.size)
    }

    private fun <T> SqlDriver.rows(sql: String, map: (SqlCursor) -> T): List<T> =
        executeQuery(null, sql, { cursor ->
            val out = mutableListOf<T>()
            while (cursor.next().value) out += map(cursor)
            QueryResult.Value(out)
        }, 0).value

    private fun SqlDriver.strings(sql: String) = rows(sql) { it.getString(0) ?: "" }

    private fun SqlCursor.text(index: Int): String = getString(index) ?: ""
}
