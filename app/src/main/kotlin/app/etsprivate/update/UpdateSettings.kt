package app.etsprivate.update

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import app.etsprivate.res.R
import app.etsprivate.res.stringResource
import app.etsprivate.ui.PreparingOverlay
import app.etsprivate.ui.SettingsGroup
import app.etsprivate.ui.SettingsItem
import app.etsprivate.ui.groupColor
import app.etsprivate.ui.theme.Spacing
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
fun UpdateSettings() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        AppUpdate.check(context)
        AppUpdate.markSeen(context)
    }

    val release = AppUpdate.latest
    val progress = AppUpdate.progress

    var sharing by remember { mutableStateOf(false) }

    SettingsGroup(footer = release?.notes?.takeIf { it.isNotEmpty() }) {
        if (release != null) {
            row {
                SettingsItem(
                    it,
                    title = stringResource(R.string.update_available, release.version),
                    summary = if (release.bytes > 0) Formatter.formatShortFileSize(context, release.bytes) else null,
                )
            }
            if (progress != null) {
                row { shape ->
                    Column(
                        modifier = Modifier.fillMaxWidth().background(groupColor, shape).padding(Spacing.oneHalf),
                    ) {
                        Text(stringResource(R.string.update_downloading, (progress * 100).roundToInt()), style = MaterialTheme.typography.bodyLarge)
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().padding(top = Spacing.half))
                    }
                }
            } else {
                row {
                    SettingsItem(
                        it, title = stringResource(R.string.update_now), icon = Icons.Outlined.SystemUpdate,
                        onClick = { scope.launch { AppUpdate.update(context) } },
                    )
                }
            }
        } else {
            row {
                SettingsItem(
                    it,
                    title = stringResource(
                        when {
                            AppUpdate.checking -> R.string.update_checking
                            AppUpdate.failed -> R.string.update_failed
                            else -> R.string.update_up_to_date
                        },
                    ),
                    summary = stringResource(R.string.update_installed, AppUpdate.installedVersion),
                )
            }
        }
    }
    if (progress == null) {
        SettingsGroup {
            row { SettingsItem(it, title = stringResource(R.string.update_check), icon = Icons.Outlined.Refresh, onClick = { scope.launch { AppUpdate.check(context) } }) }
            row {
                SettingsItem(
                    it, title = stringResource(R.string.update_share), icon = Icons.Outlined.Share,
                    onClick = {
                        scope.launch {
                            sharing = true
                            AppUpdate.shareApp(context)
                            sharing = false
                        }
                    },
                )
            }
        }
    }

    if (sharing) PreparingOverlay(stringResource(R.string.action_preparing_share))
}
