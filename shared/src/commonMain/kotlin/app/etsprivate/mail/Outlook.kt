package app.etsprivate.mail

import app.etsprivate.cache.AuthRequired

expect object OutlookImap {
    class AuthException(message: String) : Exception, AuthRequired

    class FoundFile(from: String, uid: Long, text: String) {
        val from: String
        val uid: Long
        val text: String
    }

    fun folderNameForRole(email: String, accessToken: String, role: MailFolderRole): String?
    fun listFolders(email: String, accessToken: String): List<MailFolderInfo>
    fun fetchFolder(email: String, accessToken: String, folderName: String, limit: Int = 25, withPreviews: Boolean = true): List<MailMessage>
    fun search(email: String, accessToken: String, folderName: String, query: String, limit: Int = 100, inText: Boolean = true): List<MailMessage>
    fun fetchOlder(email: String, accessToken: String, folderName: String, beforeUid: Long, limit: Int = 25): List<MailMessage>
    fun previewsFor(email: String, accessToken: String, folderName: String, uids: List<Long>): Map<Long, String>
    fun emptyFolder(email: String, accessToken: String, folderName: String)
    fun unreadCounts(email: String, accessToken: String, folderNames: List<String>): Map<String, Int>
    fun setStarred(email: String, accessToken: String, folderName: String, uids: List<Long>, starred: Boolean)
    fun setRead(email: String, accessToken: String, folderName: String, uid: Long, read: Boolean)
    fun setReadMessages(email: String, accessToken: String, folderName: String, uids: List<Long>, read: Boolean)
    fun deleteMessage(email: String, accessToken: String, folderName: String, uid: Long): Map<Long, Long>
    fun deleteMessages(email: String, accessToken: String, folderName: String, uids: List<Long>): Map<Long, Long>
    fun archiveMessage(email: String, accessToken: String, folderName: String, uid: Long): Map<Long, Long>
    fun archiveMessages(email: String, accessToken: String, folderName: String, uids: List<Long>): Map<Long, Long>
    fun moveMessage(email: String, accessToken: String, folderName: String, uid: Long, targetFolderName: String): Map<Long, Long>
    fun moveMessages(email: String, accessToken: String, folderName: String, uids: List<Long>, targetFolderName: String): Map<Long, Long>
    fun saveDraft(
        email: String,
        accessToken: String,
        to: List<String>,
        cc: List<String>,
        bcc: List<String>,
        subject: String,
        body: String,
        htmlBody: String?,
    ): Pair<String, Long>?
    fun fetchBody(email: String, accessToken: String, folderName: String, uid: Long): MailBody
    fun downloadAttachments(email: String, accessToken: String, folderName: String, uid: Long, paths: List<String>): Map<String, Pair<String, ByteArray>>
    fun findFiles(email: String, accessToken: String, filename: String, afterUid: Long, firstLook: Int = 200): Pair<Long, List<FoundFile>>
    fun downloadAttachment(email: String, accessToken: String, folderName: String, uid: Long, path: String): Pair<String, ByteArray>
}

class OutgoingAttachment(val filename: String, val mimeType: String, val bytes: ByteArray)

expect object OutlookSmtp {
    fun send(
        fromEmail: String,
        fromName: String? = null,
        accessToken: String,
        to: List<String>,
        cc: List<String>,
        bcc: List<String>,
        subject: String,
        body: String,
        htmlBody: String? = null,
        attachments: List<OutgoingAttachment>,
        inReplyTo: String? = null,
        references: String? = null,
    )
}

fun fileType(name: String, given: String?): String {
    val type = given.orEmpty().substringBefore(';').trim().lowercase()
    if (type.isNotBlank() && type != "application/octet-stream" && type != "application/force-download") return type
    val extension = name.substringAfterLast('.', "").lowercase()
    return TEXT_EXTENSIONS[extension]
        ?: mimeTypeForExtension(extension)
        ?: "application/octet-stream"
}

expect fun mimeTypeForExtension(extension: String): String?

private val TEXT_EXTENSIONS = mapOf(
    "md" to "text/markdown", "markdown" to "text/markdown", "json" to "application/json",
    "log" to "text/plain", "csv" to "text/csv", "yaml" to "application/yaml", "yml" to "application/yaml",
    "toml" to "application/toml", "ini" to "text/plain", "cfg" to "text/plain", "conf" to "text/plain",
    "kt" to "text/x-kotlin", "py" to "text/x-python", "java" to "text/x-java", "c" to "text/x-c",
    "h" to "text/x-c", "cpp" to "text/x-c++", "js" to "application/javascript", "ts" to "text/x-typescript",
    "sh" to "application/x-sh", "sql" to "text/x-sql", "tex" to "text/x-tex",
)
