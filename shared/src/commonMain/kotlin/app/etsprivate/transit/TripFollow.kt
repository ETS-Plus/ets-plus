package app.etsprivate.transit

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.etsprivate.platform.PlatformContext
import app.etsprivate.platform.formatString
import app.etsprivate.res.R
import app.etsprivate.settings.Settings
import app.etsprivate.time.nowMillis
import app.etsprivate.transport.Itinerary
import app.etsprivate.transport.LatLng
import app.etsprivate.transport.Milestone
import app.etsprivate.transport.isRail
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

interface TripHost {
    fun start(context: PlatformContext)

    fun stop(context: PlatformContext)

    fun positions(context: PlatformContext): Flow<PositionFix>

    fun elapsedMs(): Long

    fun feelShaking(context: PlatformContext, onRead: (Double) -> Unit): () -> Unit

    fun sayNext(context: PlatformContext, title: String, stop: String?)

    fun sayGetOff(context: PlatformContext, title: String, stop: String)
}

object TripFollow {
    var trip: Itinerary? by mutableStateOf(null)
        private set

    var state: TrackState? by mutableStateOf(null)
        internal set

    var lastPlace: LatLng? by mutableStateOf(null)
        internal set

    var stopsLeft: Int? by mutableStateOf(null)
        internal set

    var getOffLeg: Int? by mutableStateOf(null)
        internal set

    lateinit var host: TripHost

    fun start(context: PlatformContext, itinerary: Itinerary) {
        trip = itinerary
        host.start(context)
    }

    fun stop(context: PlatformContext) {
        trip = null
        state = null
        lastPlace = null
        stopsLeft = null
        getOffLeg = null
        host.stop(context)
    }

    val active: Boolean get() = trip != null

    fun isSameTrip(other: Itinerary): Boolean {
        val current = trip ?: return false
        return rides(current) == rides(other)
    }

    private fun rides(itinerary: Itinerary) = itinerary.milestones
        .filter { it.isTransit }
        .map { Triple(it.routeShortName?.trim(), it.departureStop?.trim(), it.arrivalStop?.trim()) }
}

object TripFollowWork {
    private var host: TripHost? = null
    private lateinit var context: PlatformContext

    private var scope: CoroutineScope? = null
    private val alerted = mutableSetOf<Int>()

    private var tracker: TripTracker? = null
    private var trackedTrip: Itinerary? = null
    private var filter = FixFilter()
    private var lastFix: PositionFix? = null
    private var vehicles: VehicleWatch? = null
    private var shown: Pair<Int?, Int?>? = null

    private var stopFeeling: () -> Unit = {}
    private var shakeSum = 0.0
    private var shakeCount = 0

    fun opening(): Pair<String, String?> {
        val first = TripFollow.trip?.milestones?.firstOrNull()
        return (first?.summary ?: R.string.tab_transit.text) to first?.arrivalStop
    }

    fun onStart(context: PlatformContext) {
        val host = TripFollow.host
        this.host = host
        this.context = context
        alerted.clear()
        TripFollow.getOffLeg = null
        filter = FixFilter()
        tracker = null
        trackedTrip = null
        shown = null
        vehicles = VehicleWatch()

        val running = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope = running
        running.launch {
            host.positions(context).collect { fix ->
                if (!filter.accept(fix, host.elapsedMs())) return@collect
                lastFix = fix
                TripFollow.lastPlace = fix.point
                currentTracker()?.onFix(fix, nowMillis())
                publish()
                watchForLateness(fix)
            }
        }
        running.launch {
            var second = 0
            while (true) {
                delay(1_000)
                second++
                val now = nowMillis()
                feel(now)
                currentTracker()?.onTick(now)
                publish()
                if (second % 10 == 0) launch { askAboutTheBus() }
            }
        }
        stopFeeling = host.feelShaking(context) { squared ->
            shakeSum += squared
            shakeCount++
        }
    }

    fun onStop() {
        stopFeeling()
        stopFeeling = {}
        scope?.cancel()
        scope = null
        tracker = null
        trackedTrip = null
        host = null

        countedFor = null
        counted.clear()
        waitingAt = null
    }

    private fun currentTracker(): TripTracker? {
        val trip = TripFollow.trip
        if (trip == null) {
            host?.stop(context)
            return null
        }
        if (trip === trackedTrip) return tracker
        val legs = trackLegs(trip) { it.isRail() }
        val existing = tracker
        if (existing != null && trackedTrip?.let { TripFollow.isSameTrip(trip) } == true) {
            existing.retime(legs)
        } else {
            tracker = TripTracker(legs)
            alerted.clear()
            TripFollow.getOffLeg = null
        }
        trackedTrip = trip
        return tracker
    }

    private fun feel(now: Long) {
        if (shakeCount == 0) return
        val rms = sqrt(shakeSum / shakeCount)
        shakeSum = 0.0
        shakeCount = 0
        tracker?.onShake(now, rms)
    }

    private suspend fun askAboutTheBus() {
        val watch = vehicles ?: return
        val state = TripFollow.state
        val tracked = tracker?.legs
        val leg = state?.point?.legIndex?.let { tracked?.getOrNull(it) }
            ?.takeIf { it.isTransit && !it.isRail && state.mode == TrackMode.ON_ROUTE }
        val fresh = lastFix?.takeIf { TripFollow.host.elapsedMs() - it.elapsedMs < 15_000 }
        watch.step(leg?.milestone, fresh?.point)
        TripFollow.stopsLeft = watch.stopsLeft
    }

    private fun publish() {
        val tracker = tracker ?: return
        val state = tracker.state
        TripFollow.state = state
        val point = state.point ?: return
        val leg = tracker.legs.getOrNull(point.legIndex) ?: return

        val stops = TripFollow.stopsLeft?.takeIf { leg.isTransit && !leg.isRail }
        if (shown != point.legIndex to stops) {
            shown = point.legIndex to stops
            val stop = listOfNotNull(
                leg.milestone.arrivalStop,
                stops?.let { formatString(R.string.transit_map_stops.text, it) },
            ).joinToString(" · ")
            host?.sayNext(context, leg.milestone.summary, stop)
        }
        if (state.mode == TrackMode.ON_ROUTE || state.mode == TrackMode.UNDERGROUND) alertIfDue(point, leg, state)
    }

    private fun alertIfDue(point: TripPoint, leg: TrackedLeg, state: TrackState) {
        if (!leg.isTransit || point.legIndex in alerted) return
        val rail = leg.isRail

        val due = if (rail) {
            val station = state.railStation
            val last = leg.stations.lastIndex
            if (station != null && last >= 1) {
                (state.railMoving && station >= last - 1) || station >= last
            } else {
                point.alongMeters >= leg.length - 600
            }
        } else {
            val left = TripFollow.stopsLeft
            val remaining = leg.length - point.alongMeters
            if (left != null) {
                left <= 1 && remaining <= 1_000
            } else {
                val spacing = leg.milestone.stopCount?.let { leg.length / it } ?: 0.0
                remaining <= maxOf(300.0, spacing)
            }
        }
        if (!due) return

        alerted.add(point.legIndex)

        TripFollow.getOffLeg = point.legIndex
        if (!(if (rail) Settings.getMetroAlerts(context) else Settings.getBusAlerts(context))) return
        host?.sayGetOff(
            context,
            (if (rail) R.string.transit_alert_metro_title else R.string.transit_alert_bus_title).text,
            leg.milestone.arrivalStop ?: leg.milestone.summary,
        )
    }

    private var waitingAt: Triple<Milestone, Long, LatLng>? = null

    private var countedFor: Itinerary? = null
    private val counted = mutableSetOf<Pair<String?, String?>>()

    private fun rideOf(leg: Milestone) = leg.routeShortName?.trim() to leg.departureStop?.trim()

    private fun watchForLateness(fix: PositionFix) {
        if (!Settings.getTrackDelays(context)) return
        val trip = TripFollow.trip ?: return
        val now = nowMillis() / 1000
        if (countedFor?.let { TripFollow.isSameTrip(it) } != true) {
            countedFor = trip
            counted.clear()
            waitingAt = null
        }
        val waiting = waitingAt

        if (waiting != null) {
            val (leg, due, stop) = waiting

            val away = distanceMeters(stop, fix.point)
            val leftTheStop = away > 200 || (away > 80 && (fix.speed ?: 0f) > 6f)
            if (!leftTheStop) return
            waitingAt = null
            counted += rideOf(leg)
            TripStats.record(context, wasLate = now > due + 60)
            return
        }

        val ride = trip.milestones.firstOrNull { leg ->
            leg.isTransit &&
                rideOf(leg) !in counted &&
                leg.departureTime > 0 &&
                now > leg.departureTime - 600 &&
                now < leg.departureTime + 3_600 &&
                leg.departPoint?.let { distanceMeters(it, fix.point) < 150 } == true
        } ?: return
        if ((fix.speed ?: 0f) > 3f) return
        waitingAt = Triple(ride, ride.departureTime, ride.departPoint ?: return)
    }
}
