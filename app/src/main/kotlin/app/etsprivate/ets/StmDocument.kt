package app.etsprivate.ets

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import android.webkit.WebView
import android.webkit.WebViewClient
import app.etsprivate.json.JSONObject
import app.etsprivate.res.getString
import app.etsprivate.ui.fetchAsPage
import io.ktor.client.request.forms.FormDataContent
import io.ktor.client.request.header
import io.ktor.client.request.setBody
import io.ktor.client.statement.readRawBytes
import io.ktor.http.HttpMethod
import io.ktor.http.isSuccess
import io.ktor.http.parameters
import java.net.URL
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

@SuppressLint("SetJavaScriptEnabled")
suspend fun androidStmDocument(context: Context): ByteArray? = coroutineScope {
    val document = CompletableDeferred<ByteArray?>()
    var asked = false
    val view = WebView(context).apply {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                if (url != null && url.contains("Erreur", ignoreCase = true)) {
                    document.complete(null)
                    return
                }
                if (asked) return
                asked = true

                view?.evaluateJavascript(STM_FORM_FIELDS) { answer ->
                    val fields = runCatching { JSONObject(JSONObject("{\"v\":$answer}").getString("v")) }.getOrNull()
                    if (fields == null) document.complete(null) else launch { document.complete(postForm(STM_PROOF_URL, fields)) }
                }
            }
        }

        setDownloadListener { url, _, _, _, _ -> launch { document.complete(fetch(url)) } }
    }
    try {
        view.loadUrl(STM_PROOF_URL)
        document.await()
    } finally {
        view.destroy()
    }
}

private suspend fun postForm(url: String, fields: JSONObject): ByteArray? = runCatching {
    var response = fetchAsPage(url) {
        method = HttpMethod.Post
        header("Referer", url)
        setBody(FormDataContent(parameters { fields.keys().forEach { append(it, fields.optString(it)) } }))
    }

    if (response.status.value in 301..303) {
        response.headers["Location"]?.let { response = fetchAsPage(URL(URL(url), it).toString()) }
    }
    val bytes = response.readRawBytes()
    Log.i("StmProof", "post -> ${response.status.value} ${response.headers["Content-Type"]} ${bytes.size} bytes")
    bytes.takeIf { response.status.isSuccess() && isPdf(it) }
}.getOrNull()

private suspend fun fetch(url: String): ByteArray? = runCatching {
    val response = fetchAsPage(url)
    response.readRawBytes().takeIf { response.status.value == 200 && it.isNotEmpty() }
}.getOrNull()
