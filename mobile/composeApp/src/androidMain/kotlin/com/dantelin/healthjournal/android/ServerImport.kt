package com.dantelin.healthjournal.android

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.dantelin.healthjournal.data.RecordDraft
import com.dantelin.healthjournal.data.Repository
import com.dantelin.healthjournal.data.UserError
import java.io.ByteArrayOutputStream
import java.io.File

/** Reads the web version's SQLite database (health.sqlite3 or a daily backup snapshot). */
object ServerImport {
    private const val READ_CHUNK = 1024 * 1024 // stays below Android's 2 MB cursor window

    fun import(repository: Repository, file: File): String {
        val header = file.inputStream().use { input -> ByteArray(16).also { input.read(it) } }
        if (!header.decodeToString().startsWith("SQLite format 3")) throw UserError("这不是 SQLite 数据库文件。")
        val db = try {
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY)
        } catch (failure: Exception) {
            throw UserError("打不开这个数据库文件：${failure.message}")
        }
        db.use { source ->
            val tables = source.strings("SELECT name FROM sqlite_master WHERE type='table'").toSet()
            if ("records" !in tables) throw UserError("这个数据库里没有健康记录表，请确认选的是 health.sqlite3。")
            val recordColumns = source.strings("SELECT name FROM pragma_table_info('records')").toSet()

            val members = mutableMapOf<Long, Long>()
            if ("family_members" in tables) {
                source.rawQuery("SELECT id, name, relationship, birthday, notes FROM family_members ORDER BY id", null).use { c ->
                    while (c.moveToNext()) {
                        members[c.getLong(0)] = repository.importMember(c.text(1), c.text(2), c.text(3), c.text(4))
                    }
                }
            }

            val sleep = if ("sleep_time" in recordColumns) "sleep_time" else "''"
            val member = if ("member_id" in recordColumns) "member_id" else "NULL"
            var added = 0
            var skipped = 0
            var documents = 0
            source.rawQuery(
                """SELECT id, child, occurred, temperature, symptoms, medication, care, notes, $sleep,
                   created, updated, $member FROM records ORDER BY id""",
                null,
            ).use { c ->
                while (c.moveToNext()) {
                    val serverId = c.getLong(0)
                    val created = c.text(9)
                    val uid = "server-$serverId-$created"
                    if (repository.hasRecord(uid)) { skipped++; continue }
                    val child = c.text(1)
                    val localMember = if (c.isNull(11)) null else members[c.getLong(11)]
                    val memberId = localMember ?: repository.importMember(child, "", "", "")
                    val attachments = if ("attachments" in tables) {
                        source.rawQuery(
                            "SELECT id, filename FROM attachments WHERE record_id = ? ORDER BY id",
                            arrayOf(serverId.toString()),
                        ).use { a -> buildList { while (a.moveToNext()) add(a.getLong(0) to a.text(1)) } }
                    } else emptyList()
                    repository.importRecord(
                        uid = uid,
                        memberId = memberId,
                        child = child,
                        fields = RecordDraft(
                            memberId, child, c.text(2), c.text(3), c.text(4), c.text(5), c.text(6), c.text(7), c.text(8),
                        ),
                        created = created,
                        updated = c.text(10),
                        files = attachments.map { (id, name) -> name to { readBlob(source, id) } },
                    )
                    added++
                    documents += attachments.size
                }
            }
            return "从旧服务器导入了 $added 条记录、$documents 个病例单；$skipped 条之前已导入，已跳过。家人共 ${members.size} 位。"
        }
    }

    private fun readBlob(db: SQLiteDatabase, id: Long): ByteArray {
        val size = db.rawQuery("SELECT length(content) FROM attachments WHERE id = ?", arrayOf(id.toString())).use {
            it.moveToFirst(); it.getLong(0)
        }
        val out = ByteArrayOutputStream(size.toInt())
        var offset = 1L
        while (offset <= size) {
            db.rawQuery(
                "SELECT substr(content, ?, ?) FROM attachments WHERE id = ?",
                arrayOf(offset.toString(), READ_CHUNK.toString(), id.toString()),
            ).use { it.moveToFirst(); out.write(it.getBlob(0)) }
            offset += READ_CHUNK
        }
        return out.toByteArray()
    }

    private fun SQLiteDatabase.strings(sql: String): List<String> =
        rawQuery(sql, null).use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }

    private fun Cursor.text(index: Int): String = if (isNull(index)) "" else getString(index)
}
