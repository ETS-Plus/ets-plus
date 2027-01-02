package app.etsprivate.mail

import app.etsprivate.compat.Date
import app.etsprivate.compat.Locale
import app.etsprivate.compat.SimpleDateFormat
import app.etsprivate.platform.PlatformContext
import app.etsprivate.res.R
import app.etsprivate.res.getString
import app.etsprivate.ui.Clock

private fun sentOn(context: PlatformContext, message: MailMessage) =
    SimpleDateFormat(Clock.withTime(context, "d MMM yyyy, HH:mm"), Locale.getDefault()).format(Date(message.date))

private fun sender(context: PlatformContext, message: MailMessage, body: MailBody?) =
    body?.from?.let { OwnName.sent(context, it) }?.display ?: message.from

private fun prefixed(prefix: String, subject: String) = if (subject.startsWith(prefix, ignoreCase = true)) subject else "$prefix $subject"

fun replyDraft(context: PlatformContext, email: String, message: MailMessage, body: MailBody?, all: Boolean): ComposeDraft {
    val to = body?.from?.address ?: message.from
    val cc = if (all && body != null) {
        (body.to + body.cc).map { it.address }
            .filter { it.isNotBlank() && !it.equals(email, ignoreCase = true) && !it.equals(to, ignoreCase = true) }
            .distinct()
    } else {
        emptyList()
    }
    return ComposeDraft(
        to = to,
        cc = cc.joinToString(", "),
        subject = prefixed("Re:", message.subject),
        inReplyTo = body?.messageId,
        references = body?.messageId,
        quoteHeader = if (message.date > 0) context.getString(R.string.mail_quoted_on, sentOn(context, message), sender(context, message, body)) else null,
        quotedHtml = body?.html,
        quotedText = quotableText(body),
        quotedImages = body?.inlineImages.orEmpty(),
    )
}

fun forwardDraft(context: PlatformContext, message: MailMessage, body: MailBody?, folder: String): ComposeDraft {
    val to = body?.to.orEmpty().joinToString(", ") { OwnName.sent(context, it).display }
    val header = listOfNotNull(
        context.getString(R.string.mail_forwarded_header),
        "${context.getString(R.string.mail_from)}: ${sender(context, message, body)}",
        if (message.date > 0) "${context.getString(R.string.mail_forward_date)}: ${sentOn(context, message)}" else null,
        "${context.getString(R.string.mail_field_subject)}: ${message.subject}",
        if (to.isNotEmpty()) "${context.getString(R.string.mail_to)}: $to" else null,
    )
    return ComposeDraft(
        subject = prefixed("Fwd:", message.subject),
        quoteHeader = header.joinToString("\n").trim(),
        quotedHtml = body?.html,
        quotedText = quotableText(body),
        quotedImages = body?.inlineImages.orEmpty(),

        existingAttachments = body?.attachments.orEmpty(),
        attachmentsFolder = folder,
        attachmentsUid = message.uid,
    )
}

fun reopenedDraft(message: MailMessage, body: MailBody, folder: String): ComposeDraft {
    fun List<MailAddress>.line() = joinToString(", ") { it.address }
    val split = body.html?.let(::splitOwnDraft)
    return ComposeDraft(
        to = body.to.line(),
        cc = body.cc.line(),
        bcc = body.bcc.line(),
        subject = message.subject,
        body = split?.written ?: quotableText(body),
        quoteHeader = split?.header,
        quotedHtml = split?.quotedHtml,
        quotedText = split?.quotedHtml?.let(::htmlText).orEmpty(),
        quotedImages = if (split != null) body.inlineImages else emptyMap(),
        editingUid = message.uid,
        editingFolder = folder,
        existingAttachments = body.attachments,
    )
}
