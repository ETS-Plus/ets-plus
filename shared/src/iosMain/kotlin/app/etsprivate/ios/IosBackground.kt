@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class, kotlinx.cinterop.ExperimentalForeignApi::class)

package app.etsprivate.ios

import app.etsprivate.ets.GradesSync
import app.etsprivate.platform.IosContext
import app.etsprivate.platform.PlatformContext
import app.etsprivate.settings.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.launch
import platform.BackgroundTasks.BGAppRefreshTask
import platform.BackgroundTasks.BGAppRefreshTaskRequest
import platform.BackgroundTasks.BGTaskScheduler
import platform.Foundation.NSDate
import platform.Foundation.dateWithTimeIntervalSinceNow

fun scheduleRefresh(context: PlatformContext) {
    val minutes = listOf(Settings.getMailPollInterval(context).minutes, Settings.getEtsPollInterval(context).minutes)
        .filter { it > 0 }.minOrNull() ?: return
    val request = BGAppRefreshTaskRequest(REFRESH_TASK).apply {
        earliestBeginDate = NSDate.dateWithTimeIntervalSinceNow(minutes * 60.0)
    }
    BGTaskScheduler.sharedScheduler.submitTaskRequest(request, null)
}

fun registerBackgroundRefresh() {
    BGTaskScheduler.sharedScheduler.registerForTaskWithIdentifier(REFRESH_TASK, usingQueue = null) { task ->
        val refresh = task as? BGAppRefreshTask ?: return@registerForTaskWithIdentifier
        scheduleRefresh(IosContext)
        val job = CoroutineScope(Dispatchers.IO).launch {
            IosPlatform.installNotifiers()
            val grades = runCatching { GradesSync.syncOnce(IosContext) }.getOrDefault(false)
            val mail = runCatching { app.etsprivate.mail.MailCheck.syncOnce(IosContext) }.getOrDefault(false)
            runCatching { app.etsprivate.widget.WidgetSnapshot.write(IosContext) }
            refresh.setTaskCompletedWithSuccess(grades && mail)
        }
        refresh.expirationHandler = { job.cancel() }
    }
}
