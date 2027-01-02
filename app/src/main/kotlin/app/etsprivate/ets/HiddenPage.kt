package app.etsprivate.ets

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.WebView
import android.webkit.WebViewClient
import app.etsprivate.json.JSONTokener

@SuppressLint("SetJavaScriptEnabled")
class AndroidHiddenPage(context: Context) : HiddenPage {
    override var onLoaded: (String?) -> Unit = {}
    private val view = WebView(context).apply {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        webViewClient = object : WebViewClient() {
            override fun onPageFinished(v: WebView?, url: String?) = onLoaded(url)
        }
    }

    override fun open(url: String) = view.loadUrl(url)

    override fun script(js: String, answer: (String?) -> Unit) =
        view.evaluateJavascript(js) { raw -> answer(raw?.let { runCatching { JSONTokener(it).nextValue() as? String }.getOrNull() }) }

    override fun close() = view.destroy()
}
