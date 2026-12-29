package app.etsprivate.transit

import androidx.compose.ui.graphics.Color
import app.etsprivate.transport.Itinerary
import app.etsprivate.transport.LatLng
import app.etsprivate.transport.MapLeg
import app.etsprivate.transport.Milestone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NextRideTest {
    private val stop = LatLng(45.50, -73.56)
    private val far = LatLng(45.55, -73.60)

    private fun ride(route: String, leaves: Long, arrives: Long, from: LatLng) = Milestone(
        summary = route, isTransit = true, mode = null, routeShortName = route, title = null, vehicleType = null, color = null,
        directionTransit = null, departureStop = null, arrivalStop = null, departureTime = leaves, arrivalTime = arrives,
        durationSeconds = 0.0, distanceMeters = 0.0, polyline = null, departPoint = from, arrivePoint = null, agencyCode = null, stopCount = null,
    )

    private val first = ride("24", 1_000, 1_600, stop)
    private val second = ride("Orange", 2_000, 2_600, far)
    private val legs = listOf(first, second).map { MapLeg(it, listOf(it.departPoint!!), Color.Red) }

    @Test
    fun waitsForTheRideWhoseStopIsHereThenForNothingWhileRiding() {
        assertEquals(legs[0], waitedLeg(legs, null, null, now = 500))
        val riding = TripPoint(0, 300.0, estimated = false)
        assertEquals("still at the stop, late or not", legs[0], waitedLeg(legs, riding, stop, now = 1_100))
        assertNull(waitedLeg(legs, riding, LatLng(45.52, -73.58), now = 1_300))
        assertEquals(legs[1], waitedLeg(legs, riding, far, now = 1_300))
        assertEquals("the first is over", legs[1], waitedLeg(legs, null, null, now = 1_700))
    }

    @Test
    fun takesAnEarlierDepartureOnlyWhenItIsReallyEarlier() {
        val trip = Itinerary(departureTime = 1_000, arrivalTime = 2_600, milestones = listOf(first, second))
        assertNull("gone, planned, or a rounding away", trip.leavingEarlier(second, listOf(1_300, 1_950, 2_000), now = 1_400))
        val sooner = trip.leavingEarlier(second, listOf(2_000, 1_700), now = 1_400)!!
        assertEquals(listOf(first, second.copy(departureTime = 1_700, arrivalTime = 2_300)), sooner.milestones)
        assertNull("another trip's", trip.leavingEarlier(second.copy(), listOf(1_700), now = 1_400))
    }
}
