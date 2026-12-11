package app.etsprivate.platform

import io.ktor.client.HttpClient

val httpClient: HttpClient by lazy { HttpClient { expectSuccess = false } }

expect fun debugLog(tag: String, message: String)
