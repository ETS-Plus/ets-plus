@file:OptIn(ExperimentalComposeUiApi::class, ExperimentalForeignApi::class)

package app.etsprivate.ios

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.ComposeUIViewController
import app.etsprivate.PAGE_ETS
import app.etsprivate.auth.TokenStore
import app.etsprivate.cache.MemoryCache
import app.etsprivate.demo.DemoState
import app.etsprivate.ets.EtsScreen
import app.etsprivate.ets.GradesNotifier
import app.etsprivate.ets.GradesSync
import app.etsprivate.mail.MailCheck
import app.etsprivate.mail.MailPlatform
import app.etsprivate.mail.MailScreen
import app.etsprivate.platform.IosContext
import app.etsprivate.platform.PlatformContext
import app.etsprivate.platform.formatString
import app.etsprivate.res.Plurals
import app.etsprivate.res.R
import app.etsprivate.res.stringResource
import app.etsprivate.settings.AccountData
import app.etsprivate.settings.Settings
import app.etsprivate.settings.SettingsScreen
import app.etsprivate.transport.TransportScreen
import app.etsprivate.ui.platform.BackgroundChecks
import app.etsprivate.ui.platform.PlatformScreens
import app.etsprivate.ui.platform.PlatformSettings
import app.etsprivate.ui.platform.openUrl
import app.etsprivate.ui.platform.shareFile
import app.etsprivate.widget.WidgetSnapshot
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSBundle
import platform.Foundation.NSDate
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UIKit.UIBackgroundRefreshStatus
import platform.UIKit.UIViewController
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionBadge
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNUserNotificationCenter
import platform.WebKit.WKWebsiteDataStore
import androidx.compose.ui.graphics.vector.ImageVector
import app.etsprivate.res.StringKey
import app.etsprivate.ui.AppFrame
import app.etsprivate.ui.AppLook
import app.etsprivate.ui.BarButton

fun MainViewController(): UIViewController = ComposeUIViewController { IosApp() }

const val REFRESH_TASK = "ca.synocti.etsplus.refresh"

private enum class IosTab(val label: StringKey, val icon: ImageVector) {
    ETS(R.string.tab_ets, Icons.Outlined.School),
    MAIL(R.string.tab_mail, Icons.Outlined.Mail),
    TRANSPORT(R.string.tab_transit, Icons.Outlined.DirectionsBus),
    SETTINGS(R.string.tab_settings, Icons.Outlined.Settings),
}

private var generation by mutableIntStateOf(0)

@Composable
fun IosApp() {
    remember { IosPlatform.install() }
    key(generation) {
        var theme by remember { mutableStateOf(Settings.getTheme(IosContext)) }
        AppLook(theme) {
            var tab by rememberSaveable { mutableStateOf(ScreenshotFlags.tab?.let { t -> IosTab.entries.firstOrNull { it.name == t } } ?: IosTab.ETS) }

            val signedIn = TokenStore.revision.let {
                TokenStore.load(IosContext, "ets") != null ||
                    TokenStore.load(IosContext, "mail") != null
            }
            LaunchedEffect(signedIn) {
                if (signedIn && !ScreenshotFlags.taking) {
                    UNUserNotificationCenter.currentNotificationCenter().requestAuthorizationWithOptions(
                        UNAuthorizationOptionAlert or UNAuthorizationOptionSound or UNAuthorizationOptionBadge,
                    ) { _, _ -> }
                    scheduleRefresh(IosContext)
                }
            }

            LaunchedEffect(IosPending.tab) {
                when (IosPending.tab) {
                    "mail" -> tab = IosTab.MAIL
                    "ets" -> tab = IosTab.ETS
                }
                IosPending.tab = null
            }
            AppFrame(
                IosTab.entries.map { entry ->
                    BarButton(stringResource(entry.label), entry.icon, selected = tab == entry) { tab = entry }
                },
            ) { padding ->
                Box(Modifier.fillMaxSize().padding(padding)) {
                    when (tab) {
                        IosTab.ETS -> EtsScreen(
                            rootPage = ScreenshotFlags.page,
                            openCourseAcronym = IosPending.course,
                            openEvaluationTitle = IosPending.evaluation,
                            onOpenHandled = { IosPending.course = null; IosPending.evaluation = null },
                        )
                        IosTab.MAIL -> MailScreen(
                            openFolder = IosPending.mail?.first,
                            openUid = IosPending.mail?.second,
                            onOpenHandled = { IosPending.mail = null },
                        )
                        IosTab.TRANSPORT -> TransportScreen()
                        IosTab.SETTINGS -> SettingsScreen(
                            currentTheme = theme,
                            onThemeChange = { theme = it; Settings.setTheme(IosContext, it) },
                        )
                    }
                }
            }
        }
    }
}

object IosPlatform {
    fun install() {
        PlatformScreens.oauthWebView = { authorizeUrl, redirectPrefix, onCode, onError, onCancel ->
            IosOAuthWebView(authorizeUrl, redirectPrefix, onCode, onError, onCancel)
        }
        PlatformScreens.inAppBrowser = { url, onBack, visible -> IosInAppBrowser(url, onBack, visible) }

        MailPlatform.htmlBody = { html, pictures, images, onLinkClick, _ -> IosHtmlView(html, images, onLinkClick, pictures = pictures, scrolls = true) }
        MailPlatform.quotedMessage = { html, text, images, modifier ->
            if (html != null) IosHtmlView(html, images, onLinkClick = {}, modifier = modifier)
            else Text(text, style = MaterialTheme.typography.bodyMedium, modifier = modifier)
        }
        MailPlatform.attachmentPreview = { filename, mimeType, bytes, onBack -> IosAttachmentPreview(filename, mimeType, bytes, onBack) }
        MailPlatform.openWithSystemViewer = { context, filename, mimeType, bytes ->
            shareFile(context, filename, mimeType, bytes)
        }
        MailPlatform.openLink = { context, url, openHere ->
            if (url.startsWith("http")) openHere(url) else openUrl(context, url)
        }
        MailPlatform.filePicker = { onPicked -> rememberDocumentPicker(onPicked) }

        installNotifiers()
        installNotificationRouter()
        installTransport()
        IosDemo.install(IosContext)
        ScreenshotFlags.apply()

        PlatformSettings.versionName =
            (NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String).orEmpty()
        PlatformSettings.background = IosBackgroundChecks
        PlatformSettings.recreate = { generation++ }
        AccountData.clearPlatform = { _, account ->
            if (account == "mail") {
                UNUserNotificationCenter.currentNotificationCenter().removeDeliveredNotificationsWithIdentifiers(listOf("new-mail"))
            }

            WKWebsiteDataStore.defaultDataStore().removeDataOfTypes(
                WKWebsiteDataStore.allWebsiteDataTypes(), modifiedSince = NSDate.dateWithTimeIntervalSince1970(0.0),
            ) {}
        }
        PlatformSettings.refreshWidgets = { WidgetSnapshot.write(it) }
    }

    fun installNotifiers() {
        GradesSync.notifier = IosGradesNotifier
        MailCheck.notifier = { _, fresh ->
            val newest = fresh.maxByOrNull { it.date }
            val content = UNMutableNotificationContent().apply {
                setTitle(if (fresh.size == 1) newest?.from.orEmpty() else formatString(
                    Plurals.mail_notification_new(fresh.size), fresh.size,
                ))
                setBody(if (fresh.size == 1) newest?.subject.orEmpty() else fresh.joinToString(" · ") { it.from })

                setUserInfo(buildMap<Any?, Any?> {
                    put("tab", "mail")
                    if (fresh.size == 1 && newest != null) { put("folder", "INBOX"); put("uid", newest.uid) }
                })
            }
            UNUserNotificationCenter.currentNotificationCenter()
                .addNotificationRequest(UNNotificationRequest.requestWithIdentifier("new-mail", content, null), null)
        }
        MailPlatform.clearNotification = { _, _ ->
            UNUserNotificationCenter.currentNotificationCenter().removeDeliveredNotificationsWithIdentifiers(listOf("new-mail"))
        }
    }
}

private object IosGradesNotifier : GradesNotifier {
    override fun show(context: PlatformContext, courseAcronyms: List<String>, evaluationTitle: String?) {
        val content = UNMutableNotificationContent().apply {
            setTitle(Plurals.ets_notification_new_grades(courseAcronyms.size).let {
                formatString(it, courseAcronyms.size)
            })
            setBody(courseAcronyms.joinToString(", "))

            setUserInfo(buildMap<Any?, Any?> {
                put("tab", "ets")
                if (courseAcronyms.size == 1) {
                    put("course", courseAcronyms.first())
                    evaluationTitle?.let { put("evaluation", it) }
                }
            })
        }
        val request = UNNotificationRequest.requestWithIdentifier("new-grades", content, null)
        UNUserNotificationCenter.currentNotificationCenter().addNotificationRequest(request, null)
    }

    override fun clear(context: PlatformContext) {
        UNUserNotificationCenter.currentNotificationCenter().removeDeliveredNotificationsWithIdentifiers(listOf("new-grades"))
    }
}

private object IosBackgroundChecks : BackgroundChecks {
    override fun allowed(context: PlatformContext) =
        UIApplication.sharedApplication.backgroundRefreshStatus == UIBackgroundRefreshStatus.UIBackgroundRefreshStatusAvailable

    override fun requestAllowed(context: PlatformContext) {
        UNUserNotificationCenter.currentNotificationCenter().requestAuthorizationWithOptions(
            UNAuthorizationOptionAlert or UNAuthorizationOptionSound or UNAuthorizationOptionBadge,
        ) { _, _ -> }
        openUrl(context, UIApplicationOpenSettingsURLString)
    }

    override fun scheduleMail(context: PlatformContext) = scheduleRefresh(context)
    override fun scheduleEts(context: PlatformContext) = scheduleRefresh(context)
    override fun lastMail(context: PlatformContext) = MailCheck.lastSync(context)
    override fun lastEts(context: PlatformContext) = GradesSync.lastSync(context)

    @Composable
    override fun OnResume(onResume: () -> Unit) {
        LaunchedEffect(Unit) { onResume() }
    }
}

object ScreenshotFlags {
    private val defaults get() = platform.Foundation.NSUserDefaults.standardUserDefaults
    val tab: String? get() = defaults.stringForKey("etsplusTab")
    val page: String? get() = defaults.stringForKey("etsplusPage")
    val taking: Boolean get() = defaults.boolForKey("etsplusDemo")

    fun apply() {
        if (defaults.boolForKey("etsplusDemo") && DemoState.answers == null) {
            DemoState.start?.invoke(IosContext)
        }
        page?.let { MemoryCache.put(PAGE_ETS, it) }
    }
}
