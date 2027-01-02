package app.etsprivate.mail

import app.etsprivate.auth.MicrosoftOAuth
import app.etsprivate.auth.TokenStore
import app.etsprivate.cache.MemoryCache
import app.etsprivate.cache.TextCache
import app.etsprivate.ets.NoticeKind
import app.etsprivate.ets.Notices
import app.etsprivate.platform.PlatformContext as Context
import app.etsprivate.platform.prefs
import app.etsprivate.settings.Settings
import app.etsprivate.time.nowMillis
import kotlin.concurrent.Volatile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

object MailCheck {
    private const val PREFS = "mail_sync"
    private const val KEY_LAST_SEEN_UID = "last_seen_uid"
    private const val KEY_LAST_SYNC = "last_sync"
    private const val SYNC_FETCH_LIMIT = 25
    private const val INBOX = "INBOX"

    @Volatile
    var notifier: ((Context, List<MailMessage>) -> Unit)? = null

    fun lastSync(context: Context): Long = context.prefs(PREFS).getLong(KEY_LAST_SYNC, 0L)

    suspend fun syncOnce(context: Context): Boolean = withContext(Dispatchers.IO) {
        val tokens = TokenStore.load(context, MAIL_ACCOUNT) ?: return@withContext true
        val email = tokens.email ?: return@withContext true
        val refresh = tokens.refreshToken

        val messages = try {
            OutlookImap.fetchFolder(email, tokens.accessToken, INBOX, limit = SYNC_FETCH_LIMIT, withPreviews = false)
        } catch (e: OutlookImap.AuthException) {
            if (refresh == null) return@withContext true
            val refreshed = try {
                MicrosoftOAuth.refresh(MicrosoftOAuth.MAIL, refresh)
            } catch (refreshError: Exception) {
                return@withContext false
            }
            TokenStore.save(context, MAIL_ACCOUNT, refreshed.copy(email = refreshed.email ?: email))
            try {
                OutlookImap.fetchFolder(email, refreshed.accessToken, INBOX, limit = SYNC_FETCH_LIMIT, withPreviews = false)
            } catch (retryError: Exception) {
                return@withContext false
            }
        } catch (e: Exception) {
            return@withContext false
        }

        val store = context.prefs(PREFS)
        store.putLong(KEY_LAST_SYNC, nowMillis())

        runCatching {
            val key = "mail/messages/$email/$INBOX"
            val oldest = messages.minOfOrNull { it.date } ?: Long.MAX_VALUE
            val kept = TextCache.read(key)?.let { runCatching { decodeMailMessages(it) }.getOrNull() }.orEmpty()
            val fetched = messages.map { it.uid }.toSet()
            val older = kept.filter { it.uid !in fetched && it.date < oldest }

            val previews = kept.associate { it.uid to it.preview }
            val withPreviews = messages.map { if (it.preview.isEmpty()) it.copy(preview = previews[it.uid].orEmpty()) else it }
            val list = (withPreviews + older).take(Settings.getMailKeep(context))
            TextCache.write(key, encodeMailMessages(list))
            MemoryCache.put(key, list)
        }

        val lastSeen = store.getLong(KEY_LAST_SEEN_UID, 0L)
        val highest = messages.maxOfOrNull { it.uid } ?: 0L
        if (highest > lastSeen) store.putLong(KEY_LAST_SEEN_UID, highest)

        if (lastSeen == 0L) return@withContext true

        val fresh = messages.filter { it.uid > lastSeen && !it.isRead }
        if (fresh.isNotEmpty() && Notices.on(context, NoticeKind.MAIL)) notifier?.invoke(context, fresh)
        true
    }
}
