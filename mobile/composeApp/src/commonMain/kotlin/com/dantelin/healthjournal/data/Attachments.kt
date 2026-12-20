package com.dantelin.healthjournal.data

const val MAX_FILE_BYTES = 10 * 1024 * 1024
const val MAX_RECORD_ATTACHMENTS = 20

private fun ByteArray.startsWith(prefix: ByteArray) =
    size >= prefix.size && prefix.indices.all { this[it] == prefix[it] }

private fun ascii(text: String) = text.encodeToByteArray()

/** Same checks as the web version: extension must match the file signature. Not a virus scan. */
fun validateAttachment(filename: String, bytes: ByteArray): String {
    if (bytes.isEmpty()) throw UserError("病例单不能为空文件。")
    if (bytes.size > MAX_FILE_BYTES) throw UserError("每个病例单不能超过 10 MB。")
    val clean = filename.replace('\\', '/').substringAfterLast('/')
    val dot = clean.lastIndexOf('.')
    val suffix = if (dot > 0) clean.substring(dot).lowercase() else ""
    val valid = when (suffix) {
        ".jpg", ".jpeg" -> bytes.startsWith(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()))
        ".png" -> bytes.startsWith(byteArrayOf(0x89.toByte()) + ascii("PNG\r\n\u001a\n"))
        ".webp" -> bytes.startsWith(ascii("RIFF")) && bytes.size >= 12 &&
            bytes.copyOfRange(8, 12).contentEquals(ascii("WEBP"))
        ".pdf" -> bytes.startsWith(ascii("%PDF-"))
        else -> false
    }
    if (!valid) throw UserError("病例单仅支持 PDF、JPG、PNG 或 WebP，文件内容须与扩展名一致。")
    val stem = (if (dot > 0) clean.substring(0, dot) else clean)
        .filter { !it.isISOControl() }.trim(' ', '.').take(100).ifEmpty { "病例单" }
    return stem + suffix
}

fun mimeType(filename: String): String = when (filename.substringAfterLast('.').lowercase()) {
    "pdf" -> "application/pdf"
    "jpg", "jpeg" -> "image/jpeg"
    "png" -> "image/png"
    "webp" -> "image/webp"
    else -> "application/octet-stream"
}

fun formatSize(bytes: Long): String =
    if (bytes >= 1024 * 1024) "${(bytes * 10 / (1024 * 1024)) / 10.0} MB" else "${(bytes * 10 / 1024) / 10.0} KB"
