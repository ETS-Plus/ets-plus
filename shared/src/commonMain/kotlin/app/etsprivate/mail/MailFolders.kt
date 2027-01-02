package app.etsprivate.mail

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Cake
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Drafts
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.MoveToInbox
import androidx.compose.material.icons.outlined.Outbox
import androidx.compose.material.icons.outlined.Report
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import app.etsprivate.cache.mapObjects
import app.etsprivate.json.JSONArray
import app.etsprivate.json.JSONObject
import app.etsprivate.res.R
import app.etsprivate.res.StringKey
import app.etsprivate.res.stringResource

private val DEFAULT_ROLE_ORDER = listOf(
    MailFolderRole.INBOX, MailFolderRole.SENT, MailFolderRole.DRAFTS,
    MailFolderRole.TRASH, MailFolderRole.JUNK, MailFolderRole.ARCHIVE,
)

fun defaultFolderOrder(allFolders: List<MailFolderInfo>): List<String> =
    DEFAULT_ROLE_ORDER.mapNotNull { role -> allFolders.firstOrNull { it.role == role }?.fullName }

@Composable
fun folderLabel(folder: MailFolderInfo): String = when (folder.role) {
    MailFolderRole.INBOX -> stringResource(R.string.mail_folder_inbox)
    MailFolderRole.SENT -> stringResource(R.string.mail_folder_sent)
    MailFolderRole.DRAFTS -> stringResource(R.string.mail_folder_drafts)
    MailFolderRole.TRASH -> stringResource(R.string.mail_folder_trash)
    MailFolderRole.JUNK -> stringResource(R.string.mail_folder_junk)
    MailFolderRole.ARCHIVE -> stringResource(R.string.mail_folder_archive)

    MailFolderRole.OTHER -> {
        folder.fullName.split('/').joinToString(" / ") { segment ->
            KNOWN_FOLDERS[segment.trim().lowercase()]?.first?.text ?: segment.trim()
        }
    }
}

fun folderIcon(folder: MailFolderInfo) = when (folder.role) {
    MailFolderRole.OTHER ->
        KNOWN_FOLDERS[folder.fullName.substringAfterLast('/').lowercase()]?.second
            ?: KNOWN_FOLDERS[folder.fullName.substringBefore('/').lowercase()]?.second
            ?: Icons.Outlined.Folder
    else -> folderIcon(folder.role)
}

val MailFolderRole.putsBack: Boolean
    get() = this == MailFolderRole.ARCHIVE || this == MailFolderRole.TRASH || this == MailFolderRole.JUNK

fun archiveAction(role: MailFolderRole): Pair<ImageVector, StringKey> =
    if (role.putsBack) Icons.Outlined.MoveToInbox to R.string.mail_move_to_inbox else Icons.Outlined.Archive to R.string.mail_swipe_archive

fun folderIcon(role: MailFolderRole) = when (role) {
    MailFolderRole.INBOX -> Icons.Outlined.Inbox
    MailFolderRole.SENT -> Icons.AutoMirrored.Outlined.Send
    MailFolderRole.DRAFTS -> Icons.Outlined.Drafts
    MailFolderRole.TRASH -> Icons.Outlined.Delete
    MailFolderRole.JUNK -> Icons.Outlined.Report
    MailFolderRole.ARCHIVE -> Icons.Outlined.Archive
    MailFolderRole.OTHER -> Icons.Outlined.Folder
}

private val KNOWN_FOLDERS: Map<String, Pair<StringKey, ImageVector>> = mapOf(
    "calendar" to (R.string.mail_folder_calendar to Icons.Outlined.CalendarMonth),
    "birthdays" to (R.string.mail_folder_birthdays to Icons.Outlined.Cake),
    "united states holidays" to (R.string.mail_folder_holidays to Icons.Outlined.CalendarMonth),
    "contacts" to (R.string.mail_folder_contacts to Icons.Outlined.Contacts),
    "conversation history" to (R.string.mail_folder_conversation_history to Icons.Outlined.Forum),
    "journal" to (R.string.mail_folder_journal to Icons.Outlined.MenuBook),
    "notes" to (R.string.mail_folder_notes to Icons.Outlined.StickyNote2),
    "outbox" to (R.string.mail_folder_outbox to Icons.Outlined.Outbox),
    "tasks" to (R.string.mail_folder_tasks to Icons.Outlined.TaskAlt),
)

fun encodeFolderInfos(folders: List<MailFolderInfo>): String =
    JSONArray(folders.map { JSONObject().put("fullName", it.fullName).put("role", it.role.name) }).toString()

fun decodeFolderInfos(json: String): List<MailFolderInfo> = JSONArray(json).mapObjects {
    MailFolderInfo(it.getString("fullName"), runCatching { MailFolderRole.valueOf(it.getString("role")) }.getOrDefault(MailFolderRole.OTHER))
}

fun escapeHtml(raw: String): String = raw
    .replace("&", "&amp;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")
