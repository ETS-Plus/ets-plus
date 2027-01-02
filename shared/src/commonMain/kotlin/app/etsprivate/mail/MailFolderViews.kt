package app.etsprivate.mail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.etsprivate.res.R
import app.etsprivate.res.pluralStringResource
import app.etsprivate.res.stringResource
import app.etsprivate.settings.StudentName
import app.etsprivate.ui.AppBottomSheet
import app.etsprivate.ui.ClearButton
import app.etsprivate.ui.MoreMenu
import app.etsprivate.ui.NoticeDot
import app.etsprivate.ui.PlainField
import app.etsprivate.ui.bleed
import app.etsprivate.ui.groupColor
import app.etsprivate.ui.inShape
import app.etsprivate.ui.pageColor
import app.etsprivate.ui.platform.platformContext
import app.etsprivate.ui.theme.AppShapes
import app.etsprivate.ui.theme.Spacing
import kotlinx.coroutines.flow.first

@Composable
fun FolderDrawerContent(unread: Map<String, Int>, folders: List<MailFolderInfo>, currentFolder: String, onSelectFolder: (String) -> Unit) {
    ModalDrawerSheet(
        drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        windowInsets = WindowInsets.statusBars,
    ) {
        Text(
            stringResource(R.string.tab_mail),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 28.dp, end = 28.dp, top = 20.dp, bottom = Spacing.default),
        )
        folders.forEach { info ->
            val name = info.fullName
            NavigationDrawerItem(
                label = { Text(folderLabel(info)) },
                icon = { Icon(folderIcon(info), contentDescription = null) },

                badge = { if ((unread[name] ?: 0) > 0) UnreadDot() },
                selected = name == currentFolder,
                onClick = { onSelectFolder(name) },
                modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
            )
        }
    }
}

@Composable
fun FolderHeader(
    menuDot: Boolean,
    title: String,
    onOpenDrawer: () -> Unit,
    query: String?,
    onQueryChange: (String?) -> Unit,
) {
    val context = platformContext()
    val searching = query != null
    val focus = remember { FocusRequester() }
    LaunchedEffect(searching) { if (searching) focus.requestFocus() }
    Column(modifier = Modifier.fillMaxWidth().background(pageColor)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = if (searching) Spacing.oneHalf else Spacing.quarter, end = Spacing.oneHalf, top = 20.dp, bottom = Spacing.half),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!searching) {
                IconButton(onClick = onOpenDrawer) {
                    Box {
                        Icon(Icons.Outlined.Menu, contentDescription = stringResource(R.string.mail_open_folders))
                        if (menuDot) UnreadDot(Modifier.align(Alignment.TopEnd).offset(x = 1.dp, y = 2.dp))
                    }
                }
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = if (searching) 0.dp else Spacing.half, end = if (searching) 0.dp else Spacing.oneHalf)
                    .height(48.dp)
                    .clip(CircleShape)
                    .background(groupColor)
                    .then(if (searching) Modifier else Modifier.clickable { onQueryChange("") })
                    .padding(horizontal = Spacing.half),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (searching) {
                    Icon(
                        Icons.Outlined.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = Spacing.default, end = Spacing.quarter),
                    )
                    PlainField(
                        query.orEmpty(),
                        onQueryChange,
                        stringResource(R.string.mail_search_in),
                        Modifier.weight(1f).padding(end = Spacing.half).focusRequester(focus),
                    )

                    ClearButton { onQueryChange(if (query.isNullOrEmpty()) null else "") }
                } else {
                    Text(
                        stringResource(R.string.mail_search_in),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            if (!searching) {
                val name = StudentName.shown(context).orEmpty()
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        StudentName.initials(name).ifEmpty { "?" },
                        style = MaterialTheme.typography.titleMedium.inShape(),
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
        }
        if (searching) {
            Spacer(Modifier.height(16.dp))
        } else {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 20.dp, top = Spacing.oneHalf, bottom = Spacing.oneHalf),
            )
        }
    }
}

@Composable
fun SelectionActionBar(
    count: Int,
    role: MailFolderRole,
    onClose: () -> Unit,
    onMarkRead: () -> Unit,
    onMarkUnread: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
    onMove: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().background(pageColor).heightIn(min = 64.dp).padding(horizontal = Spacing.half),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.action_cancel)) }
        Text(pluralStringResource(R.plurals.mail_selection_count, count, count), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))

        val (archiveIcon, archiveLabel) = archiveAction(role)
        IconButton(onClick = onArchive) { Icon(archiveIcon, contentDescription = stringResource(archiveLabel)) }
        IconButton(onClick = onDelete) { Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.mail_swipe_delete)) }
        IconButton(onClick = onMarkRead) { Icon(Icons.Outlined.MarkEmailRead, contentDescription = stringResource(R.string.mail_swipe_toggle_read)) }
        MoreMenu {
            Item(stringResource(R.string.mail_mark_unread), Icons.Outlined.MarkEmailUnread, onClick = onMarkUnread)
            Item(stringResource(R.string.mail_move_to_folder), Icons.AutoMirrored.Outlined.DriveFileMove, onClick = onMove)
        }
    }
}

@Composable
fun MoveToFolderDialog(folders: List<MailFolderInfo>, onDismiss: () -> Unit, onSelect: (MailFolderInfo) -> Unit) {
    AppBottomSheet(
        title = stringResource(R.string.mail_move_to_folder),
        onDismissRequest = onDismiss,
        dismissLabel = stringResource(R.string.action_cancel),
    ) { close ->
        Column {
            folders.forEach { folder ->
                Row(
                    modifier = Modifier.fillMaxWidth().bleed(Spacing.half).clip(AppShapes.small)
                        .clickable { close { onSelect(folder) } }.padding(horizontal = Spacing.half, vertical = Spacing.oneHalf),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(folderIcon(folder), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(folderLabel(folder), modifier = Modifier.padding(start = Spacing.double))
                }
            }
        }
    }
}

@Composable
private fun UnreadDot(modifier: Modifier = Modifier) = NoticeDot(modifier)
