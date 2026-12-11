package app.etsprivate.mail

import app.etsprivate.cache.AuthRequired
import app.etsprivate.demo.DemoState
import app.etsprivate.mail.proto.ImapException
import app.etsprivate.mail.proto.ImapMailbox
import app.etsprivate.mail.proto.MailIoException
import app.etsprivate.mail.proto.SmtpClient
import app.etsprivate.mail.proto.composeMessage
import app.etsprivate.time.formatDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

actual object OutlookImap {
    actual class AuthException actual constructor(message: String) : Exception(message), AuthRequired

    actual class FoundFile actual constructor(actual val from: String, actual val uid: Long, actual val text: String)

    private val box = ImapMailbox()

    private inline fun <T> run(block: () -> T): T = try {
        block()
    } catch (e: ImapException) {
        if (e.auth) throw AuthException(e.message ?: "Authentication failed") else throw e
    }

    actual fun folderNameForRole(email: String, accessToken: String, role: MailFolderRole): String? =
        run { box.folderNameForRole(email, accessToken, role) }

    actual fun listFolders(email: String, accessToken: String): List<MailFolderInfo> {
        DemoState.answers?.let { return it.folders() }
        return run { box.listFolders(email, accessToken) }
    }

    actual fun fetchFolder(email: String, accessToken: String, folderName: String, limit: Int, withPreviews: Boolean): List<MailMessage> {
        DemoState.answers?.let { return it.messages(folderName) }
        return run { box.fetchFolder(email, accessToken, folderName, limit, withPreviews) }
    }

    actual fun search(email: String, accessToken: String, folderName: String, query: String, limit: Int, inText: Boolean): List<MailMessage> {
        DemoState.answers?.let { demo ->
            return demo.messages(folderName).filter { it.subject.contains(query, true) || it.from.contains(query, true) }
        }
        return run { box.search(email, accessToken, folderName, query, limit, inText) }
    }

    actual fun fetchOlder(email: String, accessToken: String, folderName: String, beforeUid: Long, limit: Int): List<MailMessage> {
        DemoState.answers?.let { return emptyList() }
        return run { box.fetchOlder(email, accessToken, folderName, beforeUid, limit) }
    }

    actual fun previewsFor(email: String, accessToken: String, folderName: String, uids: List<Long>): Map<Long, String> {
        DemoState.answers?.let { return emptyMap() }
        return run { box.previewsFor(email, accessToken, folderName, uids) }
    }

    actual fun emptyFolder(email: String, accessToken: String, folderName: String) {
        DemoState.answers?.let { return }
        run { box.emptyFolder(email, accessToken, folderName) }
    }

    actual fun unreadCounts(email: String, accessToken: String, folderNames: List<String>): Map<String, Int> {
        DemoState.answers?.let { return emptyMap() }
        return run { box.unreadCounts(email, accessToken, folderNames) }
    }

    actual fun setStarred(email: String, accessToken: String, folderName: String, uids: List<Long>, starred: Boolean) {
        DemoState.answers?.let { return }
        run { box.setStarred(email, accessToken, folderName, uids, starred) }
    }

    actual fun setRead(email: String, accessToken: String, folderName: String, uid: Long, read: Boolean) =
        setReadMessages(email, accessToken, folderName, listOf(uid), read)

    actual fun setReadMessages(email: String, accessToken: String, folderName: String, uids: List<Long>, read: Boolean) {
        DemoState.answers?.let { return }
        run { box.setReadMessages(email, accessToken, folderName, uids, read) }
    }

    actual fun deleteMessage(email: String, accessToken: String, folderName: String, uid: Long): Map<Long, Long> =
        deleteMessages(email, accessToken, folderName, listOf(uid))

    actual fun deleteMessages(email: String, accessToken: String, folderName: String, uids: List<Long>): Map<Long, Long> =
        run { box.deleteMessages(email, accessToken, folderName, uids) }

    actual fun archiveMessage(email: String, accessToken: String, folderName: String, uid: Long): Map<Long, Long> =
        archiveMessages(email, accessToken, folderName, listOf(uid))

    actual fun archiveMessages(email: String, accessToken: String, folderName: String, uids: List<Long>): Map<Long, Long> =
        run { box.archiveMessages(email, accessToken, folderName, uids) }

    actual fun moveMessage(email: String, accessToken: String, folderName: String, uid: Long, targetFolderName: String): Map<Long, Long> =
        moveMessages(email, accessToken, folderName, listOf(uid), targetFolderName)

    actual fun moveMessages(email: String, accessToken: String, folderName: String, uids: List<Long>, targetFolderName: String): Map<Long, Long> =
        run { box.moveMessages(email, accessToken, folderName, uids, targetFolderName) }

    actual fun saveDraft(
        email: String,
        accessToken: String,
        to: List<String>,
        cc: List<String>,
        bcc: List<String>,
        subject: String,
        body: String,
        htmlBody: String?,
    ): Pair<String, Long>? {
        DemoState.answers?.let { return null }
        val message = OutlookSmtp.build(email, null, to, cc, bcc, subject, body, htmlBody, emptyList(), null, null, keepBcc = true)
        return run { box.appendDraft(email, accessToken, message) }
    }

    actual fun fetchBody(email: String, accessToken: String, folderName: String, uid: Long): MailBody {
        DemoState.answers?.let { return it.body(uid) }
        return run { box.fetchBody(email, accessToken, folderName, uid) } ?: throw AuthException("Message not found")
    }

    actual fun downloadAttachments(email: String, accessToken: String, folderName: String, uid: Long, paths: List<String>): Map<String, Pair<String, ByteArray>> =
        run { box.downloadAttachments(email, accessToken, folderName, uid, paths) } ?: throw AuthException("Message not found")

    actual fun findFiles(email: String, accessToken: String, filename: String, afterUid: Long, firstLook: Int): Pair<Long, List<FoundFile>> {
        DemoState.answers?.let { return afterUid to emptyList() }
        val (highest, found) = run { box.findFiles(email, accessToken, filename, afterUid, firstLook) }
        return highest to found.map { FoundFile(it.from, it.uid, it.text) }
    }

    actual fun downloadAttachment(email: String, accessToken: String, folderName: String, uid: Long, path: String): Pair<String, ByteArray> =
        downloadAttachments(email, accessToken, folderName, uid, listOf(path))[path] ?: throw AuthException("Attachment not found")
}

actual object OutlookSmtp {
    private val client = SmtpClient()

    @OptIn(kotlin.uuid.ExperimentalUuidApi::class)
    internal fun build(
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
    ): ByteArray {
        val now = Clock.System.now().toLocalDateTime(TimeZone.UTC)
        return composeMessage(
            fromEmail, fromName, to, cc, bcc, subject, body, htmlBody, attachments, inReplyTo, references, keepBcc,
            dateHeader = formatDate(now, "EEE, d MMM yyyy HH:mm:ss", french = false) + " +0000",
            messageId = "<" + kotlin.uuid.Uuid.random().toHexString() + "@etsplus>",
        )
    }

    actual fun send(
        fromEmail: String,
        fromName: String?,
        accessToken: String,
        to: List<String>,
        cc: List<String>,
        bcc: List<String>,
        subject: String,
        body: String,
        htmlBody: String?,
        attachments: List<OutgoingAttachment>,
        inReplyTo: String?,
        references: String?,
    ) {
        DemoState.answers?.let { return }
        val message = build(fromEmail, fromName, to, cc, bcc, subject, body, htmlBody, attachments, inReplyTo, references, keepBcc = false)
        try {
            client.send(fromEmail, accessToken, to + cc + bcc, message)
        } catch (e: SmtpClient.SmtpException) {
            if (e.auth) throw OutlookImap.AuthException(e.message ?: "Authentication failed") else throw e
        } catch (e: MailIoException) {
            throw e
        }
    }
}
