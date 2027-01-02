package app.etsprivate.auth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import app.etsprivate.res.R
import app.etsprivate.res.stringResource
import app.etsprivate.ui.SignInPrompt
import app.etsprivate.ui.platform.platformContext
import kotlinx.coroutines.launch

@Composable
fun MicrosoftSignIn(
    account: String,
    config: OAuthConfig,
    message: String,

    failedMessage: String,
    status: String?,
    onStatus: (String?) -> Unit,
    onSignedIn: (TokenSet) -> Unit,
) {
    val context = platformContext()
    val scope = rememberCoroutineScope()
    var signingIn by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }

    var verifier by remember { mutableStateOf("") }
    if (signingIn) {
        OAuthWebView(
            authorizeUrl = remember(verifier) { MicrosoftOAuth.authorizeUrl(config, verifier) },
            redirectPrefix = config.redirectPrefix,
            onCode = { code ->
                signingIn = false
                loading = true
                scope.launch {
                    try {
                        val result = MicrosoftOAuth.exchangeCode(config, code, verifier)
                        TokenStore.save(context, account, result)
                        onSignedIn(result)
                    } catch (e: Exception) {
                        onStatus(failedMessage)
                    } finally {
                        loading = false
                    }
                }
            },
            onError = { error ->
                signingIn = false
                onStatus(error)
            },
            onCancel = { signingIn = false },
        )
        return
    }
    SignInPrompt(
        message = message,
        buttonLabel = stringResource(R.string.sign_in),
        onSignIn = {
            onStatus(null)
            verifier = MicrosoftOAuth.newCodeVerifier()
            signingIn = true
        },
        status = status,
        loading = loading,
    )
}
