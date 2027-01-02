package app.etsprivate.ui.platform

import androidx.compose.runtime.Composable
import app.etsprivate.auth.OAuthWebView
import app.etsprivate.ets.HiddenPage
import app.etsprivate.platform.PlatformContext
import app.etsprivate.transport.TransportScreen
import app.etsprivate.ui.InAppBrowser

object PlatformScreens {
    var inAppBrowser: (@Composable (url: String, onBack: () -> Unit, visible: Boolean) -> Unit)? = null

    var oauthWebView: (@Composable (
        authorizeUrl: String,
        redirectPrefix: String,
        onCode: (String) -> Unit,
        onError: (String) -> Unit,
        onCancel: () -> Unit,
    ) -> Unit)? = null

    var stmDocument: suspend (PlatformContext) -> ByteArray? = { null }

    var pdf: @Composable (ByteArray) -> Unit = {}

    var transit: @Composable (visible: Boolean) -> Unit = { TransportScreen(visible = it) }

    var hasConnection: (PlatformContext) -> Boolean = { true }

    var hiddenPage: ((PlatformContext) -> HiddenPage)? = null
}

object Shell {
    var openDestination: (String) -> Boolean = { false }
}
