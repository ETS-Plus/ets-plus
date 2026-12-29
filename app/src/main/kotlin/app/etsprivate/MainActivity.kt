package app.etsprivate

import android.app.Activity
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.zIndex
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.lifecycle.lifecycleScope
import app.etsprivate.auth.AndroidOAuthWebView
import app.etsprivate.demo.Demo
import app.etsprivate.ets.AndroidRefundsList
import app.etsprivate.ets.AndroidStmProofScreen
import app.etsprivate.ets.GradesNotifications
import app.etsprivate.ets.GradesSync
import app.etsprivate.ets.warmCourseTeachers
import app.etsprivate.mail.ComposeDraft
import app.etsprivate.mail.MailScreen
import app.etsprivate.mail.MailSync
import app.etsprivate.mail.androidReadAttachment
import app.etsprivate.mail.installAndroidMail
import app.etsprivate.res.R
import app.etsprivate.res.getString
import app.etsprivate.res.stringResource
import app.etsprivate.settings.AppThemeMode
import app.etsprivate.settings.LocaleHelper
import app.etsprivate.settings.Settings as AppSettings
import app.etsprivate.settings.installAndroidSettings
import app.etsprivate.transit.TripFollowWork
import app.etsprivate.ui.AndroidInAppBrowser
import app.etsprivate.ui.AppFeedback
import app.etsprivate.ui.Immersive
import app.etsprivate.ui.OfflineBanner
import app.etsprivate.ui.platform.PlatformScreens
import app.etsprivate.ui.platform.Shell
import app.etsprivate.ui.rememberOffline
import app.etsprivate.ui.theme.LocalSemanticColors
import app.etsprivate.update.AppUpdate
import app.etsprivate.widget.Widgets
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.etsprivate.ui.AppFrame
import app.etsprivate.ui.AppLook
import app.etsprivate.ui.BarButton
import app.etsprivate.update.UpdateOffer

data class NotificationTarget(
    val tab: String,
    val folder: String? = null,
    val uid: Long? = null,
    val courseAcronym: String? = null,

    val evaluationTitle: String? = null,

    val page: String? = null,
) {
    companion object {
        const val EXTRA_TAB = "open_tab"
        const val EXTRA_PAGE = "open_page"
        const val EXTRA_FOLDER = "open_folder"
        const val EXTRA_UID = "open_uid"
        const val EXTRA_COURSE = "open_course"
        const val EXTRA_EVALUATION = "open_evaluation"
        const val TAB_MAIL = "mail"
        const val TAB_ETS = "ets"

        fun from(intent: Intent?): NotificationTarget? {
            val tab = intent?.getStringExtra(EXTRA_TAB) ?: return null
            return NotificationTarget(
                tab = tab,
                folder = intent.getStringExtra(EXTRA_FOLDER),
                uid = intent.getLongExtra(EXTRA_UID, -1L).takeIf { it > 0 },
                courseAcronym = intent.getStringExtra(EXTRA_COURSE),
                evaluationTitle = intent.getStringExtra(EXTRA_EVALUATION),
                page = intent.getStringExtra(EXTRA_PAGE),
            )
        }
    }
}

class MainActivity : ComponentActivity() {
    private var deepLink by mutableStateOf<NotificationTarget?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        NotificationTarget.from(intent)?.let { deepLink = it }
        takeShare(intent)
    }

    private fun takeShare(intent: Intent?) {
        val action = intent?.action
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE) return
        val uris = if (action == Intent.ACTION_SEND_MULTIPLE) {
            IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        } else {
            listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
        }
        val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty()
        val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty()
        val unreadable = getString(R.string.share_target_unreadable)
        lifecycleScope.launch {
            val files = withContext(Dispatchers.IO) { uris.mapNotNull { androidReadAttachment(this@MainActivity, it) } }
            Log.i("Share", "${uris.size} shared, ${files.size} read, text=${text.length} subject=${subject.isNotBlank()}")
            if (files.size < uris.size) AppFeedback.show(unreadable)
            if (files.isEmpty() && text.isBlank() && subject.isBlank()) return@launch
            AppShell.pendingShare = ComposeDraft(subject = subject, body = text, sharedAttachments = files)
            deepLink = NotificationTarget(tab = NotificationTarget.TAB_MAIL)
        }

        intent.action = Intent.ACTION_MAIN
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)

        LocaleHelper.languageOverride(newBase)?.let { applyOverrideConfiguration(it) }
    }

    private fun askOnceForBackgroundChecks() {
        if (BuildConfig.STORE_BUILD || AppSettings.hasAskedUnrestricted(this)) return
        val power = getSystemService(PowerManager::class.java)
        if (power?.isIgnoringBatteryOptimizations(packageName) == true) return
        AppSettings.markAskedUnrestricted(this)
        runCatching {
            startActivity(
                Intent(
                    android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:$packageName"),
                ),
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        PlatformScreens.inAppBrowser = { url, onBack, visible ->
            AndroidInAppBrowser(url, onBack, visible)
        }
        PlatformScreens.stmProof = { onBack, onOpenInBrowser ->
            AndroidStmProofScreen(onBack, onOpenInBrowser)
        }
        PlatformScreens.refundsList = { onOpen ->
            AndroidRefundsList(onOpen = { onOpen(it.url) })
        }
        installAndroidSettings(this)
        installAndroidMail()
        PlatformScreens.oauthWebView = { authorizeUrl, redirectPrefix, onCode, onError, onCancel ->
            AndroidOAuthWebView(authorizeUrl, redirectPrefix, onCode, onError, onCancel)
        }

        Demo.restore(this)
        MailSync.schedule(this)
        MailSync.ensureChannel(this)
        GradesSync.notifier = GradesNotifications
        GradesNotifications.ensureChannel(this)

        TripFollowWork.ensureChannels(this)

        listOf("plugins", "plugin-lib", "rides").forEach { File(filesDir, it).deleteRecursively() }

        getExternalFilesDir(null)?.let { File(it, "rides").deleteRecursively() }
        getSystemService(NotificationManager::class.java)?.deleteNotificationChannel("ride-log")

        lifecycleScope.launch { warmCourseTeachers(this@MainActivity) }

        lifecycleScope.launch { Widgets.refresh(this@MainActivity) }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),
                REQUEST_NOTIFICATIONS,
            )
        }
        askOnceForBackgroundChecks()

        if (savedInstanceState == null) {
            deepLink = NotificationTarget.from(intent)
            takeShare(intent)
        }
        enableEdgeToEdge()
        setContent {
            var themeMode by remember { mutableStateOf(AppSettings.getTheme(this)) }
            AppLook(themeMode) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val offline = rememberOffline()
                    Column(modifier = Modifier.fillMaxSize()) {
                        OfflineBanner(offline)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .then(if (offline) Modifier.consumeWindowInsets(WindowInsets.statusBars) else Modifier),
                        ) {
                            MainScaffold(
                                deepLink = deepLink,
                                onDeepLinkConsumed = { deepLink = null },
                                themeMode = themeMode,
                                onThemeChange = {
                                    themeMode = it
                                    AppSettings.setTheme(this@MainActivity, it)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MainScaffold(
    deepLink: NotificationTarget?,
    onDeepLinkConsumed: () -> Unit,
    themeMode: AppThemeMode,
    onThemeChange: (AppThemeMode) -> Unit,
) {
    val context = LocalContext.current

    var destinations by remember { mutableStateOf(NavDestination.chosen(context)) }

    var selectedId by rememberSaveable {
        val start = AppSettings.getStartDestination(context)
        mutableStateOf(destinations.firstOrNull { it.id == start }?.id ?: destinations.first().id)
    }
    val selected = destinations.firstOrNull { it.id == selectedId } ?: destinations.first()

    remember { selected.open() }

    val resetKeys = remember { mutableStateMapOf<Tab, Int>() }

    val showingOn = remember { mutableStateMapOf<Tab, NavDestination>() }
    showingOn[selected.tab] = selected

    LaunchedEffect(deepLink) {
        val target = deepLink ?: return@LaunchedEffect

        target.page?.let { id ->
            if (!Shell.openDestination(id)) {
                NavDestination.byId(id)?.let { wanted ->
                    wanted.open()
                    destinations.firstOrNull { it.tab == wanted.tab }?.let { button ->
                        selectedId = button.id
                        showingOn[button.tab] = button
                        resetKeys[button.tab] = (resetKeys[button.tab] ?: 0) + 1
                    }
                }
            }
            onDeepLinkConsumed()
            return@LaunchedEffect
        }
        val tab = when (target.tab) {
            NotificationTarget.TAB_MAIL -> Tab.MAIL
            else -> Tab.ETS
        }

        (destinations.firstOrNull { it.tab == tab } ?: NavDestination.entries.first { it.tab == tab }).let {
            selectedId = it.id
            showingOn[it.tab] = it
        }
        when (target.tab) {
            NotificationTarget.TAB_MAIL -> if (target.uid != null) AppShell.pendingMail = target
            else -> {
                AppShell.pendingCourse = target.courseAcronym
                AppShell.pendingEvaluation = target.evaluationTitle
            }
        }
        onDeepLinkConsumed()
    }

    UpdateOffer()

    var leaving by remember { mutableStateOf(false) }
    val leaveMessage = stringResource(R.string.action_back_again_to_leave)
    LaunchedEffect(leaving) {
        if (leaving) {
            delay(2000)
            leaving = false
        }
    }
    BackHandler {
        if (leaving) {
            (context as? Activity)?.finish()
        } else {
            leaving = true
            AppFeedback.show(leaveMessage)
        }
    }

    AppShell.theme = themeMode
    AppShell.onThemeChange = onThemeChange
    AppShell.onDestinationsChange = { destinations = it }
    Shell.openDestination = { id ->
        val target = destinations.firstOrNull { it.id == id }
        if (target == null) {
            false
        } else {
            target.open()
            selectedId = target.id
            showingOn[target.tab] = target
            resetKeys[target.tab] = (resetKeys[target.tab] ?: 0) + 1
            true
        }
    }

    var lastTap by remember { mutableStateOf("" to 0L) }

    var switchingSince by remember { mutableStateOf(0L) }
    LaunchedEffect(switchingSince) {
        if (switchingSince == 0L) return@LaunchedEffect
        withFrameNanos { }
        withFrameNanos { }
        switchingSince = 0L
    }
    fun tap(destination: NavDestination) {
        val tappedAt = SystemClock.uptimeMillis()
        if (switchingSince != 0L || tappedAt - lastTap.second < TAP_GAP_MS) return
        if (destination.id == lastTap.first && tappedAt - lastTap.second < TAP_SETTLE_MS) return
        lastTap = destination.id to tappedAt
        switchingSince = tappedAt

        val alreadyHere = selectedId == destination.id

        val sameScreen = !alreadyHere && selected.tab == destination.tab

        val remembers = AppSettings.getRememberPages(context) ||
            (destination.tab == Tab.MAIL && AppSettings.getRememberMail(context))

        val forget = !remembers && !destination.atStart()
        if (alreadyHere || sameScreen || forget) destination.reset()
        val moved = !alreadyHere && destination.open()
        if (alreadyHere || sameScreen || forget || moved) {
            resetKeys[destination.tab] = (resetKeys[destination.tab] ?: 0) + 1
        }
        selectedId = destination.id
        showingOn[destination.tab] = destination
    }
    AppFrame(
        destinations.map { destination ->
            BarButton(
                label = stringResource(destination.label),
                icon = destination.icon,
                selected = selectedId == destination.id,

                notice = destination.tab == Tab.SETTINGS && AppUpdate.badge,
            ) { tap(destination) }
        },
    ) { padding ->
        val visited = remember { mutableStateListOf<Tab>() }
        if (selected.tab !in visited) visited.add(selected.tab)

        Surface(modifier = Modifier.fillMaxSize()) {
            val immersive = Immersive.hideBottomBar
            Box(
                modifier = Modifier.fillMaxSize().padding(
                    if (immersive) PaddingValues(top = padding.calculateTopPadding()) else padding,
                ),
            ) {
                visited.forEach { tab ->
                    val page = showingOn[tab] ?: return@forEach
                    val showing = tab == selected.tab

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(if (showing) 1f else 0f)

                            .then(if (showing) Modifier else Modifier.clipToBounds())
                            .background(MaterialTheme.colorScheme.surface),
                    ) {
                        val scheme = MaterialTheme.colorScheme
                        val semantic = LocalSemanticColors.current
                        val kept = remember(tab) { mutableStateOf(scheme to semantic) }
                        SideEffect { if (showing) kept.value = scheme to semantic }
                        val (tabScheme, tabSemantic) = if (showing) scheme to semantic else kept.value
                        MaterialTheme(colorScheme = tabScheme, typography = MaterialTheme.typography) {
                            CompositionLocalProvider(LocalSemanticColors provides tabSemantic) {
                                key(tab, resetKeys[tab] ?: 0) {
                                    page.Content(showing)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val REQUEST_NOTIFICATIONS = 9001
private const val TAP_SETTLE_MS = 600L
private const val TAP_GAP_MS = 250L
