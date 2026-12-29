package app.etsprivate.update

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import app.etsprivate.res.R
import app.etsprivate.res.stringResource
import app.etsprivate.ui.AppBottomSheet
import app.etsprivate.ui.theme.Spacing
import kotlinx.coroutines.launch

@Composable
fun UpdateOffer() {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        AppUpdate.check(context)
    }
    var updateAsked by rememberSaveable { mutableStateOf(false) }
    val updateScope = rememberCoroutineScope()
    AppUpdate.pending?.let { release ->
        if (!updateAsked) {
            val progress = AppUpdate.progress

            val started = progress != null || AppUpdate.needsPermission
            AppBottomSheet(
                title = stringResource(R.string.update_available, release.version),
                onDismissRequest = {
                    updateAsked = true
                    if (!started) AppUpdate.dismiss(context)
                },
                dismissLabel = stringResource(if (started) R.string.update_hide else R.string.update_later),
            ) { close ->
                if (release.notes.isNotEmpty()) {
                    Text(release.notes, style = MaterialTheme.typography.bodyMedium)
                }

                when {
                    progress != null -> {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth().padding(top = Spacing.oneHalf),
                        )
                        Text(
                            stringResource(R.string.update_downloading, (progress * 100).toInt()),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = Spacing.half),
                        )
                    }
                    AppUpdate.needsPermission -> Text(
                        stringResource(R.string.update_needs_permission),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = Spacing.oneHalf),
                    )
                    AppUpdate.downloadFailed -> Text(
                        stringResource(R.string.update_download_failed),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = Spacing.oneHalf),
                    )
                }
                if (progress == null) {
                    Button(
                        onClick = {
                            updateScope.launch {
                                if (AppUpdate.update(context)) close { updateAsked = true }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().padding(top = Spacing.oneHalf),
                    ) {
                        Text(
                            stringResource(
                                when {
                                    AppUpdate.needsPermission -> R.string.update_install
                                    AppUpdate.downloadFailed -> R.string.action_retry
                                    else -> R.string.update_now
                                },
                            ),
                        )
                    }
                }
            }
        }
    }
}
