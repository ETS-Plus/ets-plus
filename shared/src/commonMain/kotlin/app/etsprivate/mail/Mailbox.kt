package app.etsprivate.mail

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import app.etsprivate.auth.MicrosoftOAuth
import app.etsprivate.auth.OAuthException
import app.etsprivate.auth.TokenSet
import app.etsprivate.auth.TokenStore
import app.etsprivate.cache.MemoryCache
import app.etsprivate.cache.TextCache
import app.etsprivate.cache.loadCached
import app.etsprivate.platform.PlatformContext
import app.etsprivate.platform.debugLog
import app.etsprivate.res.R
import app.etsprivate.res.StringKey
import app.etsprivate.settings.MailSwipeAction
import app.etsprivate.settings.Settings
import app.etsprivate.ui.AppFeedback
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val MAIL_ACCOUNT = "mail"

const val FOLDER_KEY = "mail/folder"
const val OPEN_UID_KEY = "mail/openUid"

private const val DEFAULT_FOLDER = "INBOX"

private const val MESSAGE_PAGE_SIZE = 25

private class OpenFolder(val name: String, messages: List<MailMessage>) {
    var messages by mutableStateOf(messages)
    var loadingMore by mutableStateOf(false)

    var noOlder = false
}

class Mailbox(private val context: PlatformContext, private val scope: CoroutineScope, private val listState: LazyListState) {
    var tokens by mutableStateOf(TokenStore.load(context, MAIL_ACCOUNT))
        private set
    val email get() = tokens?.email.orEmpty()
    private val accessToken get() = tokens?.accessToken.orEmpty()

    var status by mutableStateOf<String?>(null)
    var loading by mutableStateOf(false)
        private set

    var allFolders by mutableStateOf(cachedFolders())
        private set
    var folderOrder by mutableStateOf(Settings.getMailFolderOrder(context).orEmpty())
        private set
    var unreadCounts by mutableStateOf<Map<String, Int>>(emptyMap())
        private set

    private var folder by mutableStateOf(cachedFolder(MemoryCache.get<String>(FOLDER_KEY) ?: DEFAULT_FOLDER))
    val currentFolder get() = folder.name
    val messages get() = folder.messages
    val loadingMore get() = folder.loadingMore

    var opened by mutableStateOf(MemoryCache.get<Long>(OPEN_UID_KEY)?.let { uid -> messages.firstOrNull { it.uid == uid } })
        private set
    private var restored = opened != null

    var selectedUids by mutableStateOf(setOf<Long>())

    var busyUids by mutableStateOf(setOf<Long>())
        private set

    var highlightedUids by mutableStateOf(setOf<Long>())
        private set

    var askedForever by mutableStateOf(setOf<Long>())

    var awaitedUid by mutableStateOf<Long?>(null)

    val search = MailSearch()

    var swipes by mutableStateOf(readSwipes())
        private set
    var pollMinutes by mutableStateOf(Settings.getMailPollInterval(context).minutes)
        private set

    private fun readSwipes() =
        if (Settings.getMailSwipeEnabled(context)) Settings.getMailSwipeLeft(context) to Settings.getMailSwipeRight(context)
        else MailSwipeAction.NONE to MailSwipeAction.NONE

    fun readSettings() {
        swipes = readSwipes()
        pollMinutes = Settings.getMailPollInterval(context).minutes
        Settings.getMailFolderOrder(context)?.let { order -> folderOrder = order.filter { name -> allFolders.isEmpty() || allFolders.any { it.fullName == name } } }
    }

    private fun cachedFolders() = MemoryCache.get<List<MailFolderInfo>>("mail/folders/$email").orEmpty()
    private fun messagesKey(name: String) = "mail/messages/$email/$name"
    private fun cachedFolder(name: String) = OpenFolder(name, MemoryCache.get<List<MailMessage>>(messagesKey(name)).orEmpty())
    private fun encodeKept(list: List<MailMessage>) = encodeMailMessages(list.take(Settings.getMailKeep(context)))

    fun folderNamed(name: String) = allFolders.firstOrNull { it.fullName == name } ?: MailFolderInfo(name, MailFolderRole.OTHER)
    val folderInfo get() = folderNamed(currentFolder)

    val moveTargets get() = folderOrder.filter { it != currentFolder }.map(::folderNamed)

    fun openFolder(name: String) {
        if (name == currentFolder) return

        loading = true
        folder = cachedFolder(name)
        MemoryCache.put(FOLDER_KEY, name)
    }

    fun signIn(new: TokenSet?) {
        val before = email
        tokens = new
        if (email == before) return

        allFolders = cachedFolders()
        folderOrder = Settings.getMailFolderOrder(context).orEmpty()
        folder = cachedFolder(DEFAULT_FOLDER)
        MemoryCache.put(FOLDER_KEY, null)
        close()
        selectedUids = emptySet()
        unreadCounts = emptyMap()
    }

    fun readSignIn() {
        val now = TokenStore.load(context, MAIL_ACCOUNT)
        if (now?.accessToken != tokens?.accessToken) signIn(now)
    }

    private fun sessionExpired() {
        status = R.string.error_session_expired.text
        TokenStore.clear(context, MAIL_ACCOUNT)
        signIn(null)
    }

    private suspend fun renewSignIn() = withContext(NonCancellable) {
        val old = tokens ?: return@withContext
        val refresh = old.refreshToken ?: return@withContext sessionExpired()
        try {
            val refreshed = MicrosoftOAuth.refresh(MicrosoftOAuth.MAIL, refresh)
            val merged = refreshed.copy(email = refreshed.email ?: old.email)
            TokenStore.save(context, MAIL_ACCOUNT, merged)
            signIn(merged)
        } catch (e: Exception) {
            debugLog("MailFail", "refresh failed: $e")
            if (e is OAuthException && e.requiresReauth) sessionExpired() else status = R.string.mail_error_load_messages.text
        }
    }

    private suspend fun <T> server(call: OutlookImap.(email: String, token: String) -> T): T {
        val email = email
        val token = accessToken
        return withContext(Dispatchers.IO) { OutlookImap.call(email, token) }
    }

    suspend fun loadFolders() {
        try {
            loadCached(
                key = "mail/folders/$email",
                decode = ::decodeFolderInfos,
                encode = ::encodeFolderInfos,
                fetch = { server { email, token -> listFolders(email, token) } },
                render = { list ->
                    allFolders = list
                    val order = Settings.getMailFolderOrder(context)?.filter { name -> list.any { it.fullName == name } }
                        ?: defaultFolderOrder(list).also { Settings.setMailFolderOrder(context, it) }
                    folderOrder = order
                    if (list.none { it.fullName == currentFolder }) {
                        openFolder(
                            list.firstOrNull { it.role == MailFolderRole.INBOX }?.fullName
                                ?: order.firstOrNull() ?: list.firstOrNull()?.fullName ?: DEFAULT_FOLDER,
                        )
                    }
                },
            )
        } catch (e: OutlookImap.AuthException) {
            renewSignIn()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
        }
    }

    suspend fun load() {
        loading = true
        status = null

        try {
            refresh()
        } finally {
            loading = false
        }
        refreshUnread()
    }

    suspend fun refresh(background: Boolean = false, attempt: Int = 0): Boolean {
        val into = folder
        try {
            loadCached(
                key = messagesKey(into.name),
                decode = ::decodeMailMessages,

                encode = ::encodeKept,

                fetch = {
                    val fresh = server { email, token -> fetchFolder(email, token, into.name, MESSAGE_PAGE_SIZE, withPreviews = false) }
                    val freshUids = fresh.map { it.uid }.toSet()
                    val oldestFresh = fresh.minOfOrNull { it.date } ?: Long.MAX_VALUE
                    val previews = into.messages.associate { it.uid to it.preview }
                    fresh.map { if (it.preview.isEmpty()) it.copy(preview = previews[it.uid].orEmpty()) else it } +
                        into.messages.filter { it.uid !in freshUids && it.date < oldestFresh }
                },
                render = { into.messages = it },
            )
            fillPreviews(into)

            val email = email
            val token = accessToken
            CoroutineScope(Dispatchers.IO).launch {
                if (UnsentDrafts.deliverAll(context, email, token) > 0) AppFeedback.show(R.string.mail_draft_saved.text)
            }
            return true
        } catch (e: OutlookImap.AuthException) {
            renewSignIn()
            return false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            debugLog("MailFail", "load failed (attempt $attempt): $e")

            if (attempt < 2) {
                delay(1_500)
                return refresh(background, attempt + 1)
            }
            val failed = R.string.mail_error_load_messages.text
            if (background) AppFeedback.show(failed) else status = failed
            return false
        }
    }

    suspend fun pull() {
        val before = messages.maxOfOrNull { it.uid } ?: 0L
        refresh(background = messages.isNotEmpty())
        if ((messages.maxOfOrNull { it.uid } ?: 0L) > before) listState.animateScrollToItem(0)
    }

    private suspend fun fillPreviews(into: OpenFolder) {
        val missing = into.messages.filter { it.preview.isEmpty() }.map { it.uid }.take(50)
        if (missing.isEmpty()) return
        val found = runCatching { server { email, token -> previewsFor(email, token, into.name, missing) } }.getOrNull().orEmpty()
        if (found.isEmpty()) return
        keep(into, into.messages.map { m -> found[m.uid]?.let { m.copy(preview = it.ifEmpty { " " }) } ?: m })
    }

    suspend fun refreshUnread() {
        val names = (folderOrder + allFolders.map { it.fullName }).distinct().ifEmpty { return }
        unreadCounts = runCatching { server { email, token -> unreadCounts(email, token, names) } }.getOrDefault(unreadCounts)
    }

    suspend fun loadOlderAtTheEnd() {
        val into = folder

        var failedAt: Pair<Int, Int>? = null
        snapshotFlow {
            Triple(listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1, into.messages.size, loading || into.loadingMore)
        }.collect { (lastVisible, loaded, busy) ->
            if (into.noOlder || busy || failedAt == (lastVisible to loaded) || loaded == 0 || lastVisible < loaded - 5) return@collect

            failedAt = if (loadOlder(into)) null else lastVisible to loaded
        }
    }

    private suspend fun loadOlder(into: OpenFolder): Boolean {
        into.loadingMore = true
        try {
            val oldest = into.messages.minOf { it.uid }
            val older = server { email, token -> fetchOlder(email, token, into.name, oldest, MESSAGE_PAGE_SIZE) }
            if (older.isEmpty()) into.noOlder = true else keep(into, (into.messages + older).distinctBy { it.uid })
            fillPreviews(into)
            return true
        } catch (e: OutlookImap.AuthException) {
            renewSignIn()
            return false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return false
        } finally {
            into.loadingMore = false
        }
    }

    suspend fun searchServer() {
        search.results = null
        val typed = search.query?.trim().orEmpty()

        val q = if (typed.length >= 2) typed else search.from?.let { (name, address) -> address.ifBlank { name } }.orEmpty()
        if (search.query == null || q.length < 2) return
        delay(350)
        val name = currentFolder
        search.running = true
        try {
            search.results = server { email, token -> search(email, token, name, q, inText = false) }
            if (typed.length >= 2) {
                val inText = server { email, token -> search(email, token, name, q) }
                search.results = (search.results.orEmpty() + inText).distinctBy { it.uid }
            }
        } catch (e: OutlookImap.AuthException) {
            renewSignIn()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
        } finally {
            search.running = false
        }
    }

    fun open(message: MailMessage) {
        opened = message
        MemoryCache.put(OPEN_UID_KEY, message.uid)

        if (!message.isRead) setRead(setOf(message.uid), true, currentFolder)
    }

    fun close() {
        opened = null
        MemoryCache.put(OPEN_UID_KEY, null)
    }

    fun restoreOpened() {
        if (restored || messages.isEmpty()) return
        restored = true
        if (opened == null) MemoryCache.get<Long>(OPEN_UID_KEY)?.let { uid -> opened = messages.firstOrNull { it.uid == uid } }
    }

    fun openAwaited() {
        val message = messages.firstOrNull { it.uid == awaitedUid } ?: return
        awaitedUid = null
        open(message)
    }

    suspend fun lookForAwaited() {
        val uid = awaitedUid ?: return
        snapshotFlow { loading }.first { !it }
        if (messages.any { it.uid == uid }) return
        if (refresh(background = true) && messages.none { it.uid == uid } && awaitedUid == uid) {
            awaitedUid = null
            AppFeedback.show(R.string.mail_error_load_message.text)
        }
    }

    fun latest(message: MailMessage) = (messages + search.results.orEmpty()).firstOrNull { it.uid == message.uid } ?: message

    private fun keep(into: OpenFolder, list: List<MailMessage>) {
        into.messages = list
        val key = messagesKey(into.name)
        MemoryCache.put(key, list)
        scope.launch(Dispatchers.IO) { TextCache.write(key, encodeKept(list)) }
    }

    private fun edit(name: String, change: (List<MailMessage>) -> List<MailMessage>) {
        if (name != currentFolder) return
        keep(folder, change(messages))
        search.results = search.results?.let(change)
    }

    private fun act(busy: Set<Long> = emptySet(), work: suspend () -> Unit) {
        scope.launch {
            busyUids = busyUids + busy
            try {
                work()
            } catch (e: OutlookImap.AuthException) {
                renewSignIn()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppFeedback.show(R.string.mail_error_action_failed.text)
            } finally {
                busyUids = busyUids - busy
            }
        }
    }

    fun toggleStar(message: MailMessage) {
        val name = currentFolder
        val starred = !message.isStarred
        edit(name) { list -> list.map { if (it.uid == message.uid) it.copy(isStarred = starred) else it } }
        if (opened?.uid == message.uid) opened = opened?.copy(isStarred = starred)
        act { server { email, token -> setStarred(email, token, name, listOf(message.uid), starred) } }
    }

    private fun setRead(uids: Set<Long>, read: Boolean, name: String) {
        edit(name) { list -> list.map { if (it.uid in uids) it.copy(isRead = read) else it } }
        act {
            server { email, token -> setReadMessages(email, token, name, uids.toList(), read) }
            refreshUnread()
        }
    }

    fun markRead(uids: Set<Long>, read: Boolean) {
        val name = currentFolder
        setRead(uids, read, name)
        selectedUids = emptySet()
        AppFeedback.show((if (read) R.string.mail_action_marked_read else R.string.mail_action_marked_unread).text, R.string.action_undo.text) {
            setRead(uids, !read, name)
        }
    }

    fun swipe(action: MailSwipeAction, message: MailMessage) = when (action) {
        MailSwipeAction.TOGGLE_READ -> markRead(setOf(message.uid), !message.isRead)
        MailSwipeAction.ARCHIVE -> archive(setOf(message.uid))
        MailSwipeAction.DELETE -> delete(setOf(message.uid))
        MailSwipeAction.NONE -> Unit
    }

    fun archive(uids: Set<Long>) {
        if (folderInfo.role.putsBack) {
            val inbox = allFolders.firstOrNull { it.role == MailFolderRole.INBOX } ?: folderNamed(DEFAULT_FOLDER)
            return move(uids, inbox, R.string.mail_action_put_back)
        }
        moveOut(uids, R.string.mail_action_archived, { folderFor(MailFolderRole.ARCHIVE) }) { email, token, from -> archiveMessages(email, token, from, uids.toList()) }
    }

    fun delete(uids: Set<Long>) {
        if (folderInfo.role == MailFolderRole.TRASH) {
            askedForever = uids
            return
        }
        moveOut(uids, R.string.mail_action_deleted, { folderFor(MailFolderRole.TRASH) }) { email, token, from -> deleteMessages(email, token, from, uids.toList()) }
    }

    fun move(uids: Set<Long>, target: MailFolderInfo, said: StringKey = R.string.mail_action_moved) =
        moveOut(uids, said, { target.fullName }) { email, token, from -> moveMessages(email, token, from, uids.toList(), target.fullName) }

    private suspend fun folderFor(role: MailFolderRole): String? =
        allFolders.firstOrNull { it.role == role }?.fullName
            ?: runCatching { server { email, token -> folderNameForRole(email, token, role) } }.getOrNull()

    private fun moveOut(
        uids: Set<Long>,
        said: StringKey,
        target: suspend () -> String?,
        call: OutlookImap.(email: String, token: String, from: String) -> Map<Long, Long>,
    ) {
        val from = currentFolder

        val removed = (messages + search.results.orEmpty()).filter { it.uid in uids }.distinctBy { it.uid }
        selectedUids = emptySet()
        act(busy = uids) {
            val to = target()
            val landed = server { email, token -> call(email, token, from) }.values.toList()
            edit(from) { list -> list.filterNot { it.uid in uids } }
            if (to != null && landed.isNotEmpty()) {
                AppFeedback.show(said.text, R.string.action_undo.text) { moveBack(landed, to, from, removed) }
            } else {
                AppFeedback.show(said.text)
            }
        }
    }

    private fun moveBack(landed: List<Long>, from: String, to: String, removed: List<MailMessage>) = act {
        if (currentFolder == to) putBack(removed)
        server { email, token -> moveMessages(email, token, from, landed, to) }

        if (currentFolder == to) refresh(background = true)
    }

    private suspend fun putBack(removed: List<MailMessage>) {
        val present = messages.map { it.uid }.toSet()
        val readded = removed.filterNot { it.uid in present }.ifEmpty { return }

        val onScreen = listState.layoutInfo.visibleItemsInfo
        val firstVisible = onScreen.firstOrNull()?.index ?: 0
        val lastVisible = onScreen.lastOrNull()?.index ?: 0

        keep(folder, (messages + readded).sortedByDescending { it.date })
        highlightedUids = readded.map { it.uid }.toSet()

        scope.launch {
            delay(1100)
            highlightedUids = emptySet()
        }

        val at = messages.indexOfFirst { it.uid in highlightedUids }
        if (at >= 0 && at !in (firstVisible + 1) until lastVisible) listState.animateScrollToItem(at)
    }

    fun deleteForever() {
        val uids = askedForever
        val name = currentFolder
        askedForever = emptySet()
        selectedUids = emptySet()
        act(busy = uids) {
            server { email, token -> deleteMessages(email, token, name, uids.toList()) }
            edit(name) { list -> list.filterNot { it.uid in uids } }
            AppFeedback.show(R.string.mail_action_deleted_permanently.text)
        }
    }

    fun empty() {
        val name = currentFolder
        act {
            server { email, token -> emptyFolder(email, token, name) }
            edit(name) { emptyList() }

            unreadCounts = unreadCounts + (name to 0)
        }
    }
}
