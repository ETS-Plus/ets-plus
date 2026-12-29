@file:OptIn(ExperimentalComposeUiApi::class)

package app.etsprivate.mail

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Drafts
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.etsprivate.auth.MicrosoftOAuth
import app.etsprivate.auth.MicrosoftSignIn
import app.etsprivate.auth.TokenStore
import app.etsprivate.res.R
import app.etsprivate.res.pluralStringResource
import app.etsprivate.res.stringResource
import app.etsprivate.settings.Settings
import app.etsprivate.ui.AppFeedback
import app.etsprivate.ui.CenteredMessage
import app.etsprivate.ui.ConfirmDialog
import app.etsprivate.ui.FullScreenLoading
import app.etsprivate.ui.GroupGap
import app.etsprivate.ui.GroupMargin
import app.etsprivate.ui.LoadingSpinner
import app.etsprivate.ui.groupColor
import app.etsprivate.ui.groupShape
import app.etsprivate.ui.pageColor
import app.etsprivate.ui.platform.platformContext
import app.etsprivate.ui.rememberDelayedLoading
import app.etsprivate.ui.theme.AppShapes
import app.etsprivate.ui.theme.Spacing
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
fun MailScreen(
    openFolder: String? = null,
    openUid: Long? = null,
    onOpenHandled: () -> Unit = {},

    shared: ComposeDraft? = null,
    onSharedHandled: () -> Unit = {},

    visible: Boolean = true,
) {
    val context = platformContext()
    val scope = rememberCoroutineScope()

    val listState = rememberLazyListState()
    val mailbox = remember { Mailbox(context, scope, listState) }
    var composeDraft by remember { mutableStateOf<ComposeDraft?>(null) }

    LaunchedEffect(TokenStore.revision) { mailbox.readSignIn() }

    LaunchedEffect(openUid, openFolder) {
        val uid = openUid ?: return@LaunchedEffect
        openFolder?.let(mailbox::openFolder)
        mailbox.awaitedUid = uid
        onOpenHandled()
    }

    LaunchedEffect(mailbox.tokens == null) { if (mailbox.tokens == null) composeDraft = null }
    LaunchedEffect(shared) {
        composeDraft = shared ?: return@LaunchedEffect
        onSharedHandled()
    }

    val tokens = mailbox.tokens
    if (tokens == null) {
        MicrosoftSignIn(
            account = MAIL_ACCOUNT,
            config = MicrosoftOAuth.MAIL,
            message = stringResource(R.string.not_signed_in_mail),
            failedMessage = stringResource(R.string.mail_error_token_exchange),
            status = mailbox.status,
            onStatus = { mailbox.status = it },
            onSignedIn = mailbox::signIn,
        )
        return
    }

    val currentFolder = mailbox.currentFolder
    LaunchedEffect(tokens) { mailbox.loadFolders() }
    LaunchedEffect(currentFolder) { listState.scrollToItem(0) }
    LaunchedEffect(tokens, currentFolder) { mailbox.load() }
    LaunchedEffect(tokens, mailbox.folderOrder) { mailbox.refreshUnread() }
    LaunchedEffect(currentFolder) { mailbox.loadOlderAtTheEnd() }
    LaunchedEffect(mailbox.search.query?.trim(), currentFolder, mailbox.search.from) { mailbox.searchServer() }
    LaunchedEffect(mailbox.messages) { mailbox.restoreOpened() }
    LaunchedEffect(mailbox.awaitedUid, tokens, currentFolder) { mailbox.lookForAwaited() }
    LaunchedEffect(mailbox.awaitedUid, mailbox.messages) { mailbox.openAwaited() }

    val pollInterval = remember { Settings.getMailPollInterval(context) }
    LaunchedEffect(tokens, currentFolder) {
        while (pollInterval.minutes > 0) {
            delay(pollInterval.minutes * 60_000L)
            mailbox.refresh(background = true)
        }
    }

    composeDraft?.let { draft ->
        fun closeCompose() {
            composeDraft = null
            if (draft.editingUid != null) mailbox.close()
        }
        ComposeMailScreen(
            fromEmail = mailbox.email,
            accessToken = tokens.accessToken,
            draft = draft,
            onBack = ::closeCompose,
            onSent = ::closeCompose,
        )
        return
    }

    var lastOpened by remember { mutableStateOf<MailMessage?>(null) }

    val opened = mailbox.opened
    if (opened != null && opened != lastOpened) lastOpened = opened
    Box(modifier = Modifier.fillMaxSize()) {
        lastOpened?.let { message ->
            val uids = setOf(message.uid)
            MessageDetailScreen(
                email = mailbox.email,
                accessToken = tokens.accessToken,
                folder = mailbox.folderInfo,
                message = message,
                moveTargets = mailbox.moveTargets,
                visible = visible && opened?.uid == message.uid,
                onBack = mailbox::close,
                onCompose = { composeDraft = it },
                onMoveToFolder = { target -> mailbox.close(); mailbox.move(uids, target) },

                onDelete = { mailbox.close(); mailbox.delete(uids) },
                onArchive = { mailbox.close(); mailbox.archive(uids) },
                onMarkUnread = {
                    mailbox.close()
                    if (mailbox.latest(message).isRead) mailbox.markRead(uids, false)
                },
                onToggleStar = { mailbox.toggleStar(mailbox.latest(message)) },
            )
        }

        if (opened == null) FolderPage(mailbox, listState, onCompose = { composeDraft = ComposeDraft() })
    }
}

@Composable
private fun FolderPage(mailbox: Mailbox, listState: LazyListState, onCompose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val search = mailbox.search
    val selected = mailbox.selectedUids
    var confirmingEmpty by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf(false) }

    FolderDialogs(mailbox, confirmingEmpty, { confirmingEmpty = false }, moving, { moving = false })
    BackHandler(enabled = drawerState.isOpen) { scope.launch { drawerState.close() } }
    BackHandler(enabled = selected.isNotEmpty()) { mailbox.selectedUids = emptySet() }

    BackHandler(enabled = search.query != null) { search.type(null) }

    val statusBarPx = WindowInsets.statusBars.getTop(LocalDensity.current)
    ModalNavigationDrawer(
        modifier = Modifier.layout { measurable, constraints ->
            val placeable = measurable.measure(
                constraints.copy(
                    minHeight = constraints.minHeight + statusBarPx,
                    maxHeight = if (constraints.hasBoundedHeight) constraints.maxHeight + statusBarPx else constraints.maxHeight,
                ),
            )
            layout(placeable.width, placeable.height - statusBarPx) { placeable.place(0, -statusBarPx) }
        },
        drawerState = drawerState,
        drawerContent = {
            FolderDrawerContent(
                unread = mailbox.unreadCounts,
                folders = mailbox.folderOrder.map(mailbox::folderNamed),
                currentFolder = mailbox.currentFolder,
                onSelectFolder = { name ->
                    mailbox.openFolder(name)
                    scope.launch { drawerState.close() }
                },
            )
        },
    ) {
        Box(modifier = Modifier.fillMaxSize().padding(top = with(LocalDensity.current) { statusBarPx.toDp() })) {
            Column(modifier = Modifier.fillMaxSize().background(pageColor)) {
                if (selected.isNotEmpty()) {
                    SelectionActionBar(
                        count = selected.size,
                        onClose = { mailbox.selectedUids = emptySet() },
                        onMarkRead = { mailbox.markRead(selected, true) },
                        onMarkUnread = { mailbox.markRead(selected, false) },
                        onArchive = { mailbox.archive(selected) },
                        onDelete = { mailbox.delete(selected) },
                        onMove = { moving = true },
                    )
                } else {
                    FolderHeader(
                        menuDot = mailbox.unreadCounts.values.any { it > 0 },
                        title = folderLabel(mailbox.folderInfo),
                        onOpenDrawer = { scope.launch { drawerState.open() } },
                        query = search.query,
                        onQueryChange = search::type,
                    )
                    if (search.query != null) {
                        SearchFilters(search, mailbox.messages)

                        Box(
                            modifier = Modifier.fillMaxWidth().height(16.dp).padding(horizontal = Spacing.oneHalf),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (search.running) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
                var isRefreshing by remember { mutableStateOf(false) }
                PullToRefreshBox(
                    isRefreshing = isRefreshing,
                    onRefresh = {
                        scope.launch {
                            isRefreshing = true
                            mailbox.pull()
                            isRefreshing = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth().weight(1f),
                ) {
                    FolderMessages(mailbox, listState, onEmpty = { confirmingEmpty = true })
                }
            }
            if (selected.isEmpty()) ComposeButton(listState, onCompose, Modifier.align(Alignment.BottomEnd))
        }
    }
}

@Composable
private fun FolderDialogs(mailbox: Mailbox, confirmingEmpty: Boolean, onEmptyDone: () -> Unit, moving: Boolean, onMoveDone: () -> Unit) {
    if (confirmingEmpty) {
        val junk = mailbox.folderInfo.role == MailFolderRole.JUNK
        ConfirmDialog(
            title = stringResource(if (junk) R.string.mail_empty_junk_title else R.string.mail_empty_trash_title),
            onDismissRequest = onEmptyDone,
            confirmLabel = stringResource(R.string.mail_empty_action),
            onConfirm = {
                onEmptyDone()
                mailbox.empty()
            },
            dismissLabel = stringResource(R.string.action_cancel),
        )
    }
    if (mailbox.askedForever.isNotEmpty()) {
        ConfirmDialog(
            title = stringResource(R.string.mail_delete_forever_title),
            onDismissRequest = { mailbox.askedForever = emptySet() },
            confirmLabel = stringResource(R.string.action_delete_forever),
            onConfirm = mailbox::deleteForever,
            dismissLabel = stringResource(R.string.action_cancel),
        ) {
            val count = mailbox.askedForever.size
            Text(pluralStringResource(R.plurals.mail_delete_forever_message, count, count))
        }
    }
    if (moving) {
        MoveToFolderDialog(
            folders = mailbox.moveTargets,
            onDismiss = onMoveDone,
            onSelect = { target ->
                onMoveDone()
                mailbox.move(mailbox.selectedUids, target)
            },
        )
    }
}

@Composable
private fun FolderMessages(mailbox: Mailbox, listState: LazyListState, onEmpty: () -> Unit) {
    val scope = rememberCoroutineScope()
    val messages = mailbox.messages
    val status = mailbox.status
    val waiting = mailbox.loading && messages.isEmpty()
    val showLoading = rememberDelayedLoading(waiting)
    when {
        waiting -> if (showLoading) FullScreenLoading()
        status != null -> Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(status, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(Spacing.oneHalf))
            Button(onClick = { scope.launch { mailbox.refresh() } }) {
                Text(stringResource(R.string.action_retry))
            }
        }

        messages.isEmpty() -> Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(stringResource(R.string.mail_folder_empty), style = MaterialTheme.typography.bodyLarge)
        }
        else -> MessageList(mailbox, listState, onEmpty)
    }
}

@Composable
private fun MessageList(mailbox: Mailbox, listState: LazyListState, onEmpty: () -> Unit) {
    val context = platformContext()
    val swipeEnabled = remember { Settings.getMailSwipeEnabled(context) }
    val leftSwipe = remember { Settings.getMailSwipeLeft(context) }
    val rightSwipe = remember { Settings.getMailSwipeRight(context) }
    val search = mailbox.search
    val searching = search.query != null
    val role = mailbox.folderInfo.role
    LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
        val shown = (if (searching) search.shown(mailbox.messages) else mailbox.messages).distinctBy { it.uid }
        val selected = mailbox.selectedUids

        if (!searching && (role == MailFolderRole.TRASH || role == MailFolderRole.JUNK)) {
            item(key = "empty-folder") { EmptyFolderCard(junk = role == MailFolderRole.JUNK, onClick = onEmpty) }
        }
        itemsIndexed(shown, key = { _, it -> it.uid }) { index, message ->
            val uid = message.uid
            MessageRow(
                modifier = Modifier
                    .padding(horizontal = GroupMargin)
                    .padding(bottom = GroupGap)
                    .clip(groupShape(index, shown.size)),
                message = message,
                swipeEnabled = swipeEnabled && selected.isEmpty(),
                leftAction = leftSwipe,
                rightAction = rightSwipe,
                selected = uid in selected,
                highlighted = uid in mailbox.highlightedUids,
                busy = uid in mailbox.busyUids,
                onClick = {
                    when {
                        selected.isEmpty() -> mailbox.open(message)
                        uid in selected -> mailbox.selectedUids = selected - uid
                        else -> mailbox.selectedUids = selected + uid
                    }
                },
                onLongClick = { mailbox.selectedUids = selected + uid },
                onAction = { mailbox.swipe(it, message) },
                onStar = { mailbox.toggleStar(message) },
                highlight = search.query?.trim()?.takeIf { it.isNotEmpty() },
            )
        }
        if (mailbox.loadingMore) {
            item {
                Row(modifier = Modifier.fillMaxWidth().padding(Spacing.double), horizontalArrangement = Arrangement.Center) {
                    LoadingSpinner(size = 24.dp)
                }
            }
        }
    }
}

@Composable
private fun EmptyFolderCard(junk: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = GroupMargin, end = GroupMargin, bottom = Spacing.default)
            .clip(AppShapes.card)
            .background(groupColor)
            .clickable(onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = Spacing.oneHalf),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.DeleteForever, contentDescription = null, tint = MaterialTheme.colorScheme.error)
        Text(
            stringResource(if (junk) R.string.mail_empty_junk else R.string.mail_empty_trash),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(start = Spacing.oneHalf),
        )
    }
}

@Composable
private fun ComposeButton(listState: LazyListState, onClick: () -> Unit, modifier: Modifier) {
    val toastShowing = AppFeedback.hostState.currentSnackbarData != null
    val lift by animateDpAsState(if (toastShowing) 72.dp else 0.dp, label = "mail-fab-lift")

    val atTop by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
    ExtendedFloatingActionButton(
        text = { Text(stringResource(R.string.mail_compose_new)) },
        icon = { Icon(GmailIcons.Edit, contentDescription = stringResource(R.string.mail_compose_new)) },
        expanded = atTop,
        onClick = onClick,
        modifier = modifier.padding(Spacing.oneHalf).offset(y = -lift),
    )
}
