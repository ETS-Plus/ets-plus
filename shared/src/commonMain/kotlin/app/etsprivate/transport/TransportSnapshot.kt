package app.etsprivate.transport

import androidx.compose.ui.graphics.toArgb
import app.etsprivate.compat.Date
import app.etsprivate.compat.Locale
import app.etsprivate.compat.SimpleDateFormat
import app.etsprivate.json.JSONArray
import app.etsprivate.json.JSONObject
import app.etsprivate.platform.PlatformContext
import app.etsprivate.platform.Storage
import app.etsprivate.platform.joinPath
import app.etsprivate.res.R
import app.etsprivate.res.getString
import app.etsprivate.time.nowMillis
import app.etsprivate.ui.Clock
import app.etsprivate.widget.WidgetSnapshot

object TransportSnapshot {
    const val FILE = "transport.json"

    fun path() = joinPath(Storage.filesDir(), FILE)

    suspend fun write(context: PlatformContext) {
        val json = runCatching { build(context) }.getOrNull() ?: return
        runCatching { Storage.write(path(), json) }
        WidgetSnapshot.onWritten?.invoke()
    }

    private suspend fun build(context: PlatformContext): String? {
        val trip = SavedTrips.load().firstOrNull() ?: return null
        val from = Here.refreshed(trip.origin)
        val to = Here.refreshed(trip.destination)
        val clock = SimpleDateFormat(Clock.pattern(context), Locale.getDefault())
        fun at(seconds: Long) = if (seconds <= 0) "" else clock.format(Date(seconds * 1000))
        val root = JSONObject()
            .put("updated", nowMillis())
            .put("title", trip.name?.takeIf { it.isNotBlank() } ?: "→ ${trip.destination.name.substringBefore(", ")}")
            .put("empty", context.getString(R.string.transit_no_itineraries))
        if (Here.isLost(from) || Here.isLost(to)) {
            return root.put("empty", context.getString(R.string.transit_no_position)).put("trips", JSONArray()).toString()
        }
        val itineraries = Chrono.itineraries(from, to)
        val trips = JSONArray()
        itineraries.filter { it.departureTime > 0 }.sortedBy { it.departureTime }.take(5).forEach { itinerary ->
            val ride = itinerary.milestones.firstOrNull { it.isTransit }
            val color = ride?.routeColor()?.let { "#" + (it.toArgb() and 0xFFFFFF).toString(16).padStart(6, '0') }
            trips.put(
                JSONObject()
                    .put("leave", itinerary.departureTime)
                    .put("leaveText", at(itinerary.departureTime))
                    .put("arriveText", at(itinerary.arrivalTime))
                    .put("line", ride?.routeLabel() ?: "")
                    .put("rail", ride?.isRail() == true)
                    .putOpt("color", color)
                    .put("stop", ride?.departureStop.orEmpty())
                    .put("boardText", ride?.departureTime?.let(::at).orEmpty())
                    .put("duration", durationLabel(itinerary)),
            )
        }
        return root.put("trips", trips).toString()
    }
}
