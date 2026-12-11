@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class, kotlinx.cinterop.ExperimentalForeignApi::class)

package app.etsprivate.ios

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.ComposeUIViewController
import app.etsprivate.ets.EtsScreen
import app.etsprivate.ets.GradesNotifier
import app.etsprivate.ets.GradesSync
import app.etsprivate.mail.MailPlatform
import app.etsprivate.mail.MailScreen
import app.etsprivate.platform.IosContext
import app.etsprivate.platform.PlatformContext
import app.etsprivate.res.R
import app.etsprivate.res.stringResource
import app.etsprivate.settings.Settings
import app.etsprivate.settings.SettingsScreen
import app.etsprivate.ui.AppSnackbarHost
import app.etsprivate.ui.platform.BackgroundChecks
import app.etsprivate.ui.platform.PlatformScreens
import app.etsprivate.ui.platform.PlatformSettings
import app.etsprivate.ui.platform.openUrl
import app.etsprivate.ui.theme.EtsPrivateTheme
import platform.Foundation.NSBundle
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

fun MainViewController(): UIViewController = ComposeUIViewController { IosApp() }

const val REFRESH_TASK = "ca.synocti.etsplus.refresh"

private enum class IosTab { ETS, MAIL, SETTINGS }

private var generation by mutableIntStateOf(0)

@Composable
fun IosApp() {
    remember { IosPlatform.install() }
    key(generation) {
        var theme by remember { mutableStateOf(Settings.getTheme(IosContext)) }
        EtsPrivateTheme(mode = theme) {
            remember { app.etsprivate.ui.Haptics.enabled = Settings.getVibrations(IosContext) }
            app.etsprivate.ui.RespectHaptics {
                var tab by rememberSaveable { mutableStateOf(ScreenshotFlags.tab?.let { t -> IosTab.entries.firstOrNull { it.name == t } } ?: IosTab.ETS) }

                val signedIn = app.etsprivate.auth.TokenStore.revision.let {
                    app.etsprivate.auth.TokenStore.load(IosContext, "ets") != null ||
                        app.etsprivate.auth.TokenStore.load(IosContext, "mail") != null
                }
                androidx.compose.runtime.LaunchedEffect(signedIn) {
                    if (signedIn && !ScreenshotFlags.taking) {
                        UNUserNotificationCenter.currentNotificationCenter().requestAuthorizationWithOptions(
                            UNAuthorizationOptionAlert or UNAuthorizationOptionSound or UNAuthorizationOptionBadge,
                        ) { _, _ -> }
                        scheduleRefresh(IosContext)
                    }
                }

                androidx.compose.runtime.LaunchedEffect(IosPending.tab) {
                    when (IosPending.tab) {
                        "mail" -> tab = IosTab.MAIL
                        "ets" -> tab = IosTab.ETS
                    }
                    IosPending.tab = null
                }
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.surface,
                    snackbarHost = {
                        if (!app.etsprivate.ui.SnackbarLayer.covered) {
                            Box(modifier = Modifier.padding(bottom = app.etsprivate.ui.Immersive.snackbarLift)) { AppSnackbarHost() }
                        }
                    },
                    bottomBar = {
                        if (!app.etsprivate.ui.Immersive.hideBottomBar) NavigationBar {
                            IosTab.entries.forEach { entry ->
                                val label = when (entry) {
                                    IosTab.ETS -> stringResource(R.string.tab_ets)
                                    IosTab.MAIL -> stringResource(R.string.tab_mail)
                                    IosTab.SETTINGS -> stringResource(R.string.tab_settings)
                                }
                                NavigationBarItem(
                                    selected = tab == entry,
                                    onClick = { tab = entry },
                                    icon = {
                                        Icon(
                                            when (entry) {
                                                IosTab.ETS -> Icons.Outlined.School
                                                IosTab.MAIL -> Icons.Outlined.Mail
                                                IosTab.SETTINGS -> Icons.Outlined.Settings
                                            },
                                            contentDescription = null,
                                        )
                                    },
                                    label = { Text(label) },
                                )
                            }
                        }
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
}

object IosPlatform {
    fun install() {
        PlatformScreens.oauthWebView = { authorizeUrl, redirectPrefix, onCode, onError, onCancel ->
            IosOAuthWebView(authorizeUrl, redirectPrefix, onCode, onError, onCancel)
        }
        PlatformScreens.inAppBrowser = { url, onBack, visible -> IosInAppBrowser(url, onBack, visible) }
        PlatformScreens.refundsList = { onOpen -> IosRefundsList(onOpen) }

        MailPlatform.htmlBody = { html, images, onLinkClick, _ -> IosHtmlView(html, images, onLinkClick) }
        MailPlatform.quotedMessage = { html, text, images, modifier ->
            if (html != null) IosHtmlView(html, images, onLinkClick = {}, modifier = modifier)
            else Text(text, style = MaterialTheme.typography.bodyMedium, modifier = modifier)
        }
        MailPlatform.attachmentPreview = { filename, mimeType, bytes, onBack -> IosAttachmentPreview(filename, mimeType, bytes, onBack) }
        MailPlatform.openWithSystemViewer = { context, filename, mimeType, bytes ->
            app.etsprivate.ui.platform.shareFile(context, filename, mimeType, bytes)
        }
        MailPlatform.openLink = { context, url, openHere ->
            if (url.startsWith("http")) openHere(url) else openUrl(context, url)
        }
        MailPlatform.filePicker = { onPicked -> rememberDocumentPicker(onPicked) }

        installNotifiers()
        installNotificationRouter()
        IosDemo.install(IosContext)
        ScreenshotFlags.apply()

        PlatformSettings.versionName =
            (NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String).orEmpty()
        PlatformSettings.background = IosBackgroundChecks
        PlatformSettings.recreate = { generation++ }
        PlatformSettings.refreshWidgets = { app.etsprivate.widget.WidgetSnapshot.write(it) }
    }

    fun installNotifiers() {
        GradesSync.notifier = IosGradesNotifier
        app.etsprivate.mail.MailCheck.notifier = { _, fresh ->
            val newest = fresh.maxByOrNull { it.date }
            val content = UNMutableNotificationContent().apply {
                setTitle(if (fresh.size == 1) newest?.from.orEmpty() else app.etsprivate.platform.formatString(
                    app.etsprivate.res.Plurals.mail_notification_new(fresh.size), fresh.size,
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
            setTitle(app.etsprivate.res.Plurals.ets_notification_new_grades(courseAcronyms.size).let {
                app.etsprivate.platform.formatString(it, courseAcronyms.size)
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
    override fun lastMail(context: PlatformContext) = app.etsprivate.mail.MailCheck.lastSync(context)
    override fun lastEts(context: PlatformContext) = GradesSync.lastSync(context)

    @Composable
    override fun OnResume(onResume: () -> Unit) {
        androidx.compose.runtime.LaunchedEffect(Unit) { onResume() }
    }
}

object ScreenshotFlags {
    private val defaults get() = platform.Foundation.NSUserDefaults.standardUserDefaults
    val tab: String? get() = defaults.stringForKey("etsplusTab")
    val page: String? get() = defaults.stringForKey("etsplusPage")
    val taking: Boolean get() = defaults.boolForKey("etsplusDemo")

    fun apply() {
        if (defaults.boolForKey("etsplusDemo") && app.etsprivate.demo.DemoState.answers == null) {
            app.etsprivate.demo.DemoState.start?.invoke(IosContext)
        }
        page?.let { app.etsprivate.cache.MemoryCache.put(app.etsprivate.PAGE_ETS, it) }
    }
}
