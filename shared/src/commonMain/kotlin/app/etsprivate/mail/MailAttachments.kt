package app.etsprivate.mail

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.etsprivate.platform.PlatformContext
import app.etsprivate.platform.formatString
import app.etsprivate.res.R
import app.etsprivate.res.stringResource
import app.etsprivate.ui.AppFeedback
import app.etsprivate.ui.LoadingSpinner
import app.etsprivate.ui.platform.platformContext
import app.etsprivate.ui.theme.AppShapes
import app.etsprivate.ui.theme.Spacing
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AttachmentsSection(
    email: String,
    accessToken: String,
    folder: String,
    uid: Long,
    attachments: List<MailAttachment>,
    onPreview: (filename: String, mimeType: String, bytes: ByteArray) -> Unit,
) {
    if (attachments.isEmpty()) return
    val context = platformContext()
    val scope = rememberCoroutineScope()
    val savedMessage = stringResource(R.string.mail_attachment_saved)
    val saveFailedMessage = stringResource(R.string.mail_attachment_save_failed)
    val requiresAndroid10Message = stringResource(R.string.mail_attachment_requires_android10)
    val openLabel = stringResource(R.string.action_open)

    var openingPath by remember { mutableStateOf<String?>(null) }
    var savingPath by remember { mutableStateOf<String?>(null) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(start = Spacing.oneHalf, end = Spacing.oneHalf, bottom = Spacing.oneHalf),
        horizontalArrangement = Arrangement.spacedBy(Spacing.default),
    ) {
        attachments.forEach { attachment ->
            Row(
                modifier = Modifier
                    .width(200.dp)
                    .clip(AppShapes.medium)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, AppShapes.medium)
                    .clickable {
                        scope.launch {
                            openOrPreviewAttachment(
                                context, email, accessToken, folder, uid, attachment, onPreview,
                                onLoadingChange = { openingPath = if (it) attachment.path else null },
                                saveFailedMessage,
                            )
                        }
                    }
                    .padding(start = Spacing.oneHalf, top = Spacing.default, bottom = Spacing.default),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (openingPath == attachment.path) {
                    LoadingSpinner()
                } else {
                    Icon(Icons.Outlined.AttachFile, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                }
                Column(modifier = Modifier.weight(1f).padding(start = Spacing.default)) {
                    Text(
                        attachment.filename,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        formatAttachmentSize(attachment.sizeBytes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (savingPath == attachment.path) {
                    LoadingSpinner(Modifier.padding(Spacing.oneHalf), size = 18.dp)
                } else {
                    IconButton(
                        onClick = {
                            scope.launch {
                                saveAttachmentToDownloads(
                                    context, email, accessToken, folder, uid, attachment,
                                    onLoadingChange = { savingPath = if (it) attachment.path else null },
                                    savedMessage, saveFailedMessage, requiresAndroid10Message, openLabel, onPreview,
                                )
                            }
                        },
                    ) {
                        Icon(Icons.Outlined.Download, contentDescription = stringResource(R.string.mail_attachment_saved), modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

private suspend fun openOrPreviewAttachment(
    context: PlatformContext,
    email: String,
    accessToken: String,
    folder: String,
    uid: Long,
    attachment: MailAttachment,
    onPreview: (filename: String, mimeType: String, bytes: ByteArray) -> Unit,
    onLoadingChange: (Boolean) -> Unit,
    saveFailedMessage: String,
) {
    onLoadingChange(true)
    try {
        val (filename, bytes) = withContext(Dispatchers.IO) { OutlookImap.downloadAttachment(email, accessToken, folder, uid, attachment.path) }
        showFile(context, filename, fileType(filename, attachment.mimeType), bytes, onPreview)
    } catch (e: Exception) {
        AppFeedback.show(saveFailedMessage)
    } finally {
        onLoadingChange(false)
    }
}

private suspend fun saveAttachmentToDownloads(
    context: PlatformContext,
    email: String,
    accessToken: String,
    folder: String,
    uid: Long,
    attachment: MailAttachment,
    onLoadingChange: (Boolean) -> Unit,
    savedMessage: String,
    saveFailedMessage: String,
    requiresAndroid10Message: String,
    openLabel: String,
    onPreview: (filename: String, mimeType: String, bytes: ByteArray) -> Unit,
) {
    onLoadingChange(true)
    var open: (() -> Unit)? = null
    val toastMessage = try {
        val (filename, bytes) = withContext(Dispatchers.IO) { OutlookImap.downloadAttachment(email, accessToken, folder, uid, attachment.path) }
        val type = fileType(filename, attachment.mimeType)
        when (withContext(Dispatchers.IO) { MailPlatform.saveFile(context, filename, type, bytes) }) {
            Saved.NEEDS_ANDROID_10 -> requiresAndroid10Message
            Saved.CANCELLED -> null
            Saved.DONE -> {
                open = { showFile(context, filename, type, bytes, onPreview) }
                savedMessage
            }
            Saved.FAILED -> saveFailedMessage
        }
    } catch (e: Exception) {
        saveFailedMessage
    } finally {
        onLoadingChange(false)
    }
    if (toastMessage != null) AppFeedback.show(toastMessage, open?.let { openLabel }, open)
}

internal fun showFile(
    context: PlatformContext,
    filename: String,
    mimeType: String,
    bytes: ByteArray,
    onPreview: (filename: String, mimeType: String, bytes: ByteArray) -> Unit,
) {
    if (isPreviewable(mimeType)) onPreview(filename, mimeType, bytes) else openWithSystemViewer(context, filename, mimeType, bytes)
}

fun isPreviewable(mimeType: String) =
    mimeType.startsWith("image/") || mimeType == "application/pdf" || isMedia(mimeType) || isText(mimeType)

fun isMedia(mimeType: String) = mimeType.startsWith("video/") || mimeType.startsWith("audio/")

fun isText(mimeType: String) =
    mimeType.startsWith("text/") && mimeType != "text/html" ||
        mimeType in setOf("application/json", "application/xml", "application/x-yaml", "application/yaml", "application/toml", "application/x-sh", "application/javascript")

fun formatAttachmentSize(bytes: Long): String = when {
    bytes < 0 -> "?"
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> formatString("%.1f MB", bytes / 1024.0 / 1024.0)
}

fun openWithSystemViewer(context: PlatformContext, filename: String, mimeType: String, bytes: ByteArray) {
    if (MailPlatform.openWithSystemViewer(context, filename, mimeType, bytes)) return
    AppFeedback.show(R.string.mail_attachment_no_app.text, R.string.action_save.text) {
        CoroutineScope(Dispatchers.IO).launch {
            val said = when (MailPlatform.saveFile(context, filename, mimeType, bytes)) {
                Saved.CANCELLED -> return@launch
                Saved.NEEDS_ANDROID_10 -> R.string.mail_attachment_requires_android10
                Saved.DONE -> R.string.mail_attachment_saved
                Saved.FAILED -> R.string.mail_attachment_save_failed
            }
            AppFeedback.show(said.text)
        }
    }
}

@Composable
fun AttachmentPreviewScreen(filename: String, mimeType: String, bytes: ByteArray, onBack: () -> Unit) {
    MailPlatform.attachmentPreview?.invoke(filename, mimeType, bytes, onBack)
}
