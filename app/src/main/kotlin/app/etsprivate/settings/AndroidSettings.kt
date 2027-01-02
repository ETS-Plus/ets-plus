package app.etsprivate.settings

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import app.etsprivate.BuildConfig
import app.etsprivate.ets.GradesSync
import app.etsprivate.mail.MailSync
import app.etsprivate.transit.AndroidTripSettings
import app.etsprivate.transit.OfflineMapSettings
import app.etsprivate.transport.TransportPlatform
import app.etsprivate.ui.platform.BackgroundChecks
import app.etsprivate.ui.platform.PlatformSettings
import app.etsprivate.update.AppUpdate
import app.etsprivate.update.UpdateSettings
import app.etsprivate.widget.Widgets
import java.io.File

fun installAndroidSettings(activity: Activity) {
    TransportPlatform.mapSettings = { OfflineMapSettings() }
    TransportPlatform.tripSettings = { AndroidTripSettings() }
    if (!BuildConfig.STORE_BUILD) {
        PlatformSettings.update = { UpdateSettings() }
    }
    PlatformSettings.updateBadge = { AppUpdate.badge }
    PlatformSettings.background = object : BackgroundChecks {
        override fun allowed(context: Context) =
            context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true
        override fun requestAllowed(context: Context) = requestUnrestricted(context)
        override fun scheduleMail(context: Context) = MailSync.schedule(context)
        override fun scheduleEts(context: Context) = MailSync.scheduleEts(context)
        override fun lastMail(context: Context) = MailSync.lastSync(context)
        override fun lastEts(context: Context) = GradesSync.lastSync(context)
    }
    PlatformSettings.versionName = BuildConfig.VERSION_NAME
    PlatformSettings.appIcon = { context ->
        runCatching {
            context.packageManager.getApplicationIcon(context.packageName).toBitmap().asImageBitmap()
        }.getOrNull()
    }
    AccountData.clearPlatform = { context, account ->
        if (account == "mail") {
            MailSync.clearNotifications(context)
            File(context.cacheDir, "attachments").deleteRecursively()
            File(context.filesDir, "image-cache").deleteRecursively()
        }

        CookieManager.getInstance().apply { removeAllCookies(null); flush() }
        WebStorage.getInstance().deleteAllData()
    }
    PlatformSettings.refreshWidgets = { Widgets.refresh(it.applicationContext) }
    PlatformSettings.recreate = { (it as? Activity)?.recreate() ?: activity.recreate() }
}

private fun requestUnrestricted(context: Context) {
    runCatching {
        context.startActivity(
            if (BuildConfig.STORE_BUILD) {
                Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            } else {
                Intent(
                    android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:${context.packageName}"),
                )
            },
        )
    }
}
