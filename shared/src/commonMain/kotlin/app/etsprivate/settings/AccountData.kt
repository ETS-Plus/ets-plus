package app.etsprivate.settings

import app.etsprivate.auth.TokenStore
import app.etsprivate.cache.TextCache
import app.etsprivate.cache.MemoryCache
import app.etsprivate.demo.DemoState
import app.etsprivate.ets.GradesSync
import app.etsprivate.ets.Moodle
import app.etsprivate.ets.Notices
import app.etsprivate.ets.ScheduleShares
import app.etsprivate.mail.UnsentDrafts
import app.etsprivate.platform.PlatformContext as Context
import app.etsprivate.platform.Storage
import app.etsprivate.platform.joinPath
import app.etsprivate.platform.prefs

object AccountData {
    private val ETS = listOf(
        "grades_sync", "grade_dates", "final_exams", "schedule_shares", "student_name", "class_contacts", "ets_ui", "class_watch",
    )
    private val MAIL = listOf("mail_sync", "mail_contacts", "mail_signature")

    fun signOut(context: Context, account: String) {
        val demo = DemoState.answers != null
        TokenStore.clear(context, account)
        if (demo) return
        (if (account == "ets") ETS else MAIL).forEach {
            context.prefs(it).clear()
        }
        MemoryCache.clear("$account/")
        TextCache.clear(account)
        if (account == "ets") {
            TokenStore.clear(context, Moodle.ACCOUNT)
            GradesSync.clearNotification(context)
            Notices.notifier?.clear(context)
            listOf("stm-proof.pdf", "stm-proof.day").forEach { Storage.delete(joinPath(Storage.filesDir(), it)) }
        } else {
            Settings.clearMailFolderOrder(context)
            UnsentDrafts.clear(context)
            ScheduleShares.forgetMailbox(context)
        }
        Storage.delete(joinPath(Storage.cacheDir(), "shared"))
        clearPlatform(context, account)
    }

    var clearPlatform: (Context, account: String) -> Unit = { _, _ -> }
}
