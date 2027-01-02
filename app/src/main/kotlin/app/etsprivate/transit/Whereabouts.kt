package app.etsprivate.transit

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class Whereabouts(private val context: Context) {
    private val filter = FixFilter()

    var position by mutableStateOf(CurrentPosition.lastKnown(context))
        private set
    var granted by mutableStateOf(CurrentPosition.granted(context))
        private set
    private var course by mutableStateOf<Float?>(null)
    private var compass by mutableStateOf<Float?>(null)

    val bearing get() = course ?: compass

    fun readPermission() {
        granted = CurrentPosition.granted(context)
    }

    suspend fun follow(onFix: (PositionFix) -> Unit) {
        if (!granted) return
        CurrentPosition.updates(context).collect { fix ->
            if (!filter.accept(fix, SystemClock.elapsedRealtime())) return@collect
            position = fix.point
            onFix(fix)

            course = if ((fix.speed ?: 0f) > 3f) fix.bearing else null
        }
    }

    suspend fun followCompass() = DeviceHeading.updates(context).collect { compass = it }
}
