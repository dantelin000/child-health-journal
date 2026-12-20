package com.dantelin.healthjournal.android

import com.dantelin.healthjournal.data.RecordDraft
import com.dantelin.healthjournal.data.Repository
import com.dantelin.healthjournal.data.UserError
import com.dantelin.healthjournal.domain.nowStamp
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/*
 * Backup file (.chjbackup), the same on Android and iOS:
 *   header  = "CHJBAK01" | int32 PBKDF2 iterations | 16-byte salt
 *   key     = PBKDF2-HMAC-SHA256(password, salt, iterations, 256 bit)
 *   chunks  = repeated: byte final(0/1) | int32 length | 12-byte nonce | AES-256-GCM ciphertext
 *             AAD = header | int64 chunk index | final byte; the last chunk has final = 1.
 *   plaintext = "CHJC" | int32 version | int32 json length | manifest JSON (UTF-8)
 *               | for every attachment in manifest order: int64 size | bytes | "END!"
 */

@Serializable
data class BackupMember(val name: String, val relationship: String, val birthday: String, val notes: String)

@Serializable
data class BackupAttachment(val filename: String, val size: Long)

@Serializable
data class BackupRecord(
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
data class BackupManifest(
    val format: Int = 1,
    val exportedAt: String,
    val members: List<BackupMember>,
    val records: List<BackupRecord>,
)

private val MAGIC = "CHJBAK01".toByteArray()
private const val ITERATIONS = 310_000
private const val CHUNK = 1024 * 1024
private const val MAX_ATTACHMENT = 64L * 1024 * 1024
private val json = Json { ignoreUnknownKeys = true }

private fun deriveKey(password: String, salt: ByteArray, iterations: Int): SecretKeySpec {
    val spec = PBEKeySpec(password.toCharArray(), salt, iterations, 256)
    val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    spec.clearPassword()
    return SecretKeySpec(bytes, "AES")
}

private fun aad(header: ByteArray, index: Long, final: Boolean): ByteArray =
    ByteBuffer.allocate(header.size + 9).put(header).putLong(index).put(if (final) 1 else 0).array()

private class EncryptingStream(private val out: OutputStream, password: String) : OutputStream() {
    private val random = SecureRandom()
    private val header: ByteArray
    private val key: SecretKeySpec
    private val buffer = ByteArray(CHUNK)
    private var used = 0
    private var index = 0L

    init {
        val salt = ByteArray(16).also { random.nextBytes(it) }
        header = MAGIC + ByteBuffer.allocate(4).putInt(ITERATIONS).array() + salt
        key = deriveKey(password, salt, ITERATIONS)
        out.write(header)
    }

    private fun emit(final: Boolean) {
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        cipher.updateAAD(aad(header, index++, final))
        val sealed = cipher.doFinal(buffer, 0, used)
        out.write(if (final) 1 else 0)
        out.write(ByteBuffer.allocate(4).putInt(sealed.size).array())
        out.write(iv)
        out.write(sealed)
        used = 0
    }

    override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)

    override fun write(b: ByteArray, off: Int, len: Int) {
        var offset = off
        var left = len
        while (left > 0) {
            if (used == CHUNK) emit(false) // only emit a full chunk once more data follows
            val n = minOf(left, CHUNK - used)
            System.arraycopy(b, offset, buffer, used, n)
            used += n; offset += n; left -= n
        }
    }

    override fun close() {
        emit(true)
        out.flush()
        out.close()
    }
}

private class DecryptingStream(private val input: DataInputStream, password: String) : InputStream() {
    private val header: ByteArray
    private val key: SecretKeySpec
    private var plain = ByteArray(0)
    private var pos = 0
    private var index = 0L
    private var finished = false

    init {
        val magic = ByteArray(MAGIC.size)
        try { input.readFully(magic) } catch (ignored: EOFException) { throw UserError { it.errNotBackup } }
        if (!magic.contentEquals(MAGIC)) throw UserError { it.errNotBackup }
        val iterations = input.readInt()
        if (iterations !in 100_000..5_000_000) throw UserError { it.errBackupDamaged }
        val salt = ByteArray(16).also { input.readFully(it) }
        header = magic + ByteBuffer.allocate(4).putInt(iterations).array() + salt
        key = deriveKey(password, salt, iterations)
    }

    private fun next(): Boolean = try {
        readChunk()
    } catch (ignored: EOFException) {
        throw UserError { it.errBackupIncomplete }
    }

    private fun readChunk(): Boolean {
        if (finished) return false
        val flag = input.read()
        if (flag == -1) throw UserError { it.errBackupIncomplete }
        val length = input.readInt()
        if (flag !in 0..1 || length !in 16..(CHUNK + 16)) throw UserError { it.errBackupDamaged }
        val iv = ByteArray(12).also { input.readFully(it) }
        val sealed = ByteArray(length).also { input.readFully(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        cipher.updateAAD(aad(header, index, flag == 1))
        plain = try {
            cipher.doFinal(sealed)
        } catch (ignored: AEADBadTagException) {
            throw UserError { if (index == 0L) it.errBackupPassword else it.errBackupDamaged }
        }
        index++
        pos = 0
        if (flag == 1) {
            finished = true
            if (input.read() != -1) throw UserError { it.errBackupDamaged }
        }
        return true
    }

    override fun read(): Int {
        val one = ByteArray(1)
        return if (read(one, 0, 1) == -1) -1 else one[0].toInt() and 0xFF
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (len == 0) return 0
        while (pos >= plain.size) if (!next()) return -1
        val n = minOf(len, plain.size - pos)
        System.arraycopy(plain, pos, b, off, n)
        pos += n
        return n
    }

    override fun close() = input.close()
}

data class ImportCounts(val added: Int, val documents: Int, val skipped: Int, val members: Int)

object BackupCodec {
    /** Writes every member, record and document. Returns "members / records / documents" counts. */
    fun export(repository: Repository, password: String, target: OutputStream): Triple<Int, Int, Int> {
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
        DataOutputStream(EncryptingStream(target.buffered(), password)).use { out ->
            out.write("CHJC".toByteArray())
            out.writeInt(1)
            val body = json.encodeToString(BackupManifest.serializer(), manifest).toByteArray()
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
            out.write("END!".toByteArray())
        }
        return Triple(members.size, rows.size, count)
    }

    /** Merges a backup into this phone. Records already here (same id) are skipped. */
    fun import(repository: Repository, password: String, source: InputStream): ImportCounts {
        val input = DataInputStream(DecryptingStream(DataInputStream(source.buffered()), password))
        input.use { data ->
            val magic = ByteArray(4).also { data.readFully(it) }
            if (!magic.contentEquals("CHJC".toByteArray())) throw UserError { it.errBackupDamaged }
            if (data.readInt() != 1) throw UserError { it.errBackupNewer }
            val length = data.readInt()
            if (length !in 2..(256 * 1024 * 1024)) throw UserError { it.errBackupDamaged }
            val body = ByteArray(length).also { data.readFully(it) }
            val manifest = json.decodeFromString(BackupManifest.serializer(), body.decodeToString())
            val memberIds = manifest.members.associate {
                it.name to repository.importMember(it.name, it.relationship, it.birthday, it.notes)
            }
            var added = 0
            var skipped = 0
            var documents = 0
            manifest.records.forEach { r ->
                fun nextBytes(): ByteArray {
                    val size = data.readLong()
                    if (size !in 1..MAX_ATTACHMENT) throw UserError { it.errBackupDamaged }
                    return ByteArray(size.toInt()).also { data.readFully(it) }
                }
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
            val end = ByteArray(4).also { data.readFully(it) }
            if (!end.contentEquals("END!".toByteArray())) throw UserError { it.errBackupDamaged }
            return ImportCounts(added, documents, skipped, manifest.members.size)
        }
    }
}
