package app.etsprivate.transit

import app.etsprivate.platform.PlatformContext
import app.etsprivate.platform.prefs

object TripStats {
    private const val PREFS = "transit_stats"
    private const val KEY_LATE = "late"
    private const val KEY_ON_TIME = "on_time"

    fun late(context: PlatformContext): Int = prefs(context).getInt(KEY_LATE, 0)

    fun onTime(context: PlatformContext): Int = prefs(context).getInt(KEY_ON_TIME, 0)

    fun record(context: PlatformContext, wasLate: Boolean) {
        val key = if (wasLate) KEY_LATE else KEY_ON_TIME
        prefs(context).putInt(key, prefs(context).getInt(key, 0) + 1)
    }

    fun clear(context: PlatformContext) {
        prefs(context).clear()
    }

    private fun prefs(context: PlatformContext) = context.prefs(PREFS)
}
