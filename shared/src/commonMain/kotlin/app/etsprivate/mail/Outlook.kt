package app.etsprivate.mail

import app.etsprivate.cache.AuthRequired
import app.etsprivate.demo.DemoAnswers
import app.etsprivate.demo.DemoState
import app.etsprivate.mail.proto.ImapException
import app.etsprivate.mail.proto.ImapMailbox
import app.etsprivate.mail.proto.SmtpClient
import app.etsprivate.mail.proto.composeMessage
import app.etsprivate.time.formatDate
import kotlin.time.Clock
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

object OutlookImap {
    class AuthException(message: String) : Exception(message), AuthRequired

    var box = ImapMailbox()

    private inline fun <T> ask(demo: (DemoAnswers) -> T, server: () -> T): T {
        DemoState.answers?.let { return demo(it) }
        return try {
            server()
        } catch (e: ImapException) {
            if (e.auth) throw AuthException(e.message ?: "Authentication failed") else throw e
        }
    }

    fun folderNameForRole(email: String, accessToken: String, role: MailFolderRole): String? =
        ask({ demo -> demo.folders().firstOrNull { it.role == role }?.fullName }) { box.folderNameForRole(email, accessToken, role) }

    fun listFolders(email: String, accessToken: String): List<MailFolderInfo> =
        ask({ it.folders() }) { box.listFolders(email, accessToken) }

    fun fetchFolder(email: String, accessToken: String, folderName: String, limit: Int = 25, withPreviews: Boolean = true): List<MailMessage> =
        ask({ it.messages(folderName) }) { box.fetchFolder(email, accessToken, folderName, limit, withPreviews) }

    fun search(email: String, accessToken: String, folderName: String, query: String, limit: Int = 100, inText: Boolean = true): List<MailMessage> =
        ask({ demo -> demo.messages(folderName).filter { it.subject.contains(query, true) || it.from.contains(query, true) } }) {
            box.search(email, accessToken, folderName, query, limit, inText)
        }

    fun fetchOlder(email: String, accessToken: String, folderName: String, beforeUid: Long, limit: Int = 25): List<MailMessage> =
        ask({ emptyList() }) { box.fetchOlder(email, accessToken, folderName, beforeUid, limit) }

    fun previewsFor(email: String, accessToken: String, folderName: String, uids: List<Long>): Map<Long, String> =
        ask({ emptyMap() }) { box.previewsFor(email, accessToken, folderName, uids) }

    fun emptyFolder(email: String, accessToken: String, folderName: String) =
        ask({ }) { box.emptyFolder(email, accessToken, folderName) }

    fun unreadCounts(email: String, accessToken: String, folderNames: List<String>): Map<String, Int> =
        ask({ emptyMap() }) { box.unreadCounts(email, accessToken, folderNames) }

    fun setStarred(email: String, accessToken: String, folderName: String, uids: List<Long>, starred: Boolean) =
        ask({ }) { box.setStarred(email, accessToken, folderName, uids, starred) }

    fun setReadMessages(email: String, accessToken: String, folderName: String, uids: List<Long>, read: Boolean) =
        ask({ }) { box.setReadMessages(email, accessToken, folderName, uids, read) }

    fun deleteMessages(email: String, accessToken: String, folderName: String, uids: List<Long>): Map<Long, Long> =
        ask({ emptyMap() }) { box.deleteMessages(email, accessToken, folderName, uids) }

    fun archiveMessages(email: String, accessToken: String, folderName: String, uids: List<Long>): Map<Long, Long> =
        ask({ emptyMap() }) { box.archiveMessages(email, accessToken, folderName, uids) }

    fun moveMessages(email: String, accessToken: String, folderName: String, uids: List<Long>, targetFolderName: String): Map<Long, Long> =
        ask({ emptyMap() }) { box.moveMessages(email, accessToken, folderName, uids, targetFolderName) }

    fun saveDraft(
        email: String,
        accessToken: String,
        to: List<String>,
        cc: List<String>,
        bcc: List<String>,
        subject: String,
        body: String,
        htmlBody: String?,
        attachments: List<OutgoingAttachment>,
        messageId: String,
    ): Pair<String, Long>? = ask({ null }) {
        val message = OutlookSmtp.compose(email, null, to, cc, bcc, subject, body, htmlBody, attachments, null, null, keepBcc = true, messageId = messageId)
        box.appendDraft(email, accessToken, message, messageId)
    }

    fun fetchBody(email: String, accessToken: String, folderName: String, uid: Long): MailBody =
        ask({ it.body(uid) }) { box.fetchBody(email, accessToken, folderName, uid) ?: throw AuthException("Message not found") }

    fun downloadAttachments(email: String, accessToken: String, folderName: String, uid: Long, paths: List<String>): Map<String, Pair<String, ByteArray>> =
        ask({ emptyMap() }) { box.downloadAttachments(email, accessToken, folderName, uid, paths) ?: throw AuthException("Message not found") }

    fun downloadAttachment(email: String, accessToken: String, folderName: String, uid: Long, path: String): Pair<String, ByteArray> =
        downloadAttachments(email, accessToken, folderName, uid, listOf(path))[path] ?: throw AuthException("Attachment not found")

    fun findFiles(email: String, accessToken: String, filename: String, afterUid: Long, firstLook: Int = 200): Pair<Long, List<ImapMailbox.Found>> =
        ask({ afterUid to emptyList() }) { box.findFiles(email, accessToken, filename, afterUid, firstLook) }
}

class OutgoingAttachment(val filename: String, val mimeType: String, val bytes: ByteArray)

object OutlookSmtp {
    private val client = SmtpClient()

    @OptIn(ExperimentalUuidApi::class)
    internal fun compose(
        fromEmail: String,

        fromName: String?,
        to: List<String>,
        cc: List<String>,
        bcc: List<String>,
        subject: String,
        body: String,
        htmlBody: String?,
        attachments: List<OutgoingAttachment>,
        inReplyTo: String?,
        references: String?,
        keepBcc: Boolean,
        messageId: String = "<" + Uuid.random().toHexString() + "@etsplus>",
    ): ByteArray = composeMessage(
        fromEmail, fromName, to, cc, bcc, subject, body, htmlBody, attachments, inReplyTo, references, keepBcc,
        dateHeader = formatDate(Clock.System.now().toLocalDateTime(TimeZone.UTC), "EEE, d MMM yyyy HH:mm:ss", french = false) + " +0000",
        messageId = messageId,
    )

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
    ) {
        if (DemoState.answers != null) return
        val message = compose(fromEmail, fromName, to, cc, bcc, subject, body, htmlBody, attachments, inReplyTo, references, keepBcc = false)
        try {
            client.send(fromEmail, accessToken, to + cc + bcc, message)
        } catch (e: SmtpClient.SmtpException) {
            if (e.auth) throw OutlookImap.AuthException(e.message ?: "Authentication failed") else throw e
        }
    }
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
