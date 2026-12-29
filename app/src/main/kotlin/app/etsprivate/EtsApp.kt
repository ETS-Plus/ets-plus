package app.etsprivate

import android.app.Application
import app.etsprivate.platform.AndroidPlatform
import app.etsprivate.transit.CurrentPosition
import app.etsprivate.transport.Here

class EtsApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AndroidPlatform.init(this)
        Here.granted = { CurrentPosition.granted(this) }
        Here.locate = { CurrentPosition.locate(this) }
    }
}
