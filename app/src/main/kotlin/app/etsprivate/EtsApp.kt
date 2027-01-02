package app.etsprivate

import android.app.Application
import app.etsprivate.ets.AndroidNotices
import app.etsprivate.ets.Notices
import app.etsprivate.platform.AndroidPlatform
import app.etsprivate.transit.AndroidTripHost
import app.etsprivate.transit.CurrentPosition
import app.etsprivate.transit.TripFollow
import app.etsprivate.transport.Here

class EtsApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AndroidPlatform.init(this)
        Notices.notifier = AndroidNotices

        TripFollow.host = AndroidTripHost
        Here.granted = { CurrentPosition.granted(this) }
        Here.locate = { CurrentPosition.locate(this) }
    }
}
