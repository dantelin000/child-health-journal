package com.dantelin.healthjournal.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.dantelin.healthjournal.db.HealthDb
import com.dantelin.healthjournal.domain.nowStamp
import com.dantelin.healthjournal.domain.parseOccurred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlin.random.Random

fun newKey(): String = Random.nextBytes(16).joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }

class Repository(private val db: HealthDb, private val store: AttachmentStore) {
    private val q get() = db.healthQueries

    val members: Flow<List<Member>> = q.allMembers { id, name, relationship, birthday, notes ->
        Member(id, name, relationship, birthday, notes)
    }.asFlow().mapToList(Dispatchers.Default)

    val records: Flow<List<RecordItem>> = q.allRecords { id, uid, memberId, child, occurred, temperature, symptoms,
                                                         medication, care, notes, sleepTime, created, updated,
                                                         memberName, attachmentCount, attachmentNames ->
        RecordItem(
            id, uid, memberId, child, memberName ?: child, occurred, temperature, symptoms, medication, care,
            notes, sleepTime, created, updated, attachmentCount, attachmentNames ?: "",
        )
    }.asFlow().mapToList(Dispatchers.Default)

    suspend fun member(id: Long): Member? = io {
        q.memberById(id).executeAsOneOrNull()?.let { Member(it.id, it.name, it.relationship, it.birthday, it.notes) }
    }

    suspend fun saveMember(id: Long?, name: String, relationship: String, birthday: String, notes: String) = io {
        val cleanName = name.trim()
        if (cleanName.isEmpty() || cleanName.length > 100) throw UserError { it.errMemberName }
        if (relationship.length > 100) throw UserError { it.errRelationship }
        if (notes.length > 2000) throw UserError { it.errHealthNotes }
        val other = q.memberByName(cleanName).executeAsOneOrNull()
        if (other != null && other.id != id) throw UserError { it.errMemberExists(cleanName) }
        if (id == null) q.insertMember(cleanName, relationship.trim(), birthday, notes.trim())
        else q.updateMember(cleanName, relationship.trim(), birthday, notes.trim(), id)
    }

    suspend fun deleteMember(id: Long) = io {
        if (q.memberRecordCount(id).executeAsOne() > 0) throw UserError { it.errMemberHasRecords }
        q.deleteMember(id)
    }

    suspend fun record(id: Long): RecordItem? = io {
        val r = q.recordById(id).executeAsOneOrNull() ?: return@io null
        val name = r.member_id?.let { q.memberById(it).executeAsOneOrNull()?.name } ?: r.child
        RecordItem(
            r.id, r.uid, r.member_id, r.child, name, r.occurred, r.temperature, r.symptoms, r.medication,
            r.care, r.notes, r.sleep_time, r.created, r.updated, 0, "",
        )
    }

    suspend fun latestRecordId(): Long? = io { q.latestRecord().executeAsOneOrNull()?.id }

    suspend fun attachments(recordId: Long): List<AttachmentItem> = io {
        q.attachmentsForRecord(recordId).executeAsList().map {
            AttachmentItem(it.id, it.record_id, it.filename, it.size, it.file_key)
        }
    }

    suspend fun readAttachment(item: AttachmentItem): ByteArray = io { store.read(item.fileKey) }

    /** Saves a record and its new documents together; files of a failed save are removed again. */
    suspend fun saveRecord(
        id: Long?,
        draft: RecordDraft,
        added: List<NewAttachment>,
        removed: Set<Long>,
    ): Long = io {
        if (parseOccurred(draft.occurred) == null) throw UserError { it.errOccurred }
        val member = draft.memberId?.let { q.memberById(it).executeAsOneOrNull() }
        if (draft.memberId != null && member == null) throw UserError { it.errChooseMember }
        if (member == null && (id == null || draft.child.isBlank())) throw UserError { it.errChooseMember }
        val texts = listOf(draft.temperature, draft.symptoms, draft.medication, draft.care, draft.notes, draft.sleepTime)
        if (texts.any { it.length > 4000 }) throw UserError { it.errFieldTooLong }
        val existing = id?.let { q.attachmentCount(it).executeAsOne() } ?: 0L
        if (existing - removed.size + added.size > MAX_RECORD_ATTACHMENTS) {
            throw UserError { it.errTooManyFiles }
        }
        val now = nowStamp()
        val written = added.map { newKey() to it }
        val removedKeys = mutableListOf<String>()
        try {
            written.forEach { (key, file) -> store.write(key, file.bytes) }
            val child = member?.name ?: draft.child
            val savedId = db.transactionWithResult {
                val recordId = if (id == null) {
                    q.insertRecord(
                        newKey(), member?.id, child, draft.occurred, draft.temperature.trim(), draft.symptoms,
                        draft.medication.trim(), draft.care.trim(), draft.notes.trim(), draft.sleepTime, now, now,
                    )
                    q.lastId().executeAsOne()
                } else {
                    q.updateRecord(
                        member?.id, child, draft.occurred, draft.temperature.trim(), draft.symptoms,
                        draft.medication.trim(), draft.care.trim(), draft.notes.trim(), draft.sleepTime, now, id,
                    )
                    id
                }
                q.attachmentsForRecord(recordId).executeAsList().filter { it.id in removed }.forEach {
                    q.deleteAttachment(it.id)
                    removedKeys += it.file_key
                }
                written.forEach { (key, file) ->
                    q.insertAttachment(recordId, file.filename, file.bytes.size.toLong(), key, now)
                }
                recordId
            }
            removedKeys.forEach { runCatching { store.delete(it) } }
            savedId
        } catch (failure: Throwable) {
            written.forEach { (key, _) -> runCatching { store.delete(key) } }
            throw failure
        }
    }

    suspend fun deleteRecord(id: Long) = io {
        val keys = q.attachmentsForRecord(id).executeAsList().map { it.file_key }
        db.transaction {
            q.deleteAttachmentsForRecord(id)
            q.deleteRecord(id)
        }
        keys.forEach { runCatching { store.delete(it) } }
    }

    // ---- Transfer (backup files and the old server database) ----

    /** Finds a family member by name, creating it when missing. Existing details are kept. */
    fun importMember(name: String, relationship: String, birthday: String, notes: String): Long {
        val clean = name.trim().take(100).ifEmpty { "未命名" }
        // One transaction, so last_insert_rowid() is read on the connection that inserted
        // (the iOS driver reads outside transactions on a separate connection).
        return db.transactionWithResult {
            q.memberByName(clean).executeAsOneOrNull()?.id ?: run {
                q.insertMember(clean, relationship.take(100), birthday, notes.take(2000))
                q.lastId().executeAsOne()
            }
        }
    }

    fun hasRecord(uid: String): Boolean = q.recordIdByUid(uid).executeAsOneOrNull() != null

    /** Inserts one transferred record with its documents. Returns false when it was already here. */
    fun importRecord(
        uid: String,
        memberId: Long?,
        child: String,
        fields: RecordDraft,
        created: String,
        updated: String,
        files: List<Pair<String, () -> ByteArray>>,
    ): Boolean {
        if (hasRecord(uid)) return false
        val written = mutableListOf<Pair<String, Pair<String, Long>>>()
        try {
            files.forEach { (name, bytes) ->
                val data = bytes()
                val key = newKey()
                store.write(key, data)
                written += key to (name to data.size.toLong())
            }
            db.transaction {
                q.insertRecord(
                    uid, memberId, child, fields.occurred, fields.temperature, fields.symptoms, fields.medication,
                    fields.care, fields.notes, fields.sleepTime, created, updated,
                )
                val recordId = q.lastId().executeAsOne()
                written.forEach { (key, meta) -> q.insertAttachment(recordId, meta.first, meta.second, key, created) }
            }
            return true
        } catch (failure: Throwable) {
            written.forEach { runCatching { store.delete(it.first) } }
            throw failure
        }
    }

    fun allMembersNow(): List<Member> =
        q.allMembers().executeAsList().map { Member(it.id, it.name, it.relationship, it.birthday, it.notes) }

    fun allRecordsNow() = q.allRecords().executeAsList()

    fun attachmentsNow(recordId: Long) = q.attachmentsForRecord(recordId).executeAsList()

    fun readFile(key: String): ByteArray = store.read(key)

    private suspend fun <T> io(block: suspend () -> T): T = withContext(Dispatchers.Default) { block() }
}
