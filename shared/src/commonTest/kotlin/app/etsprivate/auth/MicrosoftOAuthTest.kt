package app.etsprivate.auth

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MicrosoftOAuthTest {
    @Test
    fun pkce_challenge_matches_rfc_7636() {
        val url = MicrosoftOAuth.authorizeUrl(MicrosoftOAuth.ETS, "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk")
        assertTrue("code_challenge=E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM&" in url, url)
        assertTrue("scope=openid+profile+offline_access+api%3A%2F%2Fetsmobileapi%2Faccess_as_user" in url, url)
    }

    @Test
    fun verifier_is_url_safe_and_unpadded() {
        val v = MicrosoftOAuth.newCodeVerifier()
        assertEquals(86, v.length)
        assertTrue(v.all { it.isLetterOrDigit() || it == '-' || it == '_' })
    }

    @Test
    fun email_from_id_token() {
        assertEquals("a@b.c", MicrosoftOAuth.emailFromIdToken("x.eyJlbWFpbCI6ImFAYi5jIn0.y"))
    }
}
