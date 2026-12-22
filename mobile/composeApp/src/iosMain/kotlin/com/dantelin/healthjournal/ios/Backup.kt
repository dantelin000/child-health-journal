package com.dantelin.healthjournal.ios

import com.dantelin.healthjournal.data.RecordDraft
import com.dantelin.healthjournal.data.Repository
import com.dantelin.healthjournal.data.UserError
import com.dantelin.healthjournal.domain.nowStamp
import kotlinx.io.EOFException
import kotlinx.io.Sink
import kotlinx.io.Source
import kotlinx.io.readByteArray
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/*
 * Backup file (.chjbackup), byte-for-byte the same format as the Android version
 * (androidMain/.../android/Backup.kt), so a file moves freely between Android and iPhone:
 *   header  = "CHJBAK01" | int32 PBKDF2 iterations | 16-byte salt
 *   key     = PBKDF2-HMAC-SHA256(password, salt, iterations, 256 bit)
 *   chunks  = repeated: byte final(0/1) | int32 length | 12-byte nonce | AES-256-GCM ciphertext
 *             AAD = header | int64 chunk index | final byte; the last chunk has final = 1.
 *   plaintext = "CHJC" | int32 version | int32 json length | manifest JSON (UTF-8)
 *               | for every attachment in manifest order: int64 size | bytes | "END!"
 * All integers are big-endian.
 */

@Serializable
internal data class BackupMember(val name: String, val relationship: String, val birthday: String, val notes: String)

@Serializable
internal data class BackupAttachment(val filename: String, val size: Long)

@Serializable
internal data class BackupRecord(
    val uid: String,
    val member: String?,
    val child: String,
    val occurred: String,
    val temperature: String,
    val symptoms: String,
    val medication: String,
    val care: String,
    val notes: String,
    val sleepTime: String,
    val created: String,
    val updated: String,
    val attachments: List<BackupAttachment>,
)

@Serializable
internal data class BackupManifest(
    val format: Int = 1,
    val exportedAt: String,
    val members: List<BackupMember>,
    val records: List<BackupRecord>,
)

data class ImportCounts(val added: Int, val documents: Int, val skipped: Int, val members: Int)

private val MAGIC = "CHJBAK01".encodeToByteArray()
private const val ITERATIONS = 310_000
private const val CHUNK = 1024 * 1024
private const val MAX_ATTACHMENT = 64L * 1024 * 1024
private val json = Json { ignoreUnknownKeys = true }

private fun aad(header: ByteArray, index: Long, final: Boolean) = header + longBytes(index) + byteArrayOf(if (final) 1 else 0)

/** Collects plaintext and writes it out as encrypted 1 MB chunks. */
private class ChunkWriter(private val out: Sink, password: String) {
    private val salt = secureRandom(16)
    private val header = MAGIC + intBytes(ITERATIONS) + salt
    private val gcm = Gcm(Hashes.pbkdf2Sha256(password, salt, ITERATIONS))
    private val buffer = ByteArray(CHUNK)
    private var used = 0
    private var index = 0L

    init {
        out.write(header)
    }

    private fun emit(final: Boolean) {
        val nonce = secureRandom(12)
        val sealed = gcm.seal(nonce, buffer.copyOfRange(0, used), aad(header, index++, final))
        out.writeByte(if (final) 1 else 0)
        out.write(intBytes(sealed.size))
        out.write(nonce)
        out.write(sealed)
        used = 0
    }

    fun write(bytes: ByteArray) {
        var offset = 0
        while (offset < bytes.size) {
            if (used == CHUNK) emit(false) // only emit a full chunk once more data follows
            val n = minOf(bytes.size - offset, CHUNK - used)
            bytes.copyInto(buffer, used, offset, offset + n)
            used += n
            offset += n
        }
    }

    fun writeInt(value: Int) = write(intBytes(value))
    fun writeLong(value: Long) = write(longBytes(value))

    fun close() {
        emit(true)
        out.flush()
        out.close()
    }
}

/** Reads and checks encrypted chunks, handing out plaintext. */
private class ChunkReader(private val input: Source, password: String) {
    private val header: ByteArray
    private val gcm: Gcm
    private var plain = ByteArray(0)
    private var pos = 0
    private var index = 0L
    private var finished = false

    init {
        val magic = try { input.readByteArray(MAGIC.size) } catch (ignored: EOFException) { throw UserError { it.errNotBackup } }
        if (!magic.contentEquals(MAGIC)) throw UserError { it.errNotBackup }
        val iterationBytes = bytes(4)
        val iterations = iterationBytes.readInt(0)
        if (iterations !in 100_000..5_000_000) throw UserError { it.errBackupDamaged }
        val salt = bytes(16)
        header = magic + iterationBytes + salt
        gcm = Gcm(Hashes.pbkdf2Sha256(password, salt, iterations))
    }

    private fun bytes(count: Int): ByteArray =
        try { input.readByteArray(count) } catch (ignored: EOFException) { throw UserError { it.errBackupIncomplete } }

    private fun nextChunk(): Boolean {
        if (finished) return false
        if (input.exhausted()) throw UserError { it.errBackupIncomplete }
        val flag = bytes(1)[0].toInt()
        val length = bytes(4).readInt(0)
        if (flag !in 0..1 || length !in 16..(CHUNK + 16)) throw UserError { it.errBackupDamaged }
        val nonce = bytes(12)
        val sealed = bytes(length)
        plain = try {
            gcm.open(nonce, sealed, aad(header, index, flag == 1))
        } catch (ignored: AuthenticationFailed) {
            throw UserError { if (index == 0L) it.errBackupPassword else it.errBackupDamaged }
        }
        index++
        pos = 0
        if (flag == 1) {
            finished = true
            if (!input.exhausted()) throw UserError { it.errBackupDamaged }
        }
        return true
    }

    fun readFully(count: Int): ByteArray {
        val out = ByteArray(count)
        var filled = 0
        while (filled < count) {
            while (pos >= plain.size) if (!nextChunk()) throw UserError { it.errBackupIncomplete }
            val n = minOf(count - filled, plain.size - pos)
            plain.copyInto(out, filled, pos, pos + n)
            pos += n
            filled += n
        }
        return out
    }

    fun readInt() = readFully(4).readInt(0)
    fun readLong() = readFully(8).readLong(0)

    /** True when every chunk has been read and used up. */
    fun atEnd(): Boolean {
        while (pos >= plain.size) if (!nextChunk()) return true
        return false
    }

    fun close() = input.close()
}

internal object BackupCodec {
    /** Writes every member, record and document. Returns members / records / documents counts. */
    fun export(repository: Repository, password: String, target: Sink): Triple<Int, Int, Int> {
        val members = repository.allMembersNow()
        val rows = repository.allRecordsNow().sortedBy { it.id }
        val files = rows.associate { it.id to repository.attachmentsNow(it.id) }
        val manifest = BackupManifest(
            exportedAt = nowStamp(),
            members = members.map { BackupMember(it.name, it.relationship, it.birthday, it.notes) },
            records = rows.map { r ->
                BackupRecord(
                    uid = r.uid,
                    member = members.firstOrNull { it.id == r.member_id }?.name,
                    child = r.child, occurred = r.occurred, temperature = r.temperature, symptoms = r.symptoms,
                    medication = r.medication, care = r.care, notes = r.notes, sleepTime = r.sleep_time,
                    created = r.created, updated = r.updated,
                    attachments = files.getValue(r.id).map { BackupAttachment(it.filename, it.size) },
                )
            },
        )
        var count = 0
        val out = ChunkWriter(target, password)
        out.write("CHJC".encodeToByteArray())
        out.writeInt(1)
        val body = json.encodeToString(BackupManifest.serializer(), manifest).encodeToByteArray()
        out.writeInt(body.size)
        out.write(body)
        rows.forEach { r ->
            files.getValue(r.id).forEach { file ->
                val bytes = repository.readFile(file.file_key)
                out.writeLong(bytes.size.toLong())
                out.write(bytes)
                count++
            }
        }
        out.write("END!".encodeToByteArray())
        out.close()
        return Triple(members.size, rows.size, count)
    }

    /** Merges a backup into this phone. Records already here (same id) are skipped. */
    fun import(repository: Repository, password: String, source: Source): ImportCounts {
        val data = ChunkReader(source, password)
        try {
            if (!data.readFully(4).contentEquals("CHJC".encodeToByteArray())) throw UserError { it.errBackupDamaged }
            if (data.readInt() != 1) throw UserError { it.errBackupNewer }
            val length = data.readInt()
            if (length !in 2..(256 * 1024 * 1024)) throw UserError { it.errBackupDamaged }
            val manifest = try {
                json.decodeFromString(BackupManifest.serializer(), data.readFully(length).decodeToString())
            } catch (failure: UserError) {
                throw failure
            } catch (failure: Exception) {
                throw UserError { it.errBackupDamaged }
            }
            val memberIds = manifest.members.associate {
                it.name to repository.importMember(it.name, it.relationship, it.birthday, it.notes)
            }
            var added = 0
            var skipped = 0
            var documents = 0
            fun nextBytes(): ByteArray {
                val size = data.readLong()
                if (size !in 1..MAX_ATTACHMENT) throw UserError { it.errBackupDamaged }
                return data.readFully(size.toInt())
            }
            manifest.records.forEach { r ->
                if (repository.hasRecord(r.uid)) {
                    r.attachments.forEach { _ -> nextBytes() }
                    skipped++
                    return@forEach
                }
                val memberId = r.member?.let { memberIds[it] ?: repository.importMember(it, "", "", "") }
                repository.importRecord(
                    uid = r.uid,
                    memberId = memberId,
                    child = r.child,
                    fields = RecordDraft(
                        memberId, r.child, r.occurred, r.temperature, r.symptoms, r.medication, r.care, r.notes, r.sleepTime,
                    ),
                    created = r.created,
                    updated = r.updated,
                    files = r.attachments.map { a -> a.filename to { nextBytes() } },
                )
                added++
                documents += r.attachments.size
            }
            if (!data.readFully(4).contentEquals("END!".encodeToByteArray())) throw UserError { it.errBackupDamaged }
            if (!data.atEnd()) throw UserError { it.errBackupDamaged }
            return ImportCounts(added, documents, skipped, manifest.members.size)
        } finally {
            data.close()
        }
    }
}
