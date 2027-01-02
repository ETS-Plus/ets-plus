package app.etsprivate.transit

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontFamily
import app.etsprivate.res.R
import app.etsprivate.res.StringKey
import app.etsprivate.res.stringResource
import app.etsprivate.settings.MapTheme
import app.etsprivate.settings.Settings
import app.etsprivate.transport.TransportPlatform
import app.etsprivate.ui.ConfirmDialog
import app.etsprivate.ui.SettingsGroup
import app.etsprivate.ui.SettingsItem
import app.etsprivate.ui.Trailing
import app.etsprivate.ui.platform.platformContext

internal enum class TransportSettingsCategory(
    val label: StringKey,

    val words: String,
) {
    NAVIGATION(R.string.settings_transit_section_navigation, "trajet itinéraire suivre bus métro stm exo rtl trip route follow"),
    MAP(R.string.settings_transit_section_map, "carte plan apparence map appearance"),
    STATS(R.string.settings_transit_stats, "ponctualité retards statistiques trajets punctuality delays stats rides"),
}

@Composable
internal fun TransportSettingsRoot(onOpen: (TransportSettingsCategory) -> Unit) {
    SettingsGroup {
        TransportSettingsCategory.entries.forEach { entry ->
            row { SettingsItem(it, title = stringResource(entry.label), trailing = Trailing.Chevron, onClick = { onOpen(entry) }) }
        }
    }
}

@Composable
internal fun TransportSettingsSub(page: TransportSettingsCategory) {
    when (page) {
        TransportSettingsCategory.NAVIGATION -> NavigationDuringTripSettings()
        TransportSettingsCategory.MAP -> MapSettings()
        TransportSettingsCategory.STATS -> DelayStatsSettings()
    }
}

@Composable
private fun MapSettings() {
    val context = platformContext()
    var mode by remember { mutableStateOf(Settings.mapTheme(context)) }
    SettingsGroup(header = stringResource(R.string.settings_map_appearance)) {
        MapTheme.entries.forEach { entry ->
            row {
                SettingsItem(
                    it, title = stringResource(entry.label), trailing = Trailing.Radio(mode == entry),
                    onClick = { mode = entry; Settings.setMapTheme(context, entry) },
                )
            }
        }
    }
    TransportPlatform.mapSettings()
}

@Composable
private fun NavigationDuringTripSettings() {
    TransportPlatform.tripSettings()
    GetOffAlertSettings()
}

@Composable
private fun GetOffAlertSettings() {
    val context = platformContext()
    var bus by remember { mutableStateOf(Settings.getBusAlerts(context)) }
    var metro by remember { mutableStateOf(Settings.getMetroAlerts(context)) }
    SettingsGroup(header = stringResource(R.string.settings_transit_alerts)) {
        row { SettingsItem(it, title = stringResource(R.string.settings_transit_alert_bus), trailing = Trailing.Toggle(bus) { on -> bus = on; Settings.setBusAlerts(context, on) }) }
        row { SettingsItem(it, title = stringResource(R.string.settings_transit_alert_metro), trailing = Trailing.Toggle(metro) { on -> metro = on; Settings.setMetroAlerts(context, on) }) }
    }
}

@Composable
private fun DelayStatsSettings() {
    val context = platformContext()
    var tracking by remember { mutableStateOf(Settings.getTrackDelays(context)) }
    var reload by remember { mutableStateOf(0) }
    var confirmingClear by remember { mutableStateOf(false) }
    val late = remember(reload, tracking) { TripStats.late(context) }
    val onTime = remember(reload, tracking) { TripStats.onTime(context) }
    val counted = late + onTime > 0

    SettingsGroup(footer = stringResource(R.string.settings_transit_stats_hint)) {
        row {
            SettingsItem(
                it, title = stringResource(R.string.settings_transit_stats_track),
                trailing = Trailing.Toggle(tracking) { on -> tracking = on; Settings.setTrackDelays(context, on) },
            )
        }
    }
    SettingsGroup(footer = if (counted) null else stringResource(R.string.settings_transit_stats_empty)) {
        row { CountRow(it, stringResource(R.string.settings_transit_stats_on_time), onTime, MaterialTheme.colorScheme.onSurface) }
        row { CountRow(it, stringResource(R.string.settings_transit_stats_late), late, MaterialTheme.colorScheme.error) }
        if (counted) {
            row {
                SettingsItem(
                    it, title = stringResource(R.string.settings_transit_stats_clear),
                    trailing = Trailing.None, onClick = { confirmingClear = true },
                )
            }
        }
    }

    if (confirmingClear) {
        ConfirmDialog(
            title = stringResource(R.string.settings_transit_stats_clear_title),
            onDismissRequest = { confirmingClear = false },
            confirmLabel = stringResource(R.string.action_reset),
            onConfirm = {
                TripStats.clear(context)
                confirmingClear = false
                reload++
            },
            dismissLabel = stringResource(R.string.action_cancel),
        ) {}
    }
}

@Composable
private fun CountRow(shape: Shape, label: String, count: Int, color: Color) {
    SettingsItem(
        shape, title = label,
        trailing = Trailing.Custom {
            Text(count.toString(), style = MaterialTheme.typography.titleMedium, fontFamily = FontFamily.Monospace, color = color)
        },
    )
}
