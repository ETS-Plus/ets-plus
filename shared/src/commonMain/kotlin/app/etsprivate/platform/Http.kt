package app.etsprivate.platform

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout

val httpClient: HttpClient by lazy {
    HttpClient {
        expectSuccess = false

        install(HttpTimeout)
    }
}

expect fun debugLog(tag: String, message: String)
