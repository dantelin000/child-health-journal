package com.dantelin.healthjournal.android

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.dantelin.healthjournal.data.AttachmentStore
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * One random 32-byte master secret per install, stored wrapped by a key that lives in the
 * Android Keystore (hardware-backed where available). The database passphrase and the
 * document-file key are derived from it.
 */
object DeviceKeys {
    private const val ALIAS = "health_journal_master_wrap"
    private const val FILE = "master.key"

    fun master(context: Context): ByteArray {
        val file = File(context.noBackupFilesDir, FILE)
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (!keyStore.containsAlias(ALIAS)) {
            check(!file.exists()) { "设备密钥丢失，无法读取本机加密数据。" }
            KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
                init(
                    KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(256)
                        .build(),
                )
                generateKey()
            }
        }
        val wrapKey = keyStore.getKey(ALIAS, null) as SecretKey
        if (file.exists()) {
            val data = file.readBytes()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, wrapKey, GCMParameterSpec(128, data, 0, 12))
            return cipher.doFinal(data, 12, data.size - 12)
        }
        val secret = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, wrapKey)
        val wrapped = cipher.iv + cipher.doFinal(secret)
        val tmp = File(file.parentFile, "$FILE.tmp")
        tmp.writeBytes(wrapped)
        check(tmp.renameTo(file)) { "无法保存设备密钥。" }
        return secret
    }

    fun derive(master: ByteArray, purpose: String): ByteArray =
        Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(master, "HmacSHA256"))
            doFinal(purpose.toByteArray())
        }
}

/** Each document is one file: 12-byte nonce + AES-256-GCM ciphertext; the file name is bound as AAD. */
class EncryptedFileStore(private val dir: File, keyBytes: ByteArray) : AttachmentStore {
    private val key = SecretKeySpec(keyBytes, "AES")
    private val random = SecureRandom()

    init {
        dir.mkdirs()
    }

    private fun file(key: String): File {
        require(key.matches(Regex("[0-9a-f]{32}"))) { "bad key" }
        return File(dir, key)
    }

    override fun write(key: String, bytes: ByteArray) {
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, this.key, GCMParameterSpec(128, iv))
        cipher.updateAAD(key.toByteArray())
        val target = file(key)
        val tmp = File(dir, "$key.tmp")
        tmp.outputStream().use { out ->
            out.write(iv)
            out.write(cipher.doFinal(bytes))
            out.fd.sync()
        }
        check(tmp.renameTo(target)) { "无法保存病例单文件。" }
    }

    override fun read(key: String): ByteArray {
        val data = file(key).readBytes()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, this.key, GCMParameterSpec(128, data, 0, 12))
        cipher.updateAAD(key.toByteArray())
        return cipher.doFinal(data, 12, data.size - 12)
    }

    override fun delete(key: String) {
        file(key).delete()
    }
}
