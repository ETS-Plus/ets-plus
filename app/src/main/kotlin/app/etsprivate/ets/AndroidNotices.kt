package app.etsprivate.ets

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import app.etsprivate.MainActivity
import app.etsprivate.NotificationTarget
import app.etsprivate.platform.prefs
import app.etsprivate.res.getString
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object AndroidNotices : Notifier {
    private const val PREFS = "notices"
    private const val LAST = "last"
    private const val NOTIFICATION_ID = 4203

    override fun show(context: Context, notice: Notice) {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return

        val channel = "notice-${notice.kind.id}"
        manager.createNotificationChannel(
            NotificationChannel(channel, context.getString(notice.kind.label), NotificationManager.IMPORTANCE_HIGH),
        )
        val target = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(NotificationTarget.EXTRA_TAB, NotificationTarget.TAB_ETS)
        notice.course?.let { target.putExtra(NotificationTarget.EXTRA_COURSE, it) }
        notice.evaluation?.let { target.putExtra(NotificationTarget.EXTRA_EVALUATION, it) }
        val open = PendingIntent.getActivity(
            context, notice.id.hashCode(), target, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val built = NotificationCompat.Builder(context, channel)
            .setSmallIcon(android.R.drawable.ic_menu_my_calendar)
            .setContentTitle(notice.title)
            .setContentText(notice.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(notice.text))
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        runCatching { manager.notify(notice.id, NOTIFICATION_ID, built) }
    }

    override fun schedule(context: Context, notices: List<Notice>) {
        val store = context.prefs(PREFS)
        val now = System.currentTimeMillis()
        val last = store.getLong(LAST, now)
        store.putLong(LAST, now)
        Notices.reminders(context, now).filter { it.at in (last + 1)..now }.forEach { show(context, it) }
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val next = notices.firstOrNull() ?: return alarms.cancel(alarm(context))

        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.at, alarm(context))
    }

    override fun clear(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(alarm(context))
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.activeNotifications.filter { it.id == NOTIFICATION_ID }.forEach { manager.cancel(it.tag, it.id) }
    }

    private fun alarm(context: Context) = PendingIntent.getBroadcast(
        context, 0, Intent(context, NoticeReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

class NoticeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                Notices.refresh(context.applicationContext)
            } finally {
                result.finish()
            }
        }
    }
}
