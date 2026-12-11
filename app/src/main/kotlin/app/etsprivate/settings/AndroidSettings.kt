package app.etsprivate.settings

import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.graphics.asImageBitmap

import app.etsprivate.ui.pointedAt
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Tune
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.etsprivate.NavDestination
import app.etsprivate.R
import app.etsprivate.auth.TokenStore
import app.etsprivate.cache.MemoryCache
import app.etsprivate.cache.loadCached
import app.etsprivate.mail.MailFolderInfo
import app.etsprivate.mail.MailFolderRole
import app.etsprivate.mail.OutlookImap
import app.etsprivate.mail.decodeFolderInfos
import app.etsprivate.mail.defaultFolderOrder
import app.etsprivate.mail.encodeFolderInfos
import app.etsprivate.mail.folderIcon
import app.etsprivate.mail.folderLabel
import app.etsprivate.plugin.EtsPlugin
import app.etsprivate.plugin.Plugins
import app.etsprivate.ui.AppBottomSheet
import app.etsprivate.ui.ConfirmDialog
import app.etsprivate.ui.AppFeedback
import app.etsprivate.ui.ExpressivePage
import app.etsprivate.ui.FullScreenLoading
import app.etsprivate.ui.GroupHeader
import app.etsprivate.ui.IconColors
import app.etsprivate.ui.SettingsGroup
import app.etsprivate.ui.SettingsItem
import app.etsprivate.ui.Trailing
import app.etsprivate.ui.groupColor
import app.etsprivate.ui.rememberDelayedLoading
import app.etsprivate.update.AppUpdate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.etsprivate.ui.platform.BackgroundChecks
import app.etsprivate.ui.platform.ModuleSettingsPage
import app.etsprivate.ui.platform.PlatformSettings
import app.etsprivate.ui.platform.PlatformSettingsPage
import app.etsprivate.ui.platform.TransportSettings

fun installAndroidSettings(activity: android.app.Activity) {
    PlatformSettings.transport = object : TransportSettings {
        override val pages = app.etsprivate.transit.TransportSettingsCategory.entries.map { sub ->
            PlatformSettingsPage(
                id = sub.name,
                title = { app.etsprivate.transit.pluginString(sub.labelRes) },
                words = when (sub) {
                    app.etsprivate.transit.TransportSettingsCategory.NAVIGATION -> "trajet itinéraire suivre bus métro stm exo rtl trip route follow"
                    app.etsprivate.transit.TransportSettingsCategory.MAP -> "carte plan apparence map appearance"
                    app.etsprivate.transit.TransportSettingsCategory.STATS -> "ponctualité retards statistiques trajets punctuality delays stats rides"
                },
            )
        }

        @Composable
        override fun Root(onOpen: (String) -> Unit) = app.etsprivate.transit.TransportSettingsRoot(onOpen = { onOpen(it.name) })

        @Composable
        override fun Page(id: String) = app.etsprivate.transit.TransportSettingsSub(app.etsprivate.transit.TransportSettingsCategory.valueOf(id))
    }
    if (!app.etsprivate.BuildConfig.STORE_BUILD) {
        PlatformSettings.modules = { app.etsprivate.plugin.ModuleSettings() }
        PlatformSettings.update = { app.etsprivate.update.UpdateSettings() }
    }
    PlatformSettings.modulesBadge = { Plugins.hasUnseenUpdate(it) }
    PlatformSettings.updateBadge = { AppUpdate.badge }
    PlatformSettings.modulePages = {
        Plugins.settingsPages().filterNot { it.first.id == app.etsprivate.transit.TransportModule.id }.map { (module, page) ->
            ModuleSettingsPage(module.id, page.name(activity), page.icon, page.content)
        }
    }
    PlatformSettings.navigation = { scroll -> NavigationSettings({ app.etsprivate.plugin.AppShell.onDestinationsChange(it) }, scroll) }
    PlatformSettings.background = object : BackgroundChecks {
        override fun allowed(context: android.content.Context) =
            context.getSystemService(android.os.PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true
        override fun requestAllowed(context: android.content.Context) = requestUnrestricted(context)
        override fun scheduleMail(context: android.content.Context) = app.etsprivate.mail.MailSync.schedule(context)
        override fun scheduleEts(context: android.content.Context) = app.etsprivate.mail.MailSync.scheduleEts(context)
        override fun lastMail(context: android.content.Context) = app.etsprivate.mail.MailSync.lastSync(context)
        override fun lastEts(context: android.content.Context) = app.etsprivate.ets.GradesSync.lastSync(context)

        @Composable
        override fun OnResume(onResume: () -> Unit) {
            val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
            val latest = androidx.compose.runtime.rememberUpdatedState(onResume)
            DisposableEffect(lifecycleOwner) {
                val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                    if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) latest.value()
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }
        }
    }
    PlatformSettings.moduleCredits = {
        Plugins.modules().flatMap { runCatching { it.credits() }.getOrDefault(emptyList()) }
            .map { app.etsprivate.ui.platform.ExtraCredit(it.name, it.note, it.licence, it.url, it.section.name) }
    }
    PlatformSettings.versionName = app.etsprivate.BuildConfig.VERSION_NAME
    PlatformSettings.appIcon = { context ->
        runCatching {
            context.packageManager.getApplicationIcon(context.packageName).toBitmap().asImageBitmap()
        }.getOrNull()
    }
    PlatformSettings.refreshWidgets = { app.etsprivate.widget.Widgets.refresh(it.applicationContext) }
    PlatformSettings.recreate = { (it as? android.app.Activity)?.recreate() ?: activity.recreate() }
}

@Composable
internal fun NavigationSettings(onChange: (List<EtsPlugin>) -> Unit, pageScroll: ScrollState) {
    val context = LocalContext.current
    var rememberPages by remember { mutableStateOf(Settings.getRememberPages(context)) }
    var rememberMail by remember { mutableStateOf(Settings.getRememberMail(context)) }

    var startId by remember { mutableStateOf(Settings.getStartDestination(context)) }
    var chosen by remember { mutableStateOf(Plugins.chosen(context)) }

    fun persist(next: List<EtsPlugin>) {
        chosen = next
        Settings.setNavDestinations(context, next.map { it.id })
        onChange(next)
    }

    val rest = Plugins.all().filterNot { it in chosen }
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
            title = destination.name(context),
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
                        enabled = destination.id != NavDestination.SETTINGS.id && chosen.size > 2,
                    ) {
                        Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.action_remove))
                    }
                }
            },
            modifier = Modifier.requiredHeight(56.dp),
        )
    }
    app.etsprivate.ui.GroupFooter(stringResource(R.string.settings_hold_to_move))
    Box(modifier = Modifier.padding(bottom = 12.dp))

    if (rest.isNotEmpty()) {
        SettingsGroup(
            header = stringResource(R.string.settings_navigation_other),
            footer = if (full) stringResource(R.string.settings_navigation_full, NavDestination.MAX) else null,
        ) {
            rest.forEach { destination ->
                row {
                    SettingsItem(
                        it, title = destination.name(context), icon = destination.icon, enabled = !full,
                        trailing = Trailing.Custom {
                            Icon(Icons.Outlined.Add, contentDescription = null, tint = if (full) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary)
                        },
                        onClick = {
                            val last = chosen.lastOrNull()
                            persist(if (last?.id == NavDestination.SETTINGS.id) chosen.dropLast(1) + destination + last else chosen + destination)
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

private fun requestUnrestricted(context: android.content.Context) {
    runCatching {
        context.startActivity(
            if (app.etsprivate.BuildConfig.STORE_BUILD) {
                android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            } else {
                android.content.Intent(
                    android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    android.net.Uri.parse("package:${context.packageName}"),
                )
            },
        )
    }
}
