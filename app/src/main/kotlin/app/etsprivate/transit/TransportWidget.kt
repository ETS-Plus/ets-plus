package app.etsprivate.transit

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import app.etsprivate.res.getString
import app.etsprivate.ui.Clock
import app.etsprivate.widget.WidgetGroup
import app.etsprivate.widget.WidgetHeader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import app.etsprivate.platform.prefs
import app.etsprivate.transport.Chrono
import app.etsprivate.transport.SavedTrips
import app.etsprivate.transport.SavedTrip
import app.etsprivate.transport.Here
import app.etsprivate.transport.durationLabel
import app.etsprivate.transport.routeLabel

object TransportWidget {
    private class Departure(val at: Long, val line: String?, val summary: String)

    private var trip: SavedTrip? = null
    private var departures: List<Departure> = emptyList()
    private var askedAt = 0L
    private var failed = false

    private const val PREFS = "transit_widget"
    private const val KEY_TRIP = "trip"

    private fun prefs(context: Context) = context.prefs(PREFS)

    private fun chosen(context: Context): SavedTrip? {
        val trips = SavedTrips.load()
        val wanted = prefs(context).getString(KEY_TRIP, null)
        return trips.firstOrNull { it.label == wanted } ?: trips.firstOrNull()
    }

    @Composable
    fun TripChoice() {
        val context = LocalContext.current
        val trips = remember { SavedTrips.load() }
        if (trips.isEmpty()) return
        var picked by remember {
            mutableStateOf(chosen(context)?.label)
        }
        fun pick(trip: SavedTrip) {
            picked = trip.label
            prefs(context).putString(KEY_TRIP, trip.label)
        }
        androidx.compose.material3.Text(
            R.string.widget_trip.text,
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp),
        )
        trips.forEach { trip ->
            androidx.compose.foundation.layout.Row(
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { pick(trip) }
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            ) {
                RadioButton(
                    selected = picked == trip.label,
                    onClick = { pick(trip) },
                )
                androidx.compose.material3.Text(
                    trip.label,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }

    suspend fun load(context: Context, asked: Boolean) {
        val saved = chosen(context)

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
