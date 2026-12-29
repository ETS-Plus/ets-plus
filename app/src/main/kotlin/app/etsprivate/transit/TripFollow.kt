package app.etsprivate.transit

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import app.etsprivate.MainActivity
import app.etsprivate.platform.formatString
import app.etsprivate.res.R
import app.etsprivate.settings.Settings
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import app.etsprivate.transport.LatLng
import app.etsprivate.transport.Milestone
import app.etsprivate.transport.Itinerary
import app.etsprivate.transport.isRail

object TripFollow {
    var trip: Itinerary? by mutableStateOf(null)
        private set

    var state: TrackState? by mutableStateOf(null)
        internal set

    var stopsLeft: Int? by mutableStateOf(null)
        internal set

    fun start(context: Context, itinerary: Itinerary) {
        trip = itinerary
        TripService.start(context, TripService.ACTION_FOLLOW)
    }

    fun stop(context: Context) {
        trip = null
        state = null
        stopsLeft = null

        context.getSystemService(NotificationManager::class.java)?.let { manager ->
            manager.cancel(TripFollowWork.ALERT_ID)
            manager.cancel(TripFollowWork.ONGOING_ID)
        }
        TripService.stop(context)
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
    private var service: TripService? = null
    private val context: Context get() = service!!

    private var scope: CoroutineScope? = null
    private val alerted = mutableSetOf<Int>()

    private var tracker: TripTracker? = null
    private var trackedTrip: Itinerary? = null
    private var filter = FixFilter()
    private var lastFix: PositionFix? = null
    private var vehicles: VehicleWatch? = null
    private var shown: Pair<Int?, Int?>? = null

    private var sensors: SensorManager? = null
    private var shakeSum = 0.0
    private var shakeCount = 0

    private val shaking = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val (x, y, z) = Triple(event.values[0], event.values[1], event.values[2])
            shakeSum += (x * x + y * y + z * z).toDouble()
            shakeCount++
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    fun onStart(service: TripService) {
        this.service = service
        alerted.clear()
        filter = FixFilter()
        tracker = null
        trackedTrip = null
        shown = null
        vehicles = VehicleWatch()
        ensureChannels(service)

        val first = TripFollow.trip?.milestones?.firstOrNull()
        service.startForeground(
            ONGOING_ID,
            ongoingNotification(first?.summary ?: R.string.tab_transit.text, first?.arrivalStop),
        )

        val running = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope = running
        running.launch {
            CurrentPosition.updates(service).collect { fix ->
                if (!filter.accept(fix, SystemClock.elapsedRealtime())) return@collect
                lastFix = fix
                currentTracker()?.onFix(fix, System.currentTimeMillis())
                publish()
                watchForLateness(fix)
            }
        }
        running.launch {
            var second = 0
            while (true) {
                delay(1_000)
                second++
                val now = System.currentTimeMillis()
                feel(now)
                currentTracker()?.onTick(now)
                publish()
                if (second % 10 == 0) launch { askAboutTheBus() }
            }
        }
        sensors = service.getSystemService(SensorManager::class.java)?.also { manager ->
            manager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)?.let { sensor ->
                manager.registerListener(shaking, sensor, SensorManager.SENSOR_DELAY_UI)
            }
        }
    }

    fun onStop() {
        sensors?.unregisterListener(shaking)
        sensors = null
        scope?.cancel()
        scope = null
        tracker = null
        trackedTrip = null
        service = null

        countedFor = null
        counted.clear()
        waitingAt = null
    }

    private fun currentTracker(): TripTracker? {
        val trip = TripFollow.trip
        if (trip == null) {
            service?.stopSelf()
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
        val fresh = lastFix?.takeIf { SystemClock.elapsedRealtime() - it.elapsedMs < 15_000 }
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
            notify(ONGOING_ID, ongoingNotification(leg.milestone.summary, stop))
        }
        if (state.mode == TrackMode.ON_ROUTE || state.mode == TrackMode.UNDERGROUND) alertIfDue(point, leg, state)
    }

    private fun alertIfDue(point: TripPoint, leg: TrackedLeg, state: TrackState) {
        if (!leg.isTransit || point.legIndex in alerted) return
        val rail = leg.isRail
        val wanted = if (rail) Settings.getMetroAlerts(context) else Settings.getBusAlerts(context)
        if (!wanted) return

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
        notify(
            ALERT_ID,
            NotificationCompat.Builder(context, ALERT_CHANNEL)
                .setSmallIcon(android.R.drawable.ic_dialog_map)
                .setContentTitle(
                    (if (rail) R.string.transit_alert_metro_title else R.string.transit_alert_bus_title).text,
                )
                .setContentText(leg.milestone.arrivalStop ?: leg.milestone.summary)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
                .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
                .setAutoCancel(true)
                .setContentIntent(openApp())
                .build(),
        )
    }

    private var waitingAt: Triple<Milestone, Long, LatLng>? = null

    private var countedFor: Itinerary? = null
    private val counted = mutableSetOf<Pair<String?, String?>>()

    private fun rideOf(leg: Milestone) = leg.routeShortName?.trim() to leg.departureStop?.trim()

    private fun watchForLateness(fix: PositionFix) {
        if (!Settings.getTrackDelays(context)) return
        val trip = TripFollow.trip ?: return
        val now = System.currentTimeMillis() / 1000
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

    private fun ongoingNotification(title: String, stop: String?): Notification {
        val stopIntent = PendingIntent.getService(
            context,
            1,
            TripService.intent(context, TripService.ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(context, ONGOING_CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_map)
            .setContentTitle(title)
            .setContentText(stop.orEmpty())

            .addAction(0, R.string.transit_follow_stop.text, stopIntent)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setContentIntent(openApp())
            .build()
    }

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun notify(id: Int, notification: Notification) {
        val manager = NotificationManagerCompat.from(context)
        if (manager.areNotificationsEnabled()) manager.notify(id, notification)
    }

    private const val ONGOING_CHANNEL = "trip-following"

    private const val ALERT_CHANNEL = "trip-get-off-loud"
    const val ONGOING_ID = 4301
    const val ALERT_ID = 4302

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                ONGOING_CHANNEL,
                R.string.transit_follow_channel.text,
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
        manager.createNotificationChannel(
            NotificationChannel(
                ALERT_CHANNEL,
                R.string.transit_alert_channel.text,
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 400, 200, 400)
                setSound(
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
            },
        )
    }
}
