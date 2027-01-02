package app.etsprivate.ui

import android.webkit.CookieManager
import app.etsprivate.platform.httpClient
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.statement.HttpResponse

suspend fun fetchAsPage(url: String, block: HttpRequestBuilder.() -> Unit = {}): HttpResponse = httpClient.request(url) {
    CookieManager.getInstance().getCookie(url)?.let { header("Cookie", it) }
    timeout {
        connectTimeoutMillis = 20_000
        socketTimeoutMillis = 30_000
    }
    block()
}
