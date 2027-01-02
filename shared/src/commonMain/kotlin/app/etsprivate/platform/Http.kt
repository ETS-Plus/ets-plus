package app.etsprivate.platform

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.forms.FormDataContent
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpMethod
import io.ktor.http.isSuccess
import io.ktor.http.parameters

val httpClient: HttpClient by lazy {
    HttpClient {
        expectSuccess = false

        install(HttpTimeout)
    }
}

expect fun debugLog(tag: String, message: String)

suspend fun httpText(url: String, form: Map<String, String>? = null, headers: Map<String, String> = emptyMap()): String {
    val response = httpClient.request(url) {
        header("User-Agent", "ETS+ ($platformName)")
        headers.forEach { (name, value) -> header(name, value) }
        if (form != null) {
            method = HttpMethod.Post
            setBody(FormDataContent(parameters { form.forEach { (name, value) -> append(name, value) } }))
        }
    }
    check(response.status.isSuccess()) { "HTTP ${response.status.value}" }
    return response.bodyAsText()
}
