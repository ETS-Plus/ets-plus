@file:OptIn(ExperimentalComposeUiApi::class)

package app.etsprivate.mail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.etsprivate.platform.debugLog
import app.etsprivate.res.R
import app.etsprivate.res.pluralStringResource
import app.etsprivate.res.stringResource
import app.etsprivate.settings.StudentName
import app.etsprivate.time.nowMillis
import app.etsprivate.ui.AppFeedback
import app.etsprivate.ui.AppTopBar
import app.etsprivate.ui.ConfirmDialog
import app.etsprivate.ui.LoadingSpinner
import app.etsprivate.ui.MoreMenu
import app.etsprivate.ui.bleed
import app.etsprivate.ui.platform.platformContext
import app.etsprivate.ui.theme.AppShapes
import app.etsprivate.ui.theme.Spacing
import kotlin.concurrent.Volatile
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class ComposeDraft(
    val to: String = "",
    val cc: String = "",
    val bcc: String = "",
    val subject: String = "",
    val body: String = "",
    val inReplyTo: String? = null,
    val references: String? = null,

    val quoteHeader: String? = null,

    val quotedHtml: String? = null,
    val quotedText: String = "",

    val quotedImages: Map<String, MailInlineImage> = emptyMap(),

    val editingUid: Long? = null,
    val editingFolder: String? = null,

    val existingAttachments: List<MailAttachment> = emptyList(),

    val attachmentsFolder: String? = null,
    val attachmentsUid: Long? = null,

    val sharedAttachments: List<OutgoingAttachment> = emptyList(),
)

@Composable
fun ComposeMailScreen(fromEmail: String, accessToken: String, draft: ComposeDraft, onBack: () -> Unit, onSent: () -> Unit) {
    var to by remember { mutableStateOf(splitAddresses(draft.to)) }
    var cc by remember { mutableStateOf(splitAddresses(draft.cc)) }
    var bcc by remember { mutableStateOf(splitAddresses(draft.bcc)) }
    var typingTo by remember { mutableStateOf("") }
    var typingCc by remember { mutableStateOf("") }
    var typingBcc by remember { mutableStateOf("") }
    var showCcBcc by remember { mutableStateOf(draft.cc.isNotBlank() || draft.bcc.isNotBlank()) }
    var subject by remember { mutableStateOf(draft.subject) }

    val signatureContext = platformContext()
    val openingBody = remember {
        val signature = if (draft.editingUid == null) MailSignature.text(signatureContext) else null
        if (signature == null) draft.body else draft.body + "\n\n" + signature
    }
    var body by remember { mutableStateOf(openingBody) }

    fun wrote() = body.isNotBlank() && body != openingBody
    var attachments by remember { mutableStateOf(draft.sharedAttachments) }
    var sending by remember { mutableStateOf(false) }
    var confirmingDiscard by remember { mutableStateOf(false) }

    var discarded by remember { mutableStateOf(false) }

    var restoringAttachments by remember { mutableStateOf(draft.existingAttachments.isNotEmpty()) }

    var pendingAttachments by remember { mutableStateOf(draft.existingAttachments) }

    var attachmentsOpen by remember { mutableStateOf(draft.attachmentsUid == null) }

    var lostFiles by remember { mutableStateOf(emptyList<String>()) }

    val keptAs = remember { newId() }

    val busy = remember { Flag() }

    val gone = remember { Flag() }

    val context = platformContext()
    val scope = rememberCoroutineScope()
    val sentMessage = stringResource(R.string.mail_compose_sent)
    val sendFailedMessage = stringResource(R.string.mail_compose_send_failed)
    val noRecipientMessage = stringResource(R.string.mail_compose_no_recipient)

    val attachmentsMissing = stringResource(R.string.mail_compose_attachments_missing)
    LaunchedEffect(draft.editingUid, draft.attachmentsUid) {
        val folder = draft.editingFolder ?: draft.attachmentsFolder
        val uid = draft.editingUid ?: draft.attachmentsUid
        if (folder == null || uid == null) {
            restoringAttachments = false
            pendingAttachments = emptyList()
            return@LaunchedEffect
        }

        val started = nowMillis()
        val fetched = withContext(Dispatchers.IO) {
            withTimeoutOrNull(90_000) {
                runCatching {
                    OutlookImap.downloadAttachments(fromEmail, accessToken, folder, uid, draft.existingAttachments.map { it.path })
                }.onFailure { debugLog("MailCompose", "attachments failed: $it") }.getOrNull()
            }.orEmpty()
        }
        val restored = draft.existingAttachments.map { attachment ->
            fetched[attachment.path]?.let { (filename, bytes) -> OutgoingAttachment(filename, attachment.mimeType, bytes) }
        }
        val kept = restored.filterNotNull()
        debugLog("MailCompose", "attachments ${kept.size} of ${draft.existingAttachments.size} in ${nowMillis() - started} ms")
        attachments = attachments + kept
        restoringAttachments = false
        pendingAttachments = emptyList()
        if (kept.size < draft.existingAttachments.size) {
            lostFiles = draft.existingAttachments.filter { it.path !in fetched }.map { it.filename }
            AppFeedback.show(attachmentsMissing)
        }
    }

    val pickFiles = MailPlatform.filePicker?.invoke { picked ->
        attachments = attachments + picked

        if (picked.isNotEmpty()) attachmentsOpen = true
    } ?: {}

    fun forgetOriginalDraft() {
        val folder = draft.editingFolder ?: return
        val uid = draft.editingUid ?: return
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { OutlookImap.deleteMessages(fromEmail, accessToken, folder, listOf(uid)) }
        }
    }

    fun send() {
        val toAddresses = to + splitAddresses(typingTo)
        val ccAddresses = cc + splitAddresses(typingCc)
        val bccAddresses = bcc + splitAddresses(typingBcc)
        if (toAddresses.isEmpty() && ccAddresses.isEmpty() && bccAddresses.isEmpty()) {
            AppFeedback.show(noRecipientMessage)
            return
        }
        sending = true
        busy.on = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    try {
                        OutlookSmtp.send(
                            fromEmail = fromEmail,
                            fromName = StudentName.outgoing(context),
                            accessToken = accessToken,
                            to = toAddresses,
                            cc = ccAddresses,
                            bcc = bccAddresses,
                            subject = subject,
                            body = fullText(body, draft),
                            htmlBody = fullHtml(body, draft),
                            attachments = attachments,
                            inReplyTo = draft.inReplyTo,
                            references = draft.references,
                        )

                        UnsentDrafts.finish(context, keptAs)
                    } finally {
                        busy.on = false
                        if (gone.on) UnsentDrafts.close(keptAs)
                    }
                }
                discarded = true
                forgetOriginalDraft()

                MailContacts.remember(context, toAddresses + ccAddresses + bccAddresses)
                AppFeedback.show(sentMessage)
                onSent()
            } catch (e: Exception) {
                AppFeedback.show(sendFailedMessage)
            } finally {
                sending = false
            }
        }
    }

    val savedMessage = stringResource(R.string.mail_draft_saved)
    val deleteLabel = stringResource(R.string.mail_draft_delete)
    val deletedMessage = stringResource(R.string.mail_draft_deleted)
    val notDeletedMessage = stringResource(R.string.mail_draft_not_deleted)

    val notKeptMessage = stringResource(R.string.mail_error_action_failed)
    val keptHereMessage = stringResource(R.string.mail_draft_kept_here)

    fun hasContent() = (to + cc + bcc).isNotEmpty() ||
            listOf(typingTo, typingCc, typingBcc, subject).any { it.isNotBlank() } || wrote() ||
            draft.quotedText.isNotBlank() || attachments.isNotEmpty()

    fun unchanged(): Boolean {
        val openedWith = (draft.existingAttachments.map { it.filename } + draft.sharedAttachments.map { it.filename }).sorted()
        val nowHolds = (attachments.map { it.filename } + pendingAttachments.map { it.filename } + lostFiles).sorted()
        return to + splitAddresses(typingTo) == splitAddresses(draft.to) &&
            cc + splitAddresses(typingCc) == splitAddresses(draft.cc) &&
            bcc + splitAddresses(typingBcc) == splitAddresses(draft.bcc) &&
            subject == draft.subject &&
            body == openingBody &&
            nowHolds == openedWith
    }

    fun snapshot(complete: Boolean = !restoringAttachments && lostFiles.isEmpty()) = UnsentDraft(
        id = keptAs,
        email = fromEmail,
        to = to + splitAddresses(typingTo),
        cc = cc + splitAddresses(typingCc),
        bcc = bcc + splitAddresses(typingBcc),
        subject = subject,
        body = fullText(body, draft),
        html = fullHtml(body, draft),
        files = attachments,
        replacesFolder = draft.editingFolder.takeIf { complete },
        replacesUid = draft.editingUid.takeIf { complete },
    )

    DisposableEffect(keptAs) {
        UnsentDrafts.open(keptAs)

        onDispose {
            gone.on = true
            if (!busy.on) UnsentDrafts.close(keptAs)
        }
    }
    LaunchedEffect(keptAs) {
        snapshotFlow {
            listOf(to, cc, bcc, typingTo, typingCc, typingBcc, subject, body, attachments, restoringAttachments, lostFiles)
        }.collectLatest {
            delay(700)
            val now = if (discarded || !hasContent() || unchanged()) null else snapshot()
            withContext(Dispatchers.IO) {
                runCatching { if (now == null) UnsentDrafts.empty(context, keptAs) else UnsentDrafts.write(context, now) }
                    .onFailure { debugLog("MailCompose", "not kept: ${it::class.simpleName}") }
            }
        }
    }

    fun keepAsDraft() {
        if (discarded || sending) return
        if (!hasContent()) {
            UnsentDrafts.finish(context, keptAs)
            forgetOriginalDraft()
            return
        }
        if (unchanged()) {
            UnsentDrafts.finish(context, keptAs)
            return
        }
        val now = snapshot()
        val coming = pendingAttachments
        val folder = draft.editingFolder ?: draft.attachmentsFolder
        val uid = draft.editingUid ?: draft.attachmentsUid
        busy.on = true

        CoroutineScope(Dispatchers.IO).launch {
            val fetched = if (coming.isEmpty() || folder == null || uid == null) emptyMap() else runCatching {
                OutlookImap.downloadAttachments(fromEmail, accessToken, folder, uid, coming.map { it.path })
            }.getOrDefault(emptyMap())
            val arrived = coming.mapNotNull { file ->
                fetched[file.path]?.let { (filename, bytes) -> OutgoingAttachment(filename, file.mimeType, bytes) }
            }
            val whole = lostFiles.isEmpty() && arrived.size == coming.size
            if (arrived.size < coming.size) AppFeedback.show(attachmentsMissing)
            val message = now.copy(
                files = now.files + arrived,
                replacesFolder = draft.editingFolder.takeIf { whole },
                replacesUid = draft.editingUid.takeIf { whole },
            )
            val written = runCatching { UnsentDrafts.write(context, message) }.isSuccess
            val delivered = runCatching { UnsentDrafts.deliver(context, message, accessToken) }
            UnsentDrafts.close(keptAs)
            delivered.onFailure {
                AppFeedback.show(if (written) keptHereMessage else notKeptMessage)
            }.onSuccess { saved ->
                if (saved == null) {
                    AppFeedback.show(savedMessage)
                } else {
                    AppFeedback.show(savedMessage, actionLabel = deleteLabel) {
                        CoroutineScope(Dispatchers.IO).launch {
                            val moved = runCatching { OutlookImap.deleteMessages(fromEmail, accessToken, saved.first, listOf(saved.second)) }
                            AppFeedback.show(if (moved.isSuccess) deletedMessage else notDeletedMessage)
                        }
                    }
                }
            }
        }
    }

    fun leave() {
        keepAsDraft()
        onBack()
    }

    BackHandler(onBack = ::leave)
    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        AppTopBar(
            title = "",
            leading = {
                IconButton(onClick = ::leave) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.action_back))
                }
            },
            actions = {
                IconButton(onClick = { pickFiles() }) {
                    Icon(Icons.Outlined.AttachFile, contentDescription = stringResource(R.string.mail_add_attachment))
                }
                if (sending) {
                    LoadingSpinner(Modifier.padding(horizontal = Spacing.oneHalf), size = 24.dp)
                } else {
                    IconButton(onClick = { send() }, enabled = !restoringAttachments) {
                        Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = stringResource(R.string.action_send))
                    }
                }
                MoreMenu {
                    Item(stringResource(R.string.mail_discard_draft)) {
                        val written = (to + cc + bcc).isNotEmpty() ||
                            listOf(typingTo, typingCc, typingBcc, subject).any { it.isNotBlank() } || wrote() ||
                            attachments.isNotEmpty()
                        if (written) {
                            confirmingDiscard = true
                        } else {
                            discarded = true
                            UnsentDrafts.finish(context, keptAs)
                            forgetOriginalDraft()
                            onBack()
                        }
                    }
                }
            },
        )
        Column(modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())) {
            HeaderRow(label = stringResource(R.string.mail_from)) {
                Text(
                    fromEmail,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            RecipientField(
                label = stringResource(R.string.mail_to),
                recipients = to,
                onRecipientsChange = { to = it },
                typed = typingTo,
                onTypedChange = { typingTo = it },

                trailing = {
                    IconButton(onClick = { showCcBcc = !showCcBcc }, modifier = Modifier.size(32.dp)) {
                        Icon(
                            if (showCcBcc) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = stringResource(R.string.mail_add_cc_bcc),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
            if (showCcBcc) {
                RecipientField(
                    label = stringResource(R.string.mail_field_cc),
                    recipients = cc,
                    onRecipientsChange = { cc = it },
                    typed = typingCc,
                    onTypedChange = { typingCc = it },
                )
                RecipientField(
                    label = stringResource(R.string.mail_field_bcc),
                    recipients = bcc,
                    onRecipientsChange = { bcc = it },
                    typed = typingBcc,
                    onTypedChange = { typingBcc = it },
                )
            }
            HeaderField(
                label = stringResource(R.string.mail_field_subject),
                value = subject,
                onValueChange = { subject = it },
            )

            val attachmentCount = pendingAttachments.size + attachments.size
            if (attachmentCount > 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.oneHalf)
                        .bleed(Spacing.half)
                        .clip(AppShapes.small)
                        .clickable { attachmentsOpen = !attachmentsOpen }
                        .padding(horizontal = Spacing.half, vertical = Spacing.default),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.AttachFile, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    Text(
                        pluralStringResource(R.plurals.mail_attachment_count, attachmentCount, attachmentCount),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f).padding(start = Spacing.half),
                    )
                    Icon(
                        if (attachmentsOpen) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (attachmentsOpen) {
                    pendingAttachments.forEach { pending ->
                        AttachmentLine(pending.filename, pending.sizeBytes, loading = true, onRemove = null)
                    }
                    attachments.forEachIndexed { index, attachment ->
                        AttachmentLine(attachment.filename, attachment.bytes.size.toLong(), loading = false) {
                            attachments = attachments.toMutableList().also { it.removeAt(index) }
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }

            BasicTextField(
                value = body,
                onValueChange = { body = it },
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                decorationBox = { field ->
                    if (bodyText(body).isEmpty()) {
                        Text(stringResource(R.string.mail_compose_body), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    field()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 160.dp)
                    .padding(horizontal = Spacing.oneHalf, vertical = Spacing.oneHalf),
            )

            if (draft.quotedText.isNotBlank() || draft.quotedHtml != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                draft.quoteHeader?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = Spacing.oneHalf, vertical = Spacing.default),
                    )
                }
                QuotedMessage(
                    html = draft.quotedHtml,
                    text = draft.quotedText,
                    images = draft.quotedImages,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    if (confirmingDiscard) {
        ConfirmDialog(
            title = stringResource(R.string.mail_discard_draft_title),
            onDismissRequest = { confirmingDiscard = false },
            confirmLabel = stringResource(R.string.mail_discard_draft),
            onConfirm = {
                confirmingDiscard = false
                discarded = true
                UnsentDrafts.finish(context, keptAs)
                forgetOriginalDraft()
                onBack()
            },
            dismissLabel = stringResource(R.string.action_cancel),
        ) {}
    }
}

private class Flag {
    @Volatile
    var on = false
}

@OptIn(ExperimentalUuidApi::class)
private fun newId() = Uuid.random().toString()

private fun bodyText(body: Any): String = if (body is TextFieldValue) body.text else body.toString()

private fun splitAddresses(raw: String): List<String> = raw.split(",", ";").map { it.trim() }.filter { it.isNotBlank() }

@Composable
private fun HeaderRow(label: String, trailing: (@Composable () -> Unit)? = null, field: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = Spacing.oneHalf, vertical = Spacing.half),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (label.isNotEmpty()) {
            Text(
                label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.widthIn(min = 53.dp),
            )
        }
        field()
        trailing?.invoke()
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun HeaderField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    HeaderRow(label = "", trailing = trailing) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            decorationBox = { field ->
                if (value.isEmpty()) {
                    Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                field()
            },
            modifier = Modifier.weight(1f),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecipientField(
    label: String,
    recipients: List<String>,
    onRecipientsChange: (List<String>) -> Unit,
    typed: String,
    onTypedChange: (String) -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    val context = platformContext()
    val suggestions = remember(typed, recipients) {
        MailContacts.matching(context, typed).filterNot { contact ->
            recipients.any { it.contains(contact.address, ignoreCase = true) }
        }
    }

    val focus = remember { FocusRequester() }

    fun settle(raw: String) {
        val cleaned = raw.trim().trim(',', ';').trim()
        if (cleaned.isEmpty()) return
        if (recipients.none { it.equals(cleaned, ignoreCase = true) }) onRecipientsChange(recipients + cleaned)
        onTypedChange("")
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { focus.requestFocus() }
            .padding(horizontal = Spacing.oneHalf, vertical = Spacing.half),

        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier.height(32.dp).widthIn(min = 53.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Spacing.quarter),
        ) {
            recipients.forEach { recipient ->
                Box(
                    modifier = Modifier.height(32.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                InputChip(
                    shape = CircleShape,
                    selected = false,
                    onClick = { onRecipientsChange(recipients - recipient) },
                    label = { Text(recipient.substringBefore('<').trim().ifBlank { recipient }, maxLines = 1) },
                    trailingIcon = {
                        Icon(
                            Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.action_cancel),
                            modifier = Modifier.size(16.dp),
                        )
                    },
                )
                }
            }

            Box(
                modifier = Modifier.fillMaxWidth().height(32.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
            BasicTextField(
                value = typed,
                onValueChange = { text ->
                    if (text.endsWith(",") || text.endsWith(";")) settle(text) else onTypedChange(text)
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(
                    imeAction = ImeAction.Done,
                    keyboardType = KeyboardType.Email,
                    autoCorrectEnabled = false,
                ),
                keyboardActions = KeyboardActions(onDone = { settle(typed) }),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(min = 120.dp)
                    .focusRequester(focus)
                    .onPreviewKeyEvent { event ->
                        when {
                            event.type != KeyEventType.KeyDown -> false
                            event.key == Key.Enter -> { settle(typed); true }

                            event.key == Key.Backspace && typed.isEmpty() && recipients.isNotEmpty() -> {
                                onRecipientsChange(recipients.dropLast(1))
                                true
                            }
                            else -> false
                        }
                    },
            )
            }
        }

        trailing?.let {
            Box(modifier = Modifier.height(32.dp), contentAlignment = Alignment.Center) { it() }
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

    suggestions.forEach { contact ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { settle(contact.display) }
                .padding(horizontal = Spacing.oneHalf, vertical = Spacing.default),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Outlined.Person,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Column(modifier = Modifier.weight(1f).padding(start = Spacing.default)) {
                if (contact.name.isNotBlank()) {
                    Text(contact.name, style = MaterialTheme.typography.bodyMedium)
                }
                Text(
                    contact.address,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            contact.from?.let { course ->
                Text(
                    course,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

private fun fullText(written: String, draft: ComposeDraft): String = buildString {
    append(written)
    if (draft.quotedText.isBlank()) return@buildString
    append("\n\n")
    draft.quoteHeader?.let { append(it).append('\n') }
    append(draft.quotedText.lines().joinToString("\n") { "> $it" })
}

private fun fullHtml(written: String, draft: ComposeDraft): String? {
    val quotes = draft.quotedText.isNotBlank() || draft.quotedHtml != null
    val writtenHtml = MailSignature.linked(escapeHtml(written).replace("\n", "<br>"))
    if (!quotes && writtenHtml == null) return null
    return buildString {
        append("<html><body>")
        append(writtenHtml ?: escapeHtml(written).replace("\n", "<br>"))
        if (!quotes) {
            append("</body></html>")
            return@buildString
        }
        val quoted = draft.quotedHtml ?: "<pre style=\"white-space:pre-wrap;font-family:inherit\">${escapeHtml(draft.quotedText)}</pre>"
        draft.quoteHeader?.let { append("<p>").append(escapeHtml(it)).append("</p>") }
        append("<blockquote style=\"margin:0 0 0 8px;padding-left:12px;border-left:2px solid #888\">")
        append(quoted)
        append("</blockquote></body></html>")
    }
}

@Composable
private fun AttachmentLine(name: String, size: Long, loading: Boolean, onRemove: (() -> Unit)?) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = Spacing.oneHalf, end = Spacing.half, top = Spacing.quarter, bottom = Spacing.quarter),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) {
            LoadingSpinner(size = 18.dp)
        } else {
            Icon(Icons.Outlined.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            name,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = Spacing.half),
        )
        Text(
            formatAttachmentSize(size),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = Spacing.half),
        )
        if (onRemove != null) {
            IconButton(onClick = onRemove) {
                Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.action_cancel))
            }
        } else {
            Spacer(Modifier.size(48.dp))
        }
    }
}

@Composable
private fun QuotedMessage(
    html: String?,
    text: String,
    images: Map<String, MailInlineImage>,
    modifier: Modifier = Modifier,
) {
    MailPlatform.quotedMessage?.invoke(html, text, images, modifier)
}
