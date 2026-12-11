package app.etsprivate.ios

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import platform.UserNotifications.UNNotification
import platform.UserNotifications.UNNotificationPresentationOptionBanner
import platform.UserNotifications.UNNotificationPresentationOptionList
import platform.UserNotifications.UNNotificationPresentationOptionSound
import platform.UserNotifications.UNNotificationPresentationOptions
import platform.UserNotifications.UNNotificationResponse
import platform.UserNotifications.UNUserNotificationCenter
import platform.UserNotifications.UNUserNotificationCenterDelegateProtocol
import platform.darwin.NSObject

object IosPending {
    var mail by mutableStateOf<Pair<String, Long>?>(null)
    var course by mutableStateOf<String?>(null)
    var evaluation by mutableStateOf<String?>(null)
    var tab by mutableStateOf<String?>(null)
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
        withCompletionHandler(UNNotificationPresentationOptionBanner or UNNotificationPresentationOptionList or UNNotificationPresentationOptionSound)
    }

    override fun userNotificationCenter(
        center: UNUserNotificationCenter,
        didReceiveNotificationResponse: UNNotificationResponse,
        withCompletionHandler: () -> Unit,
    ) {
        val info = didReceiveNotificationResponse.notification.request.content.userInfo
        when (info["tab"] as? String) {
            "mail" -> {
                IosPending.tab = "mail"
                val uid = (info["uid"] as? Number)?.toLong()
                if (uid != null) IosPending.mail = (info["folder"] as? String ?: "INBOX") to uid
            }
            "ets" -> {
                IosPending.tab = "ets"
                IosPending.course = info["course"] as? String
                IosPending.evaluation = info["evaluation"] as? String
            }
        }
        withCompletionHandler()
    }
}
