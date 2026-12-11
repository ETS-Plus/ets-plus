package app.etsprivate.auth

import androidx.compose.runtime.Composable
import app.etsprivate.ui.platform.PlatformScreens

@Composable
fun OAuthWebView(
    authorizeUrl: String,
    redirectPrefix: String,
    onCode: (String) -> Unit,
    onError: (String) -> Unit,
    onCancel: () -> Unit,
) {
    PlatformScreens.oauthWebView?.invoke(authorizeUrl, redirectPrefix, onCode, onError, onCancel)
}
