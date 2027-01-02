package app.etsprivate.ios

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.etsprivate.NotificationTarget
import app.etsprivate.ets.Notice
import app.etsprivate.ets.Notifier
import app.etsprivate.platform.IosContext
import app.etsprivate.platform.PlatformContext
import app.etsprivate.platform.prefs
import app.etsprivate.time.nowMillis
import app.etsprivate.transit.TripFollow
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotification
import platform.UserNotifications.UNNotificationPresentationOptionBanner
import platform.UserNotifications.UNNotificationPresentationOptionList
import platform.UserNotifications.UNNotificationPresentationOptionSound
import platform.UserNotifications.UNNotificationPresentationOptions
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationResponse
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNNotificationTrigger
import platform.UserNotifications.UNTimeIntervalNotificationTrigger
import platform.UserNotifications.UNUserNotificationCenter
import platform.UserNotifications.UNUserNotificationCenterDelegateProtocol
import platform.darwin.NSObject

object IosPending {
    var target by mutableStateOf<NotificationTarget?>(null)
}

private val router by lazy { NotificationRouter() }

fun installNotificationRouter() {
    UNUserNotificationCenter.currentNotificationCenter().delegate = router
}

class NotificationRouter : NSObject(), UNUserNotificationCenterDelegateProtocol {
    override fun userNotificationCenter(
        center: UNUserNotificationCenter,
        willPresentNotification: UNNotification,
        withCompletionHandler: (UNNotificationPresentationOptions) -> Unit,
    ) {
        if (IosTripHost.isQuiet(willPresentNotification.request.identifier)) return withCompletionHandler(UNNotificationPresentationOptionList)
        withCompletionHandler(UNNotificationPresentationOptionBanner or UNNotificationPresentationOptionList or UNNotificationPresentationOptionSound)
    }

    override fun userNotificationCenter(
        center: UNUserNotificationCenter,
        didReceiveNotificationResponse: UNNotificationResponse,
        withCompletionHandler: () -> Unit,
    ) {
        if (didReceiveNotificationResponse.actionIdentifier == TRIP_STOP) {
            TripFollow.stop(IosContext)
            return withCompletionHandler()
        }
        val info = didReceiveNotificationResponse.notification.request.content.userInfo
        (info["tab"] as? String)?.let { tab ->
            IosPending.target = NotificationTarget(
                tab = tab,
                folder = info["folder"] as? String,
                uid = (info["uid"] as? Number)?.toLong(),
                courseAcronym = info["course"] as? String,
                evaluationTitle = info["evaluation"] as? String,
                page = info["page"] as? String,
            )
        }
        withCompletionHandler()
    }
}

object IosNotices : Notifier {
    private const val PREFS = "notices"
    private const val KEPT = "kept"

    private const val MOST = 50

    override fun show(context: PlatformContext, notice: Notice) = add(notice, null)

    override fun schedule(context: PlatformContext, notices: List<Notice>) {
        val store = context.prefs(PREFS)
        val center = UNUserNotificationCenter.currentNotificationCenter()
        center.removePendingNotificationRequestsWithIdentifiers(store.getStringSet(KEPT, emptySet()).orEmpty().toList())
        val next = notices.take(MOST)
        next.forEach { notice ->
            val seconds = (notice.at - nowMillis()) / 1000.0
            if (seconds > 0) add(notice, UNTimeIntervalNotificationTrigger.triggerWithTimeInterval(seconds, repeats = false))
        }
        store.putStringSet(KEPT, next.map { it.id }.toSet())
    }

    override fun clear(context: PlatformContext) {
        schedule(context, emptyList())
        UNUserNotificationCenter.currentNotificationCenter().removeAllDeliveredNotifications()
    }

    private fun add(notice: Notice, trigger: UNNotificationTrigger?) {
        val content = UNMutableNotificationContent().apply {
            setTitle(notice.title)
            setBody(notice.text)
            setSound(UNNotificationSound.defaultSound)
            setUserInfo(buildMap<Any?, Any?> {
                put("tab", "ets")
                notice.course?.let { put("course", it) }
                notice.evaluation?.let { put("evaluation", it) }
            })
        }
        UNUserNotificationCenter.currentNotificationCenter()
            .addNotificationRequest(UNNotificationRequest.requestWithIdentifier(notice.id, content, trigger), null)
    }
}
