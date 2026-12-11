package app.etsprivate.mail

import app.etsprivate.auth.MicrosoftOAuth
import app.etsprivate.auth.TokenStore
import app.etsprivate.cache.DiskCache
import app.etsprivate.platform.PlatformContext as Context
import app.etsprivate.platform.edit
import app.etsprivate.platform.prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

object MailCheck {
    private const val PREFS = "mail_sync"
    private const val KEY_LAST_SEEN_UID = "last_seen_uid"
    private const val KEY_LAST_SYNC = "last_sync"
    private const val SYNC_FETCH_LIMIT = 25
    private const val MAIL_ACCOUNT = "mail"
    private const val INBOX = "INBOX"

    @kotlin.concurrent.Volatile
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
        store.edit().putLong(KEY_LAST_SYNC, app.etsprivate.time.nowMillis()).apply()

        runCatching {
            val key = "mail/messages/$email/$INBOX"
            val oldest = messages.minOfOrNull { it.date } ?: Long.MAX_VALUE
            val kept = DiskCache.read(context, key)?.let { runCatching { decodeMailMessages(it) }.getOrNull() }.orEmpty()
            val fetched = messages.map { it.uid }.toSet()
            val older = kept.filter { it.uid !in fetched && it.date < oldest }

            val previews = kept.associate { it.uid to it.preview }
            val withPreviews = messages.map { if (it.preview.isEmpty()) it.copy(preview = previews[it.uid].orEmpty()) else it }
            val list = (withPreviews + older).take(app.etsprivate.settings.Settings.getMailKeep(context))
            DiskCache.write(context, key, encodeMailMessages(list))
            app.etsprivate.cache.MemoryCache.put(key, list)
        }

        val lastSeen = store.getLong(KEY_LAST_SEEN_UID, 0L)
        val highest = messages.maxOfOrNull { it.uid } ?: 0L
        if (highest > lastSeen) store.edit().putLong(KEY_LAST_SEEN_UID, highest).apply()

        if (lastSeen == 0L) return@withContext true

        val fresh = messages.filter { it.uid > lastSeen && !it.isRead }
        if (fresh.isNotEmpty()) notifier?.invoke(context, fresh)
        true
    }
}
