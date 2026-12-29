@file:OptIn(ExperimentalComposeUiApi::class)

package app.etsprivate.mail

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.Forward
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.automirrored.outlined.ReplyAll
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Drafts
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.outlined.MoveToInbox
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Report
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.etsprivate.cache.MemoryCache
import app.etsprivate.cache.loadCached
import app.etsprivate.compat.Date
import app.etsprivate.compat.Locale
import app.etsprivate.compat.SimpleDateFormat
import app.etsprivate.platform.PlatformContext
import app.etsprivate.res.R
import app.etsprivate.res.stringResource
import app.etsprivate.ui.AppFeedback
import app.etsprivate.ui.CenteredMessage
import app.etsprivate.ui.Clock
import app.etsprivate.ui.CopyableValue
import app.etsprivate.ui.FullScreenLoading
import app.etsprivate.ui.InAppBrowser
import app.etsprivate.ui.MoreMenu
import app.etsprivate.ui.MoreMenuScope
import app.etsprivate.ui.PreparingOverlay
import app.etsprivate.ui.groupColor
import app.etsprivate.ui.pageColor
import app.etsprivate.ui.platform.platformContext
import app.etsprivate.ui.platform.shareText
import app.etsprivate.ui.platform.windowContext
import app.etsprivate.ui.rememberDelayedLoading
import app.etsprivate.ui.theme.AppShapes
import app.etsprivate.ui.theme.Spacing
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun MessageDetailScreen(
    email: String,
    accessToken: String,
    folder: MailFolderInfo,
    message: MailMessage,
    moveTargets: List<MailFolderInfo>,
    onBack: () -> Unit,
    onCompose: (ComposeDraft) -> Unit,
    onMoveToFolder: (MailFolderInfo) -> Unit,
    onDelete: () -> Unit,
    onArchive: () -> Unit,
    onMarkUnread: () -> Unit,
    onToggleStar: () -> Unit,

    visible: Boolean = true,
) {
    val context = platformContext()

    val bodyKey = "mail/body/$email/${folder.fullName}/${message.uid}"
    var body by remember(message.uid) { mutableStateOf(MemoryCache.get<MailBody>(bodyKey)) }
    var failed by remember(message.uid) { mutableStateOf(false) }

    var reloadKey by remember(message.uid) { mutableIntStateOf(0) }

    var openLink by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<Triple<String, String, ByteArray>?>(null) }

    var pictures by remember(message.uid) { mutableStateOf(folder.role != MailFolderRole.JUNK) }

    LaunchedEffect(message.uid) { MailPlatform.clearNotification(context, message.uid) }
    LaunchedEffect(message.uid, reloadKey) {
        failed = false
        try {
            loadCached(
                key = bodyKey,
                decode = ::decodeBody,
                encode = ::encodeBody,
                fetch = { withContext(Dispatchers.IO) { OutlookImap.fetchBody(email, accessToken, folder.fullName, message.uid) } },
                render = { body = it },
            )
        } catch (e: Exception) {
            if (body == null) failed = true
        }
    }

    openLink?.let { url ->
        InAppBrowser(url = url, onBack = { openLink = null })
        return
    }
    preview?.let { (filename, mimeType, bytes) ->
        AttachmentPreviewScreen(filename = filename, mimeType = mimeType, bytes = bytes, onBack = { preview = null })
        return
    }

    val current = body

    if (folder.role == MailFolderRole.DRAFTS) {
        BackHandler(enabled = visible, onBack = onBack)
        if (current != null) {
            LaunchedEffect(current) { onCompose(reopenedDraft(message, current, folder.fullName)) }
        } else {
            Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
                if (failed) CenteredMessage(stringResource(R.string.mail_error_load_message)) else FullScreenLoading()
            }
        }
        return
    }

    var closingForDelete by remember(message.uid) { mutableStateOf(false) }
    val closeAlpha by animateFloatAsState(
        targetValue = if (closingForDelete) 0f else 1f,
        animationSpec = tween(200),
        label = "message-delete-fade",
    )
    LaunchedEffect(closingForDelete) {
        if (closingForDelete) {
            delay(200)
            onDelete()
        }
    }

    var headerHeightPx by remember { mutableFloatStateOf(0f) }
    val textScroll = rememberScrollState()
    val headerOffset = if (current?.html != null) 0f else -textScroll.value.toFloat().coerceIn(0f, headerHeightPx)

    BackHandler(enabled = visible, onBack = onBack)
    Column(modifier = Modifier.fillMaxSize().alpha(closeAlpha).background(pageColor)) {
        MessageBar(message, current, pictures, folder, moveTargets, onBack, onMoveToFolder, { closingForDelete = true }, onArchive, onMarkUnread, onToggleStar)

        Box(modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds()) {
            MessageBody(
                body = current,
                pictures = pictures,
                failed = failed,
                topSpace = with(LocalDensity.current) { headerHeightPx.toDp() },
                textScroll = textScroll,
                visible = visible,
                onRetry = { reloadKey++ },
                onLink = { openLinkFromMail(context, it) { inApp -> openLink = inApp } },
            )
            if (current != null) {
                Column(
                    modifier = Modifier.fillMaxWidth()
                        .zIndex(1f)
                        .offset { IntOffset(0, headerOffset.roundToInt()) }
                        .onGloballyPositioned { if (it.size.height > 0) headerHeightPx = it.size.height.toFloat() }
                        .background(pageColor),
                ) {
                    SubjectRow(message, folderLabel(folder), onToggleStar)
                    SenderCard(email, message, current, pictures, folder.fullName, onCompose, onToggleStar)
                    Box(modifier = Modifier.fillMaxWidth().background(groupColor)) {
                        AttachmentsSection(email, accessToken, folder.fullName, message.uid, current.attachments, onPreview = { f, m, b -> preview = Triple(f, m, b) })
                    }
                    val hidden = remember(current.html) { current.html?.let(::hasRemotePictures) == true }
                    if (hidden && !pictures) {
                        Box(modifier = Modifier.fillMaxWidth().background(groupColor).padding(horizontal = Spacing.default)) {
                            TextButton(onClick = { pictures = true }) {
                                Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.padding(end = Spacing.default))
                                Text(stringResource(R.string.mail_show_pictures))
                            }
                        }
                    }
                }
            }
        }

        if (current != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(pageColor)
                    .padding(horizontal = Spacing.oneHalf, vertical = Spacing.default),
                horizontalArrangement = Arrangement.spacedBy(Spacing.default),
            ) {
                ReplyPill(stringResource(R.string.mail_reply), GmailIcons.Reply, Modifier.weight(1f)) { onCompose(replyDraft(context, email, message, current, all = false)) }
                ReplyPill(stringResource(R.string.mail_forward), GmailIcons.Forward, Modifier.weight(1f)) { onCompose(forwardDraft(context, message, current, folder.fullName)) }
            }
        }
    }
}

@Composable
private fun MessageBar(
    message: MailMessage,
    body: MailBody?,
    pictures: Boolean,
    folder: MailFolderInfo,
    moveTargets: List<MailFolderInfo>,
    onBack: () -> Unit,
    onMoveToFolder: (MailFolderInfo) -> Unit,
    onDelete: () -> Unit,
    onArchive: () -> Unit,
    onMarkUnread: () -> Unit,
    onToggleStar: () -> Unit,
) {
    val context = platformContext()
    val print = printer(message, body, pictures)
    val scope = rememberCoroutineScope()
    var moving by remember { mutableStateOf(false) }
    var preparingShare by remember { mutableStateOf(false) }
    if (preparingShare) PreparingOverlay(stringResource(R.string.action_preparing_share))
    if (moving) {
        MoveToFolderDialog(
            folders = moveTargets,
            onDismiss = { moving = false },
            onSelect = { target ->
                moving = false
                onMoveToFolder(target)
            },
        )
    }
    Row(
        modifier = Modifier.fillMaxWidth().height(64.dp).padding(start = Spacing.quarter, end = Spacing.half),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.action_back))
        }
        Spacer(Modifier.weight(1f))

        if (folder.role != MailFolderRole.ARCHIVE) {
            IconButton(onClick = onArchive) {
                Icon(Icons.Outlined.Archive, contentDescription = stringResource(R.string.mail_swipe_archive))
            }
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Outlined.Delete, contentDescription = stringResource(if (folder.role == MailFolderRole.TRASH) R.string.action_delete_forever else R.string.mail_swipe_delete))
        }
        IconButton(onClick = onMarkUnread) {
            Icon(Icons.Outlined.MarkEmailUnread, contentDescription = stringResource(R.string.mail_mark_unread))
        }
        MoreMenu {
            Item(stringResource(R.string.mail_move_to_folder), Icons.AutoMirrored.Outlined.DriveFileMove) { moving = true }
            moveTargets.firstOrNull { it.role == MailFolderRole.INBOX }?.let { inbox ->
                Item(stringResource(R.string.mail_move_to_inbox), Icons.Outlined.MoveToInbox) { onMoveToFolder(inbox) }
            }
            StarItem(message, onToggleStar)
            if (body != null) {
                Divider()
                Item(stringResource(R.string.mail_print), Icons.Outlined.Print, onClick = print)
                Item(stringResource(R.string.action_share_text), Icons.Outlined.Share) {
                    shareText(context, "${message.subject}\n\n${quotableText(body)}", message.subject)
                }
                Item(stringResource(R.string.action_share_image), Icons.Outlined.Image) {
                    scope.launch {
                        preparingShare = true

                        val shared = MailPlatform.shareHtmlPicture(context, body.asPage(pictures), "message", body.inlineImages.mapValues { it.value.mimeType to it.value.base64 })
                        preparingShare = false
                        if (!shared) AppFeedback.show(R.string.action_share_failed.text)
                    }
                }
            }
            moveTargets.firstOrNull { it.role == MailFolderRole.JUNK }?.let { junk ->
                Divider()
                Item(stringResource(R.string.mail_report_spam), Icons.Outlined.Report, MaterialTheme.colorScheme.error) { onMoveToFolder(junk) }
            }
        }
    }
}

@Composable
private fun printer(message: MailMessage, body: MailBody?, pictures: Boolean): () -> Unit {
    val window = windowContext()
    return { if (body != null) MailPlatform.print(window, message.subject, body.asPage(pictures)) }
}

@Composable
private fun MoreMenuScope.StarItem(message: MailMessage, onToggleStar: () -> Unit) =
    Item(stringResource(if (message.isStarred) R.string.mail_unstar else R.string.mail_star), if (message.isStarred) Icons.Filled.Star else Icons.Outlined.StarBorder, onClick = onToggleStar)

@Composable
private fun MessageBody(
    body: MailBody?,
    pictures: Boolean,
    failed: Boolean,
    topSpace: Dp,
    textScroll: ScrollState,
    visible: Boolean,
    onRetry: () -> Unit,
    onLink: (String) -> Unit,
) {
    val showLoading = rememberDelayedLoading(body == null && !failed)
    Box(modifier = Modifier.fillMaxSize().background(groupColor)) {
        when {
            failed -> Column(
                modifier = Modifier.fillMaxSize().padding(Spacing.oneHalf),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(stringResource(R.string.mail_error_load_message), color = MaterialTheme.colorScheme.error)
                Button(onClick = onRetry, modifier = Modifier.padding(top = Spacing.oneHalf)) {
                    Text(stringResource(R.string.action_retry))
                }
            }
            body == null -> if (showLoading) FullScreenLoading()

            !body.html.isNullOrBlank() -> Box(modifier = Modifier.fillMaxSize().padding(top = topSpace)) {
                MailPlatform.htmlBody?.invoke(body.html, pictures, body.inlineImages, onLink, visible)
            }
            else -> Column(modifier = Modifier.fillMaxSize().verticalScroll(textScroll)) {
                Spacer(Modifier.height(topSpace))
                Text(
                    linkedText(body.text, onLink),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(Spacing.oneHalf),
                )
            }
        }
    }
}

@Composable
private fun SubjectRow(message: MailMessage, folderName: String, onToggleStar: () -> Unit) {
    var expanded by remember(message.uid) { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.Top) {
        FlowRow(
            modifier = Modifier.weight(1f).padding(start = 20.dp, top = Spacing.half, bottom = Spacing.oneHalf),
            horizontalArrangement = Arrangement.spacedBy(Spacing.default),
            verticalArrangement = Arrangement.spacedBy(Spacing.half),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                message.subject,
                style = MaterialTheme.typography.titleLarge,
                maxLines = if (expanded) Int.MAX_VALUE else 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { expanded = !expanded },
            )
            if (folderName.isNotBlank()) {
                Text(
                    folderName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.tertiaryContainer)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
        IconButton(onClick = onToggleStar, modifier = Modifier.padding(end = Spacing.quarter)) { StarIcon(message.isStarred) }
    }
}

@Composable
private fun SenderCard(email: String, message: MailMessage, body: MailBody, pictures: Boolean, folder: String, onCompose: (ComposeDraft) -> Unit, onToggleStar: () -> Unit) {
    val context = platformContext()
    val locale = Locale.getDefault()
    val yesterday = stringResource(R.string.mail_yesterday)
    val print = printer(message, body, pictures)
    var open by remember(message.uid) { mutableStateOf(false) }
    val from = body.from?.let { OwnName.seen(context, it) }
    val sender = from?.display?.takeIf { it.isNotBlank() } ?: message.from.ifBlank { stringResource(R.string.mail_unknown_sender) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(AppShapes.sheet)
            .background(groupColor)
            .padding(start = Spacing.oneHalf, end = Spacing.half, top = Spacing.oneHalf, bottom = Spacing.default),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SenderAvatar(sender)
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    sender,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (message.date > 0) {
                    Text(
                        remember(message.date, locale) { mailTime(message.date, locale, Clock.pattern(context), yesterday) },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier.padding(start = Spacing.default),
                    )
                }
            }
            val (me, others) = body.to.partition { it.address.equals(email, ignoreCase = true) }
            val names = others.joinToString(", ") { OwnName.seen(context, it).display.ifBlank { it.address } }
            Row(
                modifier = Modifier.clip(AppShapes.small).clickable { open = !open },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val toMe = stringResource(R.string.mail_to_me)
                Text(
                    if (me.isNotEmpty() && names.isEmpty()) toMe else stringResource(R.string.mail_to_names, names.ifBlank { toMe }),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Icon(
                    if (open) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        MoreMenu {
            Item(stringResource(R.string.mail_reply), GmailIcons.Reply) { onCompose(replyDraft(context, email, message, body, all = false)) }
            Item(stringResource(R.string.mail_reply_all), GmailIcons.ReplyAll) { onCompose(replyDraft(context, email, message, body, all = true)) }
            Item(stringResource(R.string.mail_forward), GmailIcons.Forward) { onCompose(forwardDraft(context, message, body, folder)) }
            Divider()
            StarItem(message, onToggleStar)
            Item(stringResource(R.string.mail_print), Icons.Outlined.Print, onClick = print)
        }
    }
    if (open) Addresses(message, body, from)
}

@Composable
private fun Addresses(message: MailMessage, body: MailBody, from: MailAddress?) {
    val context = platformContext()
    val locale = Locale.getDefault()
    var all by remember(message.uid) { mutableStateOf(false) }
    val recipients = body.to.map { stringResource(R.string.mail_to) to OwnName.seen(context, it) } +
        body.cc.map { stringResource(R.string.mail_field_cc) to OwnName.seen(context, it) }
    val shown = if (all) recipients else recipients.take(3)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(groupColor)
            .padding(horizontal = Spacing.oneHalf, vertical = Spacing.default)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, AppShapes.medium)
            .padding(Spacing.oneHalf)
            .heightIn(max = 220.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        if (from != null) AddressRow(stringResource(R.string.mail_from), from)
        shown.forEach { (label, address) -> AddressRow(label, address) }
        if (recipients.size > shown.size) {
            Text(
                stringResource(R.string.mail_more_recipients, recipients.size - shown.size),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(AppShapes.small)
                    .clickable { all = true }
                    .padding(vertical = Spacing.quarter),
            )
        }
        if (message.date > 0) {
            Text(
                "${stringResource(R.string.mail_date)}: " + remember(message.date, locale) {
                    SimpleDateFormat(Clock.withTime(context, "EEEE d MMMM yyyy, HH:mm"), locale).format(Date(message.date))
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Spacing.quarter),
            )
        }
    }
}

@Composable
private fun ReplyPill(label: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier.height(56.dp),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1, modifier = Modifier.padding(start = Spacing.default))
    }
}

@Composable
private fun AddressRow(label: String, address: MailAddress) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("$label: ", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        CopyableValue(
            value = if (address.name.isNotBlank()) "${address.name} <${address.address}>" else address.address,
            label = label,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

fun openLinkFromMail(context: PlatformContext, url: String, openHere: (String) -> Unit) =
    MailPlatform.openLink(context, url, openHere)
