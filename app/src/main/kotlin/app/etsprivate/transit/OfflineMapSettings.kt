package app.etsprivate.transit

import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.etsprivate.res.R
import app.etsprivate.res.StringKey
import app.etsprivate.res.stringResource
import app.etsprivate.settings.Settings
import app.etsprivate.ui.ConfirmDialog
import app.etsprivate.ui.LoadingSpinner
import app.etsprivate.ui.SettingsGroup
import app.etsprivate.ui.SettingsItem
import app.etsprivate.ui.Trailing
import app.etsprivate.ui.groupColor
import app.etsprivate.ui.theme.Spacing
import kotlinx.coroutines.launch

@Composable
fun AndroidTripSettings() {
    val context = LocalContext.current
    var prepareOnWifi by remember { mutableStateOf(Settings.getPrepareTripsOnWifi(context)) }
    var onLockScreen by remember { mutableStateOf(Settings.getMapOnLockScreen(context)) }
    SettingsGroup {
        row {
            SettingsItem(
                it, title = stringResource(R.string.settings_prepare_on_wifi),
                trailing = Trailing.Toggle(prepareOnWifi) { on -> prepareOnWifi = on; Settings.setPrepareTripsOnWifi(context, on) },
            )
        }
        row {
            SettingsItem(
                it, title = stringResource(R.string.settings_map_lock_screen), summary = stringResource(R.string.settings_map_lock_screen_hint),
                trailing = Trailing.Toggle(onLockScreen) { on -> onLockScreen = on; Settings.setMapOnLockScreen(context, on) },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OfflineMapSettings() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dark = MaterialTheme.colorScheme.surface.let { (it.red * 0.299f + it.green * 0.587f + it.blue * 0.114f) < 0.5f }
    var stored by remember { mutableStateOf(0L) }
    var kept by remember { mutableStateOf(emptySet<String>()) }
    val downloading = MapDownloads.downloading
    val percent = MapDownloads.percent
    var confirmingDelete by remember { mutableStateOf<MapRegion?>(null) }
    var confirmingMobile by remember { mutableStateOf<MapRegion?>(null) }
    var refresh by remember { mutableStateOf(0) }

    var known by remember { mutableStateOf(false) }

    LaunchedEffect(refresh, downloading, MapDownloads.finished) {
        val (bytes, ids) = MapDownload.stored(context)
        stored = bytes
        kept = ids
        known = true
    }

    fun start(region: MapRegion) = MapDownloads.start(context, region, dark)

    SettingsGroup(
        header = stringResource(R.string.transit_map_offline),
        footer = if (stored > 0) stringResource(R.string.transit_map_stored, formatBytes(stored)) else stringResource(R.string.transit_map_offline_hint),
    ) {
        MapDownload.REGIONS.forEach { region ->
            row { shape ->
                RegionRow(
                    shape = shape,
                    title = stringResource(region.label),
                    detail = when {
                        downloading == region.id -> stringResource(R.string.transit_map_downloading, percent)
                        region.id in kept -> stringResource(R.string.transit_map_kept)
                        else -> null
                    },
                    busy = downloading == region.id || !known,
                    action = actionFor(context, region, region.id in kept),
                    idle = downloading == null,
                    enabled = known && downloading == null,
                    onTap = {
                        if (!actionFor(context, region, region.id in kept).enabled) return@RegionRow

                        if (!NetworkCost.free(context)) confirmingMobile = region else start(region)
                    },
                    onHold = { if (region.id in kept) confirmingDelete = region },
                )
            }
        }
    }

    confirmingMobile?.let { region ->
        ConfirmDialog(
            title = stringResource(R.string.transit_map_mobile_title),
            onDismissRequest = { confirmingMobile = null },
            confirmLabel = stringResource(R.string.transit_map_download),
            onConfirm = {
                confirmingMobile = null
                start(region)
            },
            dismissLabel = stringResource(R.string.action_cancel),
        ) {
            Text(stringResource(R.string.transit_map_mobile_message))
        }
    }

    confirmingDelete?.let { region ->
        ConfirmDialog(
            title = stringResource(region.label),
            onDismissRequest = { confirmingDelete = null },
            confirmLabel = stringResource(R.string.action_delete_forever),
            onConfirm = {
                confirmingDelete = null
                scope.launch {
                    MapDownload.delete(context, region.id)
                    Settings.setMapRegionFetched(context, region.id, 0L)
                    refresh++
                }
            },
            dismissLabel = stringResource(R.string.action_cancel),
        ) {
            Text(stringResource(R.string.transit_map_delete_confirm))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RegionRow(
    shape: Shape,
    title: String,
    detail: String?,
    busy: Boolean,
    action: RegionAction,
    idle: Boolean,
    enabled: Boolean,
    onTap: () -> Unit,
    onHold: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(groupColor)
            .combinedClickable(enabled = enabled, onLongClick = onHold, onClick = onTap)
            .heightIn(min = if (detail != null) 72.dp else 56.dp)
            .padding(horizontal = Spacing.oneHalf, vertical = Spacing.default),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            detail?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        if (busy) {
            LoadingSpinner()
        } else {
            Text(
                stringResource(action.label),
                style = MaterialTheme.typography.labelLarge,
                color = when {
                    !action.enabled -> MaterialTheme.colorScheme.onSurfaceVariant
                    idle -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.outline
                },
            )
        }
    }
}

private fun actionFor(context: Context, region: MapRegion, held: Boolean): RegionAction {
    if (!held) return RegionAction(R.string.transit_map_download, true)
    val fetched = Settings.getMapRegionFetched(context, region.id)

    if (fetched == 0L) return RegionAction(R.string.transit_map_resume, true)
    val stale = System.currentTimeMillis() - fetched > REFRESH_AFTER_MS
    return RegionAction(if (stale) R.string.transit_map_update else R.string.transit_map_up_to_date, stale)
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_000_000_000 -> "%.1f Go".format(bytes / 1_000_000_000.0)
    bytes >= 1_000_000 -> "%d Mo".format(bytes / 1_000_000)
    else -> "%d ko".format(bytes / 1_000)
}

private data class RegionAction(val label: StringKey, val enabled: Boolean)

private const val REFRESH_AFTER_MS = 30L * 24 * 60 * 60 * 1000
