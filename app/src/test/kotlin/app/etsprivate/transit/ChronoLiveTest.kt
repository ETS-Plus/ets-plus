package app.etsprivate.transit

import app.etsprivate.transport.Chrono
import app.etsprivate.transport.Place
import app.etsprivate.transport.decodePolyline
import app.etsprivate.transport.durationLabel
import app.etsprivate.transport.isRail
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ChronoLiveTest {
    @Test fun plansFromBerriToTheSchool(): Unit = runBlocking {
        assumeTrue(System.getProperty("chrono.live") == "true")
        val places = Chrono.suggestPlaces("Berri-UQAM")
        println("places: ${places.take(3)}")
        assertTrue(places.isNotEmpty())
        val school = Place("ETS, Pavillon A", "ChIJU4_0wfIbyUwRz0kGq6rQtxs", null, null)
        val trips = Chrono.itineraries(places.first(), school)
        trips.take(2).forEach { trip ->
            println("${durationLabel(trip)}: " + trip.milestones.joinToString(" > ") { "${it.routeShortName ?: "walk"}(${it.vehicleType}, ${it.color}, ${it.polyline?.length})" })
        }
        assertTrue(trips.isNotEmpty())
        assertTrue(trips.first().milestones.any { it.polyline?.let(::decodePolyline)?.isNotEmpty() == true })

        trips.flatMap { it.milestones }.firstOrNull { it.isTransit }?.let { ride ->
            println("next departures of ${ride.routeShortName}: ${Chrono.nextDepartures(ride)}")
        }
        trips.flatMap { it.milestones }.firstOrNull { it.isTransit && !it.isRail() }?.let { ride ->
            val vehicles = Chrono.vehiclePositions(ride.agencyCode!!, ride.routeId!!)
            println("on ${ride.agencyCode} ${ride.routeId}: ${vehicles.take(2)}")
            vehicles.firstOrNull()?.let { println("stops: ${Chrono.tripStops(ride.agencyCode!!, ride.routeId!!, it.tripId).take(2)}") }
        }

        Chrono::class.java.getDeclaredField("accessToken").apply { isAccessible = true }.set(Chrono, null)
        val asked = mutableListOf<String>()
        Chrono.onAnswer = { method, path, status, _, _, _ -> asked += "$method ${path.substringBefore('?')} $status" }
        assertTrue(Chrono.suggestPlaces("Berri-UQAM").isNotEmpty())
        Chrono.onAnswer = null
        assertEquals(listOf("POST /ws/profils/token 200", "GET /ws/planificateur/lieux/suggestions 200"), asked)
    }
}
