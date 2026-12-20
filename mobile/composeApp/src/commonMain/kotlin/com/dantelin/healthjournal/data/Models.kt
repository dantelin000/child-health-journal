package com.dantelin.healthjournal.data

data class Member(
    val id: Long,
    val name: String,
    val relationship: String,
    val birthday: String,
    val notes: String,
) {
    val label: String get() = if (relationship.isBlank()) name else "$name · $relationship"
}

data class RecordItem(
    val id: Long,
    val uid: String,
    val memberId: Long?,
    val child: String,
    val memberName: String,
    val occurred: String,
    val temperature: String,
    val symptoms: String,
    val medication: String,
    val care: String,
    val notes: String,
    val sleepTime: String,
    val created: String,
    val updated: String,
    val attachmentCount: Long,
    val attachmentNames: String,
)

data class AttachmentItem(
    val id: Long,
    val recordId: Long,
    val filename: String,
    val size: Long,
    val fileKey: String,
)

/** A file chosen in the editor that is not saved yet. */
data class NewAttachment(val filename: String, val bytes: ByteArray)

/** Field values of a record being edited; [memberId] null keeps the original name snapshot. */
data class RecordDraft(
    val memberId: Long?,
    val child: String,
    val occurred: String,
    val temperature: String = "",
    val symptoms: String = "",
    val medication: String = "",
    val care: String = "",
    val notes: String = "",
    val sleepTime: String = "",
)

/** Encrypted file storage for medical documents, implemented per platform. */
interface AttachmentStore {
    fun write(key: String, bytes: ByteArray)
    fun read(key: String): ByteArray
    fun delete(key: String)
}

/** A problem the user can fix; the text is chosen in the app's current language. */
class UserError(val text: (com.dantelin.healthjournal.i18n.Strings) -> String) : Exception() {
    override val message: String get() = text(com.dantelin.healthjournal.i18n.ZhHans)
}
