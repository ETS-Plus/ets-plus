package app.etsprivate.auth

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import app.etsprivate.demo.DemoState
import app.etsprivate.platform.PlatformContext as Context
import app.etsprivate.platform.SecureStore

object TokenStore {
    var revision by mutableIntStateOf(0)
        private set

    fun load(context: Context, account: String): TokenSet? {
        DemoState.answers?.let { return TokenSet("demo", "demo", null, it.email) }
        val accessToken = SecureStore.get(context, "$account.access") ?: return null
        return TokenSet(
            accessToken = accessToken,
            refreshToken = SecureStore.get(context, "$account.refresh"),
            idToken = null,
            email = SecureStore.get(context, "$account.email"),
        )
    }

    fun save(context: Context, account: String, tokens: TokenSet) {
        SecureStore.put(context, "$account.access", tokens.accessToken)
        tokens.refreshToken?.let { SecureStore.put(context, "$account.refresh", it) }
        tokens.email?.let { SecureStore.put(context, "$account.email", it) }
        revision++
    }

    fun changed() {
        revision++
    }

    fun clear(context: Context, account: String) {
        DemoState.stop?.invoke(context)
        SecureStore.remove(context, "$account.access")
        SecureStore.remove(context, "$account.refresh")
        SecureStore.remove(context, "$account.email")
        revision++
    }
}
