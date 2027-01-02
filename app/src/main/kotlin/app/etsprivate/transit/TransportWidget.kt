package app.etsprivate.transit

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.layout.Alignment
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.etsprivate.res.R
import app.etsprivate.transport.Chrono
import app.etsprivate.transport.Here
import app.etsprivate.transport.SavedTrip
import app.etsprivate.transport.SavedTrips
import app.etsprivate.transport.durationLabel
import app.etsprivate.transport.routeLabel
import app.etsprivate.ui.Clock
import app.etsprivate.widget.WidgetGroup
import app.etsprivate.widget.WidgetHeader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object TransportWidget {
    private class Departure(val at: Long, val line: String?, val summary: String)

    private var trip: SavedTrip? = null
    private var departures: List<Departure> = emptyList()
    private var askedAt = 0L
    private var failed = false

    suspend fun load(asked: Boolean) {
        val saved = SavedTrips.inWidget()

        if (saved?.label != trip?.label) departures = emptyList()
        trip = saved
        if (saved == null) return
        val now = System.currentTimeMillis()

        val usable = departures.filter { it.at * 1000 > now }
        if (!asked && usable.size >= 2 && now - askedAt < 25 * 60 * 1000L) {
            departures = usable
            return
        }
        val found = runCatching {
            Chrono.itineraries(Here.refreshed(saved.origin), Here.refreshed(saved.destination))
                .take(4)
                .map { itinerary ->
                    val ride = itinerary.milestones.firstOrNull { it.isTransit }
                    Departure(
                        at = itinerary.departureTime,
                        line = ride?.routeLabel(),
                        summary = ride?.summary ?: durationLabel(itinerary),
                    )
                }
        }.getOrNull()
        failed = found.isNullOrEmpty() && usable.isEmpty()
        if (!found.isNullOrEmpty()) {
            departures = found
            askedAt = now
        } else {
            departures = usable
        }
    }

    @Composable
    fun Content() {
        val context = androidx.glance.LocalContext.current
        val clock = SimpleDateFormat(Clock.pattern(context), Locale.getDefault())
        val saved = trip

        WidgetHeader(saved?.label ?: R.string.widget_departures.text, end = 32.dp)
        when {
            saved == null -> Text(
                R.string.widget_departures_no_trip.text,
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant),
                modifier = GlanceModifier.padding(start = 4.dp),
            )
            departures.isEmpty() -> Text(
                (if (failed) R.string.transit_error_plan else R.string.transit_no_itineraries).text,
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant),
                modifier = GlanceModifier.padding(start = 4.dp),
            )
            else -> WidgetGroup(
                departures.take(4).map { departure ->
                    @Composable {
                        Row(
                            modifier = GlanceModifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                clock.format(Date(departure.at * 1000)),
                                style = TextStyle(color = GlanceTheme.colors.onSurface, fontWeight = FontWeight.Medium),
                            )
                            Text(
                                listOfNotNull(departure.line, departure.summary.takeIf { it.isNotBlank() }).joinToString(" · "),
                                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant),
                                maxLines = 1,
                                modifier = GlanceModifier.defaultWeight().padding(start = 12.dp),
                            )
                        }
                    }
                },
            )
        }
    }
}
