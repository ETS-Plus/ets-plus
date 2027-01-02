package app.etsprivate.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import app.etsprivate.res.R
import app.etsprivate.res.stringResource
import app.etsprivate.ui.platform.openUrl
import app.etsprivate.ui.platform.platformContext
import app.etsprivate.ui.theme.Spacing

@Composable
fun BrowserBar(
    canGoBack: Boolean,
    canGoForward: Boolean,
    url: String,
    onBack: () -> Unit,
    onForward: () -> Unit,
) {
    val context = platformContext()
    val clipboard = LocalClipboardManager.current
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.half),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { clipboard.setText(AnnotatedString(url)) }) {
            Icon(Icons.Outlined.ContentCopy, contentDescription = stringResource(R.string.action_copy_link))
        }
        IconButton(onClick = { openUrl(context, url) }) {
            Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = stringResource(R.string.action_open_in_browser))
        }
        Spacer(modifier = Modifier.weight(1f))
        IconButton(onClick = onBack, enabled = canGoBack) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.action_previous))
        }
        IconButton(onClick = onForward, enabled = canGoForward) {
            Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = stringResource(R.string.action_next))
        }
    }
}
