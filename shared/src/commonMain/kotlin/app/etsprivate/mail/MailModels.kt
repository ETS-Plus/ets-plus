package app.etsprivate.mail

data class MailMessage(
    val uid: Long,
    val subject: String,
    val from: String,
    val date: Long,
    val isRead: Boolean,
    val hasAttachment: Boolean,

    val fromAddress: String = "",

    val isStarred: Boolean = false,

    val preview: String = "",
)

data class MailAddress(val name: String, val address: String) {
    val display: String get() = name.ifBlank { address }
}

data class MailAttachment(val filename: String, val mimeType: String, val sizeBytes: Long, val path: String)

data class MailInlineImage(val mimeType: String, val base64: String)

data class MailBody(
    val text: String,
    val html: String?,
    val from: MailAddress?,
    val to: List<MailAddress>,
    val cc: List<MailAddress>,

    val bcc: List<MailAddress>,
    val attachments: List<MailAttachment>,
    val inlineImages: Map<String, MailInlineImage>,

    val messageId: String?,
)

enum class MailFolderRole { INBOX, SENT, DRAFTS, TRASH, JUNK, ARCHIVE, OTHER }

data class MailFolderInfo(val fullName: String, val role: MailFolderRole)
