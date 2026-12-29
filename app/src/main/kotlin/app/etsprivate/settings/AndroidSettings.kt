package app.etsprivate.settings

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.etsprivate.AppShell
import app.etsprivate.BuildConfig
import app.etsprivate.NavDestination
import app.etsprivate.ets.GradesSync
import app.etsprivate.mail.MailSync
import app.etsprivate.res.R
import app.etsprivate.res.stringResource
import app.etsprivate.transit.TransportSettingsCategory
import app.etsprivate.transit.TransportSettingsRoot
import app.etsprivate.transit.TransportSettingsSub
import app.etsprivate.ui.GroupFooter
import app.etsprivate.ui.GroupHeader
import app.etsprivate.ui.SettingsGroup
import app.etsprivate.ui.SettingsItem
import app.etsprivate.ui.Trailing
import app.etsprivate.ui.platform.BackgroundChecks
import app.etsprivate.ui.platform.PlatformSettings
import app.etsprivate.ui.platform.PlatformSettingsPage
import app.etsprivate.ui.platform.TransportSettings
import app.etsprivate.ui.theme.Spacing
import app.etsprivate.update.AppUpdate
import app.etsprivate.update.UpdateSettings
import app.etsprivate.widget.Widgets
import java.io.File

fun installAndroidSettings(activity: Activity) {
    PlatformSettings.transport = object : TransportSettings {
        override val pages = TransportSettingsCategory.entries.map { sub ->
            PlatformSettingsPage(
                id = sub.name,
                title = { stringResource(sub.label) },
                words = when (sub) {
                    TransportSettingsCategory.NAVIGATION -> "trajet itinéraire suivre bus métro stm exo rtl trip route follow"
                    TransportSettingsCategory.MAP -> "carte plan apparence map appearance"
                    TransportSettingsCategory.STATS -> "ponctualité retards statistiques trajets punctuality delays stats rides"
                },
            )
        }

        @Composable
        override fun Root(onOpen: (String) -> Unit) = TransportSettingsRoot(onOpen = { onOpen(it.name) })

        @Composable
        override fun Page(id: String) = TransportSettingsSub(TransportSettingsCategory.valueOf(id))
    }
    if (!BuildConfig.STORE_BUILD) {
        PlatformSettings.update = { UpdateSettings() }
    }
    PlatformSettings.updateBadge = { AppUpdate.badge }
    PlatformSettings.navigation = { scroll -> NavigationSettings({ AppShell.onDestinationsChange(it) }, scroll) }
    PlatformSettings.background = object : BackgroundChecks {
        override fun allowed(context: Context) =
            context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true
        override fun requestAllowed(context: Context) = requestUnrestricted(context)
        override fun scheduleMail(context: Context) = MailSync.schedule(context)
        override fun scheduleEts(context: Context) = MailSync.scheduleEts(context)
        override fun lastMail(context: Context) = MailSync.lastSync(context)
        override fun lastEts(context: Context) = GradesSync.lastSync(context)

        @Composable
        override fun OnResume(onResume: () -> Unit) {
            val lifecycleOwner = LocalLifecycleOwner.current
            val latest = rememberUpdatedState(onResume)
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) latest.value()
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }
        }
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

@Composable
internal fun NavigationSettings(onChange: (List<NavDestination>) -> Unit, pageScroll: ScrollState) {
    val context = LocalContext.current
    var rememberPages by remember { mutableStateOf(Settings.getRememberPages(context)) }
    var rememberMail by remember { mutableStateOf(Settings.getRememberMail(context)) }

    var startId by remember { mutableStateOf(Settings.getStartDestination(context)) }
    var chosen by remember { mutableStateOf(NavDestination.chosen(context)) }

    fun persist(next: List<NavDestination>) {
        chosen = next
        Settings.setNavDestinations(context, next.map { it.id })
        onChange(next)
    }

    val rest = NavDestination.entries.filterNot { it in chosen }
    val full = chosen.size >= NavDestination.MAX

    GroupHeader(stringResource(R.string.settings_navigation_shown))
    ReorderableColumn(
        items = chosen,
        key = { it.id },
        rowHeight = 56.dp,
        onOrder = ::persist,
        scroll = pageScroll,
    ) { destination ->
        val starts = destination.id == (startId ?: chosen.firstOrNull()?.id)
        SettingsItem(
            shape = RectangleShape,
            title = stringResource(destination.label),
            icon = destination.icon,
            trailing = Trailing.Custom {
                Row {
                    IconButton(onClick = { startId = destination.id; Settings.setStartDestination(context, destination.id) }) {
                        Icon(
                            if (starts) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = stringResource(R.string.settings_navigation_starts_here),
                            tint = if (starts) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = {
                            persist(chosen - destination)

                            if (startId == destination.id) {
                                startId = null
                                Settings.setStartDestination(context, "")
                            }
                        },
                        enabled = destination != NavDestination.SETTINGS && chosen.size > 2,
                    ) {
                        Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.action_remove))
                    }
                }
            },
            modifier = Modifier.requiredHeight(56.dp),
        )
    }
    GroupFooter(stringResource(R.string.settings_hold_to_move))
    Box(modifier = Modifier.padding(bottom = Spacing.default))

    if (rest.isNotEmpty()) {
        SettingsGroup(
            header = stringResource(R.string.settings_navigation_other),
            footer = if (full) stringResource(R.string.settings_navigation_full, NavDestination.MAX) else null,
        ) {
            rest.forEach { destination ->
                row {
                    SettingsItem(
                        it, title = stringResource(destination.label), icon = destination.icon, enabled = !full,
                        trailing = Trailing.Custom {
                            Icon(Icons.Outlined.Add, contentDescription = null, tint = if (full) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary)
                        },
                        onClick = {
                            val last = chosen.lastOrNull()
                            persist(if (last == NavDestination.SETTINGS) chosen.dropLast(1) + destination + last else chosen + destination)
                        },
                    )
                }
            }
        }
    }

    SettingsGroup(header = stringResource(R.string.settings_navigation_returning)) {
        row {
            SettingsItem(
                it, title = stringResource(R.string.settings_remember_pages),
                trailing = Trailing.Toggle(rememberPages) { on -> rememberPages = on; Settings.setRememberPages(context, on) },
            )
        }

        row {
            SettingsItem(
                it, title = stringResource(R.string.settings_remember_mail), enabled = !rememberPages,
                trailing = Trailing.Toggle(rememberPages || rememberMail) { on -> rememberMail = on; Settings.setRememberMail(context, on) },
            )
        }
    }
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
