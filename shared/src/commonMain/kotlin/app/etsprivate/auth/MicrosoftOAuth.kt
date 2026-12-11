package app.etsprivate.auth

import app.etsprivate.json.JSONObject
import app.etsprivate.platform.httpClient
import app.etsprivate.platform.secureRandomBytes
import app.etsprivate.platform.sha256
import io.ktor.client.request.forms.submitForm
import io.ktor.client.statement.bodyAsText
import io.ktor.http.Parameters
import io.ktor.http.encodeURLParameter
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

data class TokenSet(
    val accessToken: String,
    val refreshToken: String?,
    val idToken: String?,
    val email: String?,
)

data class OAuthConfig(
    val clientId: String,
    val redirectUri: String,
    val redirectPrefix: String,
    val tenant: String,
    val scopes: List<String>,
)

class OAuthException(message: String, val error: String? = null) : Exception(message) {
    val requiresReauth: Boolean get() = error == "invalid_grant"
}

object MicrosoftOAuth {
    val MAIL = OAuthConfig(
        clientId = "e6f8716e-299d-4ed9-bbf3-453f192f44e5",
        redirectUri = "msauth://net.thunderbird.android/S9nqeF27sTJcEfaInpC+DHzHuCY=",
        redirectPrefix = "msauth://net.thunderbird.android",
        tenant = "common",
        scopes = listOf(
            "openid", "profile", "email", "offline_access",
            "https://outlook.office.com/IMAP.AccessAsUser.All",
            "https://outlook.office.com/SMTP.Send",
        ),
    )

    val ETS = OAuthConfig(
        clientId = "d4e3e5f6-4be1-4d08-a16f-a94949791431",
        redirectUri = "msauth://ca.etsmtl.applets.etsmobile/pSxfUKGVg0pBh+aW9lzfW1VGvyQ=",
        redirectPrefix = "msauth://ca.etsmtl.applets.etsmobile",
        tenant = "70aae3b7-9f3b-484d-8f95-49e8fbb783c0",
        scopes = listOf("openid", "profile", "offline_access", "api://etsmobileapi/access_as_user"),
    )

    private fun authEndpoint(tenant: String) = "https://login.microsoftonline.com/$tenant/oauth2/v2.0/authorize"
    private fun tokenEndpoint(tenant: String) = "https://login.microsoftonline.com/$tenant/oauth2/v2.0/token"

    @OptIn(ExperimentalEncodingApi::class)
    private val urlSafe = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL)

    @OptIn(ExperimentalEncodingApi::class)
    fun newCodeVerifier(): String = urlSafe.encode(secureRandomBytes(64)).trimEnd('=')

    @OptIn(ExperimentalEncodingApi::class)
    private fun codeChallenge(verifier: String): String = urlSafe.encode(sha256(verifier.encodeToByteArray())).trimEnd('=')

    fun authorizeUrl(config: OAuthConfig, codeVerifier: String, loginHint: String? = null): String {
        val params = buildList {
            add("client_id" to config.clientId)
            add("response_type" to "code")
            add("redirect_uri" to config.redirectUri)
            add("response_mode" to "query")
            add("scope" to config.scopes.joinToString(" "))
            add("code_challenge" to codeChallenge(codeVerifier))
            add("code_challenge_method" to "S256")
            add("prompt" to "select_account")
            if (loginHint != null) add("login_hint" to loginHint)
        }
        return authEndpoint(config.tenant) + "?" + params.joinToString("&") { (k, v) ->
            "$k=${v.encodeURLParameter(spaceToPlus = true)}"
        }
    }

    suspend fun exchangeCode(config: OAuthConfig, code: String, codeVerifier: String): TokenSet =
        tokenRequest(config, Parameters.build {
            append("client_id", config.clientId)
            append("grant_type", "authorization_code")
            append("code", code)
            append("redirect_uri", config.redirectUri)
            append("code_verifier", codeVerifier)
        })

    suspend fun refresh(config: OAuthConfig, refreshToken: String): TokenSet {
        val form = Parameters.build {
            append("client_id", config.clientId)
            append("grant_type", "refresh_token")
            append("refresh_token", refreshToken)
            append("scope", config.scopes.joinToString(" "))
        }
        return tokenRequest(config, form).let { fresh ->
            if (fresh.refreshToken == null) fresh.copy(refreshToken = refreshToken) else fresh
        }
    }

    private suspend fun tokenRequest(config: OAuthConfig, form: Parameters): TokenSet {
        val response = httpClient.submitForm(tokenEndpoint(config.tenant), form)
        val body = response.bodyAsText()
        val json = runCatching { JSONObject(body) }.getOrElse { JSONObject() }
        if (response.status.value !in 200..299) {
            throw OAuthException(json.optString("error_description", body).take(400), json.optString("error").ifBlank { null })
        }
        val accessToken = json.optString("access_token", "")
        if (accessToken.isEmpty()) throw OAuthException("No access_token in response: ${body.take(400)}")
        val idToken = json.optString("id_token", "").ifBlank { null }
        return TokenSet(
            accessToken = accessToken,
            refreshToken = json.optString("refresh_token", "").ifBlank { null },
            idToken = idToken,
            email = idToken?.let { emailFromIdToken(it) },
        )
    }

    fun emailFromIdToken(idToken: String): String? {
        val parts = idToken.split(".")
        if (parts.size < 2) return null
        return try {
            @OptIn(ExperimentalEncodingApi::class)
            val payload = urlSafe.decode(parts[1].trimEnd('='))
            val json = JSONObject(payload.decodeToString())
            json.optString("email").ifBlank { json.optString("preferred_username").ifBlank { null } }
        } catch (e: Exception) {
            null
        }
    }
}
