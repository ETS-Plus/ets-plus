package app.etsprivate.transit

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import app.etsprivate.ets.SignetsActivityOccurrence
import android.content.Context
import app.etsprivate.cache.MemoryCache
import app.etsprivate.shots.ShotTest
import app.etsprivate.transport.Itinerary
import app.etsprivate.transport.TransportScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import org.junit.Test

class TransitShots : ShotTest() {
    @Test fun followCards() {
        val ride = leg(true, listOf(at(0.0, 0.0), at(0.0, 500.0))).milestone.copy(summary = "Autobus 36", arrivalStop = "Peel / Notre-Dame")
        shot("follow_cards") {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NavigationBanner(ride, onStop = {})
                GetOffCard(ride)
                NextClassCard(SignetsActivityOccurrence("LOG121-01", "Conception orientée objet", "Cours", "B-1200", "2027-02-01 09:00:00", "2027-02-01 12:00:00"))
                Row(Modifier.background(Color(0xFFBFC8B8))) {
                    RiddenVehicle.entries.forEach { Image(vehicleSprite(it).asImageBitmap(), null, Modifier.size(120.dp)) }
                }
            }
        }
    }

    private fun iphoneRoute(name: String, follow: Boolean) {
        val now = System.currentTimeMillis() / 1000
        val walk = leg(false, listOf(at(0.0, 0.0), at(0.0, 300.0)), arrival = now + 240).milestone.copy(summary = "Marcher", distanceMeters = 300.0, durationSeconds = 240.0)
        val ride = leg(true, listOf(at(0.0, 300.0), at(0.0, 3_000.0)), departure = now + 300, arrival = now + 900, stops = 6).milestone.copy(
            summary = "Autobus 36", routeShortName = "36", title = "36", directionTransit = "Est", departureStop = "Atwater", arrivalStop = "Peel / Notre-Dame", color = "009EE0", agencyCode = "STM",
        )
        val last = leg(false, listOf(at(0.0, 3_000.0), at(0.0, 3_200.0)), departure = now + 900, arrival = now + 1_050).milestone.copy(summary = "Marcher", distanceMeters = 200.0, durationSeconds = 150.0)
        val trip = Itinerary(now, now + 1_050, listOf(walk, ride, last))
        MemoryCache.put("transport/route", trip)
        MemoryCache.put("transport/page", "MAP")
        TripFollow.host = object : TripHost {
            override fun start(context: Context) = TripFollowWork.onStart(context)
            override fun stop(context: Context) = TripFollowWork.onStop()
            override fun positions(context: Context) = flow {
                repeat(20) { emit(PositionFix(at(0.0, 20.0 + it), 90f, 1f, 5f, elapsedMs(), "gps")); delay(100) }
            }
            override fun elapsedMs() = System.currentTimeMillis()
            override fun feelShaking(context: Context, onRead: (Double) -> Unit) = {}
            override fun sayNext(context: Context, title: String, stop: String?) = Unit
            override fun sayGetOff(context: Context, title: String, stop: String) = Unit
        }
        if (follow) TripFollow.start(rule.activity, trip)
        Thread.sleep(if (follow) 1_500 else 0)
        shot(name) { TransportScreen(visible = true) }
        TripFollow.stop(rule.activity)
    }

    @Test fun iphoneRoutePlanned() = iphoneRoute("iphone_route", false)
    @Test fun iphoneRouteFollowed() = iphoneRoute("iphone_follow", true)
}
