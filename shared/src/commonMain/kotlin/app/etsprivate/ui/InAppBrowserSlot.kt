package app.etsprivate.ui

import androidx.compose.runtime.Composable
import app.etsprivate.ui.platform.PlatformScreens

@Composable
fun InAppBrowser(url: String, onBack: () -> Unit, visible: Boolean = true) {
    PlatformScreens.inAppBrowser?.invoke(url, onBack, visible)
}
