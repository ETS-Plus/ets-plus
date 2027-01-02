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
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.lifecycle.lifecycleScope
import app.etsprivate.auth.AndroidOAuthWebView
import app.etsprivate.demo.Demo
import app.etsprivate.ets.AndroidHiddenPage
import app.etsprivate.ets.GradesNotifications
import app.etsprivate.ets.GradesSync
import app.etsprivate.ets.androidStmDocument
import app.etsprivate.ets.warmCourseTeachers
import app.etsprivate.mail.ComposeDraft
import app.etsprivate.mail.MailSync
import app.etsprivate.mail.androidReadAttachment
import app.etsprivate.mail.installAndroidMail
import app.etsprivate.res.R
import app.etsprivate.res.getString
import app.etsprivate.res.stringResource
import app.etsprivate.settings.LocaleHelper
import app.etsprivate.settings.Settings as AppSettings
import app.etsprivate.settings.installAndroidSettings
import app.etsprivate.transit.AndroidTripHost
import app.etsprivate.transit.TransitScreen
import app.etsprivate.ui.AndroidInAppBrowser
import app.etsprivate.ui.AppFeedback
import app.etsprivate.ui.AppLook
import app.etsprivate.ui.PdfView
import app.etsprivate.ui.hasConnection
import app.etsprivate.ui.platform.PlatformScreens
import app.etsprivate.update.UpdateOffer
import app.etsprivate.widget.Widgets
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun targetOf(intent: Intent?): NotificationTarget? {
    val tab = intent?.getStringExtra(NotificationTarget.EXTRA_TAB) ?: return null
    return NotificationTarget(
        tab = tab,
        folder = intent.getStringExtra(NotificationTarget.EXTRA_FOLDER),
        uid = intent.getLongExtra(NotificationTarget.EXTRA_UID, -1L).takeIf { it > 0 },
        courseAcronym = intent.getStringExtra(NotificationTarget.EXTRA_COURSE),
        evaluationTitle = intent.getStringExtra(NotificationTarget.EXTRA_EVALUATION),
        page = intent.getStringExtra(NotificationTarget.EXTRA_PAGE),
    )
}

class MainActivity : ComponentActivity() {
    private var deepLink by mutableStateOf<NotificationTarget?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        targetOf(intent)?.let { deepLink = it }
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
        PlatformScreens.stmDocument = { androidStmDocument(it) }
        PlatformScreens.pdf = { PdfView(it) }
        PlatformScreens.hiddenPage = { AndroidHiddenPage(it) }
        PlatformScreens.transit = { TransitScreen(visible = it) }
        PlatformScreens.hasConnection = ::hasConnection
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

        AndroidTripHost.ensureChannels(this)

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
            deepLink = targetOf(intent)
            takeShare(intent)
        }
        enableEdgeToEdge()
        setContent {
            var themeMode by remember { mutableStateOf(AppSettings.getTheme(this)) }
            AppLook(themeMode) {
                AppWindow(
                    deepLink = deepLink,
                    onDeepLinkConsumed = { deepLink = null },
                    themeMode = themeMode,
                    onThemeChange = {
                        themeMode = it
                        AppSettings.setTheme(this@MainActivity, it)
                    },
                ) { AroundTheApp() }
            }
        }
    }
}

@Composable
private fun AroundTheApp() {
    val context = LocalContext.current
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
}

private const val REQUEST_NOTIFICATIONS = 9001
