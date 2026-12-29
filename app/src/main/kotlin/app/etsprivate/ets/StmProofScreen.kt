package app.etsprivate.ets

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import app.etsprivate.json.JSONObject
import app.etsprivate.res.R
import app.etsprivate.res.getString
import app.etsprivate.res.stringResource
import app.etsprivate.ui.AppTopBar
import app.etsprivate.ui.FullScreenLoading
import app.etsprivate.ui.PdfView
import app.etsprivate.ui.theme.Spacing
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import app.etsprivate.ui.fetchAsPage
import io.ktor.client.request.forms.FormDataContent
import io.ktor.client.request.header
import io.ktor.client.request.setBody
import io.ktor.client.statement.readRawBytes
import io.ktor.http.HttpMethod
import io.ktor.http.isSuccess
import io.ktor.http.parameters
import java.net.URL

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AndroidStmProofScreen(onBack: () -> Unit, onOpenInBrowser: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current

    val today = remember { LocalDate.now().toString() }

    var generation by remember { mutableStateOf(0) }
    val kept = remember(generation) { StmProofCache.read(context, today) }
    var pdf by remember(generation) { mutableStateOf(kept) }
    var failed by remember(generation) { mutableStateOf(false) }

    DisposableEffect(generation) {
        if (kept != null) return@DisposableEffect onDispose {}
        val scope = CoroutineScope(Dispatchers.Main)
        var asked = false
        val view = WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    if (url != null && url.contains("Erreur", ignoreCase = true)) {
                        failed = true
                        return
                    }
                    if (asked) return
                    asked = true

                    view?.evaluateJavascript(FORM_FIELDS) { answer ->
                        val fields = runCatching { JSONObject(JSONObject("{\"v\":$answer}").getString("v")) }.getOrNull()
                        if (fields == null) {
                            failed = true
                            return@evaluateJavascript
                        }
                        scope.launch {
                            val bytes = postForm(STM_PROOF_URL, fields)
                            if (bytes == null) failed = true else { pdf = bytes; StmProofCache.write(context, today, bytes) }
                        }
                    }
                }
            }

            setDownloadListener { url, _, _, _, _ ->
                scope.launch {
                    val bytes = fetch(url)
                    if (bytes == null) failed = true else { pdf = bytes; StmProofCache.write(context, today, bytes) }
                }
            }
        }
        view.loadUrl(STM_PROOF_URL)
        val giveUp = scope.launch {
            delay(25_000)
            if (pdf == null) failed = true
        }
        onDispose {
            giveUp.cancel()
            view.destroy()
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        AppTopBar(
            title = stringResource(R.string.ets_stm_proof),
            onBack = onBack,
            actions = {
                IconButton(onClick = {
                    StmProofCache.clear(context)
                    generation++
                }) {
                    Icon(
                        Icons.Outlined.Refresh,
                        contentDescription = stringResource(R.string.ets_stm_regenerate),
                    )
                }
            },
        )
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val bytes = pdf
            when {
                bytes != null -> PdfView(bytes)
                failed -> Column(
                    modifier = Modifier.padding(Spacing.oneHalf),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        stringResource(R.string.ets_stm_proof_failed),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = onOpenInBrowser,
                        modifier = Modifier.padding(top = Spacing.oneHalf),
                    ) {
                        Text(stringResource(R.string.action_open_in_browser))
                    }
                }
                else -> FullScreenLoading()
            }
        }
    }
}

private val FORM_FIELDS = """
(function () {
  var out = {};
  document.querySelectorAll('input,select,textarea').forEach(function (field) {
    if (!field.name) return;
    if (field.type === 'submit' || field.type === 'button') return;
    if ((field.type === 'checkbox' || field.type === 'radio') && !field.checked) return;
    out[field.name] = field.value;
  });
  var go = document.getElementById('ctl00_ContentPlaceHolderMain_BtnGO');
  if (go && go.name) out[go.name] = go.value;
  return JSON.stringify(out);
})();
""".trimIndent()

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

private fun isPdf(bytes: ByteArray) = bytes.size > 4 && String(bytes, 0, 4) == "%PDF"

private object StmProofCache {
    private fun file(context: Context) = File(context.filesDir, "stm-proof.pdf")
    private fun dayFile(context: Context) = File(context.filesDir, "stm-proof.day")

    fun read(context: Context, day: String): ByteArray? = runCatching {
        if (dayFile(context).readText() != day) return null
        file(context).readBytes().takeIf(::isPdf)
    }.getOrNull()

    fun clear(context: Context) {
        runCatching { file(context).delete(); dayFile(context).delete() }
    }

    fun write(context: Context, day: String, bytes: ByteArray) {
        runCatching {
            file(context).writeBytes(bytes)
            dayFile(context).writeText(day)
        }
    }
}
