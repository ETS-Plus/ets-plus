package app.etsprivate.transit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.etsprivate.cache.MemoryCache
import app.etsprivate.time.nowMillis
import app.etsprivate.transport.Chrono
import app.etsprivate.transport.Itinerary
import app.etsprivate.transport.LatLng
import app.etsprivate.transport.MapLeg
import app.etsprivate.transport.Milestone
import app.etsprivate.ui.platform.platformContext

fun waitedLeg(legs: List<MapLeg>, progress: TripPoint?, position: LatLng?, now: Long): MapLeg? {
    val toCome = legs.filter { it.milestone.isTransit && it.milestone.arrivalTime > now }

    val atTheStop = position?.let { here ->
        toCome.firstOrNull { leg -> leg.milestone.departPoint?.let { distanceMeters(it, here) < 80 } == true }
    }
    if (atTheStop != null) return atTheStop
    val riding = progress?.legIndex?.let { legs.getOrNull(it) }?.milestone?.isTransit == true
    return if (riding) null else toCome.firstOrNull()
}

@Composable
fun nextDepartures(waitingFor: MapLeg?, tick: Int): List<Long> {
    val cacheKey = waitingFor?.milestone?.let { "transit/departures/${it.departureStop}/${it.routeShortName}" }

    var departures by remember(cacheKey) { mutableStateOf<List<Long>>(emptyList()) }

    LaunchedEffect(waitingFor, tick / 180) {
        val leg = waitingFor?.milestone
        if (leg == null || cacheKey == null) return@LaunchedEffect
        val cached = MemoryCache.get<Pair<Long, List<Long>>>(cacheKey)
        val now = nowMillis()

        if (cached != null && now - cached.first < 170_000 && cached.second.any { it * 1000 > now }) {
            departures = cached.second.filter { it * 1000 > now }
            return@LaunchedEffect
        }
        val fresh = runCatching { Chrono.nextDepartures(leg, limit = 2) }.getOrDefault(emptyList())
        if (fresh.isNotEmpty()) {
            MemoryCache.put(cacheKey, now to fresh)
            departures = fresh
        }
    }
    return departures
}

@Composable
fun TakeEarlierDeparture(followed: Itinerary?, waitingFor: MapLeg?, departures: List<Long>) {
    val context = platformContext()
    LaunchedEffect(departures, waitingFor, followed) {
        val waiting = waitingFor?.milestone ?: return@LaunchedEffect
        followed?.leavingEarlier(waiting, departures, nowMillis() / 1000)?.let { TripFollow.start(context, it) }
    }
}

fun Itinerary.leavingEarlier(waiting: Milestone, departures: List<Long>, now: Long): Itinerary? {
    val earlier = departures.filter { it > now }.minOrNull() ?: return null

    if (earlier >= waiting.departureTime - 60 || milestones.none { it === waiting }) return null
    val shift = waiting.departureTime - earlier
    return copy(
        milestones = milestones.map {
            if (it === waiting) it.copy(departureTime = it.departureTime - shift, arrivalTime = it.arrivalTime - shift) else it
        },
    )
}
