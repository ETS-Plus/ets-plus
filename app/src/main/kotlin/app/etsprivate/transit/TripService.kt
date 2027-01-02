package app.etsprivate.transit

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.core.content.ContextCompat
import app.etsprivate.settings.LocaleHelper

class TripService : Service() {
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(LocaleHelper.wrap(base))
    }

    private var following = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null && !following) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_STOP) {
            TripFollow.stop(this)
            stopSelf()
            return START_NOT_STICKY
        }

        if (!following) {
            following = true
            val (title, stop) = TripFollowWork.opening()
            startForeground(AndroidTripHost.ONGOING_ID, AndroidTripHost.ongoingNotification(this, title, stop))
            TripFollowWork.onStart(this)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        if (following) TripFollowWork.onStop()
        super.onDestroy()
    }

    companion object {
        const val ACTION_FOLLOW = "app.etsprivate.FOLLOW_TRIP"
        const val ACTION_STOP = "app.etsprivate.STOP_FOLLOWING"

        fun intent(context: Context, action: String): Intent = Intent(context, TripService::class.java).setAction(action)

        fun start(context: Context, action: String) {
            ContextCompat.startForegroundService(context, intent(context, action))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, TripService::class.java))
        }
    }
}
