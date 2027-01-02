@file:OptIn(ExperimentalForeignApi::class)

package app.etsprivate.ios

import app.etsprivate.NavDestination
import app.etsprivate.platform.PlatformContext
import app.etsprivate.res.R
import app.etsprivate.time.nowMillis
import app.etsprivate.transit.PositionFix
import app.etsprivate.transit.TripFollowWork
import app.etsprivate.transit.TripHost
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import platform.CoreLocation.CLActivityTypeOtherNavigation
import platform.CoreLocation.CLLocation
import platform.CoreLocation.CLLocationManager
import platform.CoreLocation.CLLocationManagerDelegateProtocol
import platform.CoreLocation.kCLLocationAccuracyBest
import platform.CoreMotion.CMMotionManager
import platform.Foundation.NSError
import platform.Foundation.NSOperationQueue
import platform.Foundation.timeIntervalSince1970
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationAction
import platform.UserNotifications.UNNotificationActionOptionNone
import platform.UserNotifications.UNNotificationCategory
import platform.UserNotifications.UNNotificationCategoryOptionNone
import platform.UserNotifications.UNNotificationInterruptionLevel
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNUserNotificationCenter
import platform.darwin.NSObject

private const val NEXT = "trip-next"
private const val GET_OFF = "trip-get-off"
private const val TRIP_CATEGORY = "trip"
internal const val TRIP_STOP = "trip-stop"

object IosTripHost : TripHost {
    private var running = false

    override fun start(context: PlatformContext) {
        if (running) return
        running = true
        UNUserNotificationCenter.currentNotificationCenter().setNotificationCategories(
            setOf(
                UNNotificationCategory.categoryWithIdentifier(
                    TRIP_CATEGORY,
                    actions = listOf(UNNotificationAction.actionWithIdentifier(TRIP_STOP, R.string.transit_follow_stop.text, UNNotificationActionOptionNone)),
                    intentIdentifiers = emptyList<String>(), options = UNNotificationCategoryOptionNone,
                ),
            ),
        )
        TripFollowWork.opening().let { (title, stop) -> sayNext(context, title, stop) }
        TripFollowWork.onStart(context)
    }

    override fun stop(context: PlatformContext) {
        if (!running) return
        running = false
        TripFollowWork.onStop()
        UNUserNotificationCenter.currentNotificationCenter().removeDeliveredNotificationsWithIdentifiers(listOf(NEXT, GET_OFF))
    }

    override fun positions(context: PlatformContext): Flow<PositionFix> = callbackFlow {
        val listener = FixListener { trySend(it) }
        val manager = CLLocationManager().apply {
            delegate = listener
            desiredAccuracy = kCLLocationAccuracyBest
            activityType = CLActivityTypeOtherNavigation

            pausesLocationUpdatesAutomatically = false
            allowsBackgroundLocationUpdates = true
            showsBackgroundLocationIndicator = true
        }
        manager.startUpdatingLocation()
        awaitClose {
            manager.stopUpdatingLocation()

            listener.onFix = {}
        }
    }

    override fun elapsedMs(): Long = nowMillis()

    override fun feelShaking(context: PlatformContext, onRead: (Double) -> Unit): () -> Unit {
        val motion = CMMotionManager()
        if (!motion.deviceMotionAvailable) return {}
        motion.deviceMotionUpdateInterval = 0.06
        motion.startDeviceMotionUpdatesToQueue(NSOperationQueue.mainQueue) { read, _ ->
            read?.userAcceleration?.useContents { onRead((x * x + y * y + z * z) * G * G) }
        }
        return { motion.stopDeviceMotionUpdates() }
    }

    override fun sayNext(context: PlatformContext, title: String, stop: String?) = post(NEXT, title, stop.orEmpty()) {
        setInterruptionLevel(UNNotificationInterruptionLevel.UNNotificationInterruptionLevelPassive)
        setCategoryIdentifier(TRIP_CATEGORY)
    }

    override fun sayGetOff(context: PlatformContext, title: String, stop: String) = post(GET_OFF, title, stop) {
        setSound(UNNotificationSound.defaultSound)
    }

    private fun post(id: String, title: String, body: String, more: UNMutableNotificationContent.() -> Unit) {
        val content = UNMutableNotificationContent().apply {
            setTitle(title)
            setBody(body)
            setUserInfo(mapOf<Any?, Any?>("tab" to "ets", "page" to NavDestination.TRANSIT.id))
            more()
        }
        UNUserNotificationCenter.currentNotificationCenter()
            .addNotificationRequest(UNNotificationRequest.requestWithIdentifier(id, content, null), null)
    }

    private const val G = 9.80665

    fun isQuiet(id: String) = id == NEXT
}

private class FixListener(var onFix: (PositionFix) -> Unit) : NSObject(), CLLocationManagerDelegateProtocol {
    override fun locationManager(manager: CLLocationManager, didUpdateLocations: List<*>) {
        didUpdateLocations.forEach { location ->
            if (location !is CLLocation || location.horizontalAccuracy < 0) return@forEach
            onFix(
                PositionFix(
                    point = location.point(),
                    bearing = location.course.takeIf { it >= 0 }?.toFloat(),
                    speed = location.speed.takeIf { it >= 0 }?.toFloat(),
                    accuracy = location.horizontalAccuracy.toFloat(),
                    elapsedMs = (location.timestamp.timeIntervalSince1970 * 1000).toLong(),
                    provider = "gps",
                ),
            )
        }
    }

    override fun locationManager(manager: CLLocationManager, didFailWithError: NSError) = Unit
}
