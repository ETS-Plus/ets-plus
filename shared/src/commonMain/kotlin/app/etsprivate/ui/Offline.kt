package app.etsprivate.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.etsprivate.res.R
import app.etsprivate.res.stringResource
import app.etsprivate.ui.platform.PlatformScreens
import app.etsprivate.ui.platform.platformContext
import app.etsprivate.ui.theme.Spacing
import kotlinx.coroutines.delay

@Composable
fun rememberOffline(): Boolean {
    val context = platformContext()
    var offline by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        var missed = 0
        while (true) {
            if (PlatformScreens.hasConnection(context)) {
                missed = 0
                offline = false
            } else {
                missed++
                if (missed >= 2) offline = true
            }
            delay(1_000)
        }
    }
    return offline
}

@Composable
fun OfflineBanner(offline: Boolean, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = offline,
        enter = expandVertically(),
        exit = shrinkVertically(),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.errorContainer)
                .statusBarsPadding()
                .padding(horizontal = Spacing.oneHalf, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Outlined.WifiOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(16.dp),
            )
            Text(
                stringResource(R.string.offline_banner),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(start = Spacing.half),
            )
        }
    }
}
