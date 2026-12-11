package app.etsprivate.ets

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.etsprivate.MainActivity
import app.etsprivate.NotificationTarget
import app.etsprivate.R

object GradesNotifications : GradesNotifier {
    private const val CHANNEL_ID = "new-grades-high"
    private const val NOTIFICATION_ID = 4202

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.ets_notification_channel),
                NotificationManager.IMPORTANCE_HIGH,
            ),
        )
    }

    override fun clear(context: Context) {
        runCatching { NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID) }
    }

    override fun show(context: Context, courseAcronyms: List<String>, evaluationTitle: String?) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureChannel(context)

        val target = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(NotificationTarget.EXTRA_TAB, NotificationTarget.TAB_ETS)
        if (courseAcronyms.size == 1) {
            target.putExtra(NotificationTarget.EXTRA_COURSE, courseAcronyms.first())
            evaluationTitle?.let { target.putExtra(NotificationTarget.EXTRA_EVALUATION, it) }
        }
        val openGrades = PendingIntent.getActivity(
            context,
            1,
            target,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_more)
            .setContentTitle(
                context.resources.getQuantityString(
                    R.plurals.ets_notification_new_grades,
                    courseAcronyms.size,
                    courseAcronyms.size,
                ),
            )
            .setContentText(courseAcronyms.joinToString(", "))
            .setAutoCancel(true)
            .setContentIntent(openGrades)
        runCatching { NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build()) }
    }
}
