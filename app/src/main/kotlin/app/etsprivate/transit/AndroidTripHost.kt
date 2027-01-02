package app.etsprivate.transit

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import app.etsprivate.MainActivity
import app.etsprivate.res.R

object AndroidTripHost : TripHost {
    override fun start(context: Context) = TripService.start(context, TripService.ACTION_FOLLOW)

    override fun stop(context: Context) {
        context.getSystemService(NotificationManager::class.java)?.let { manager ->
            manager.cancel(ALERT_ID)
            manager.cancel(ONGOING_ID)
        }
        TripService.stop(context)
    }

    override fun positions(context: Context) = CurrentPosition.updates(context)

    override fun elapsedMs() = SystemClock.elapsedRealtime()

    override fun feelShaking(context: Context, onRead: (Double) -> Unit): () -> Unit {
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val (x, y, z) = Triple(event.values[0], event.values[1], event.values[2])
                onRead((x * x + y * y + z * z).toDouble())
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        val manager = context.getSystemService(SensorManager::class.java) ?: return {}
        manager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)?.let { manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI) }
        return { manager.unregisterListener(listener) }
    }

    override fun sayNext(context: Context, title: String, stop: String?) = notify(context, ONGOING_ID, ongoingNotification(context, title, stop))

    override fun sayGetOff(context: Context, title: String, stop: String) = notify(
        context,
        ALERT_ID,
        NotificationCompat.Builder(context, ALERT_CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_map)
            .setContentTitle(title)
            .setContentText(stop)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setAutoCancel(true)
            .setContentIntent(openApp(context))
            .build(),
    )

    fun ongoingNotification(context: Context, title: String, stop: String?): Notification {
        val stopIntent = PendingIntent.getService(
            context,
            1,
            TripService.intent(context, TripService.ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(context, ONGOING_CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_map)
            .setContentTitle(title)
            .setContentText(stop.orEmpty())

            .addAction(0, R.string.transit_follow_stop.text, stopIntent)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setContentIntent(openApp(context))
            .build()
    }

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun notify(context: Context, id: Int, notification: Notification) {
        val manager = NotificationManagerCompat.from(context)
        if (manager.areNotificationsEnabled()) manager.notify(id, notification)
    }

    private const val ONGOING_CHANNEL = "trip-following"

    private const val ALERT_CHANNEL = "trip-get-off-loud"
    const val ONGOING_ID = 4301
    private const val ALERT_ID = 4302

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                ONGOING_CHANNEL,
                R.string.transit_follow_channel.text,
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
        manager.createNotificationChannel(
            NotificationChannel(
                ALERT_CHANNEL,
                R.string.transit_alert_channel.text,
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 400, 200, 400)
                setSound(
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
            },
        )
    }
}
