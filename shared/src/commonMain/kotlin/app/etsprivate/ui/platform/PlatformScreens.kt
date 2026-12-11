package app.etsprivate.ui.platform

import androidx.compose.runtime.Composable

object PlatformScreens {
    var inAppBrowser: (@Composable (url: String, onBack: () -> Unit, visible: Boolean) -> Unit)? = null

    var oauthWebView: (@Composable (
        authorizeUrl: String,
        redirectPrefix: String,
        onCode: (String) -> Unit,
        onError: (String) -> Unit,
        onCancel: () -> Unit,
    ) -> Unit)? = null

    var stmProof: (@Composable (onBack: () -> Unit, onOpenInBrowser: () -> Unit) -> Unit)? = null

    var refundsList: (@Composable (onOpen: (url: String) -> Unit) -> Unit)? = null
}

object Shell {
    var openDestination: (String) -> Boolean = { false }
}
