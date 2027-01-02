@file:OptIn(ExperimentalComposeUiApi::class, ExperimentalForeignApi::class)

package app.etsprivate.ios

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.viewinterop.UIKitView
import app.etsprivate.mail.fileType
import app.etsprivate.mail.isPreviewable
import app.etsprivate.platform.IosContext
import app.etsprivate.res.R
import app.etsprivate.res.stringResource
import app.etsprivate.ui.AppFeedback
import app.etsprivate.ui.AppTopBar
import app.etsprivate.ui.BrowserBar
import app.etsprivate.ui.PreparingOverlay
import app.etsprivate.ui.platform.present
import app.etsprivate.ui.platform.shareFile
import app.etsprivate.ui.platform.temporaryPath
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readValue
import kotlinx.coroutines.delay
import platform.CoreGraphics.CGRectZero
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSURL
import platform.Foundation.NSURLRequest
import platform.Foundation.NSURLResponse
import platform.Foundation.dataWithContentsOfFile
import platform.UIKit.UIAlertAction
import platform.UIKit.UIAlertActionStyleCancel
import platform.UIKit.UIAlertActionStyleDefault
import platform.UIKit.UIAlertController
import platform.UIKit.UIAlertControllerStyleAlert
import platform.UIKit.UIApplication
import platform.WebKit.WKDownload
import platform.WebKit.WKDownloadDelegateProtocol
import platform.WebKit.WKFrameInfo
import platform.WebKit.WKNavigationAction
import platform.WebKit.WKNavigationActionPolicy
import platform.WebKit.WKNavigationDelegateProtocol
import platform.WebKit.WKNavigationResponse
import platform.WebKit.WKNavigationResponsePolicy
import platform.WebKit.WKUIDelegateProtocol
import platform.WebKit.WKWebView
import platform.WebKit.WKWebViewConfiguration
import platform.WebKit.WKWindowFeatures
import platform.darwin.NSObject

private class BrowserDelegate(
    val onFetching: (Boolean) -> Unit,
    val onFile: (name: String, mimeType: String, bytes: ByteArray) -> Unit,
    val onFailed: () -> Unit,
) : NSObject(), WKNavigationDelegateProtocol, WKUIDelegateProtocol, WKDownloadDelegateProtocol {
    private var file: Pair<String, String?>? = null

    override fun webView(webView: WKWebView, decidePolicyForNavigationAction: WKNavigationAction, decisionHandler: (WKNavigationActionPolicy) -> Unit) {
        val url = decidePolicyForNavigationAction.request.URL
        val ours = url?.scheme?.lowercase() in setOf(null, "http", "https", "about", "blob", "data")
        if (!ours) UIApplication.sharedApplication.openURL(url!!, emptyMap<Any?, Any?>()) { if (!it) AppFeedback.show(R.string.browser_no_app.text) }
        decisionHandler(if (ours) WKNavigationActionPolicy.WKNavigationActionPolicyAllow else WKNavigationActionPolicy.WKNavigationActionPolicyCancel)
    }

    override fun webView(webView: WKWebView, decidePolicyForNavigationResponse: WKNavigationResponse, decisionHandler: (WKNavigationResponsePolicy) -> Unit) {
        val answer = decidePolicyForNavigationResponse.response as? NSHTTPURLResponse
        val attached = answer?.valueForHTTPHeaderField("Content-Disposition")?.startsWith("attachment", ignoreCase = true) == true
        decisionHandler(
            if (attached || !decidePolicyForNavigationResponse.canShowMIMEType) WKNavigationResponsePolicy.WKNavigationResponsePolicyDownload
            else WKNavigationResponsePolicy.WKNavigationResponsePolicyAllow,
        )
    }

    override fun webView(webView: WKWebView, navigationAction: WKNavigationAction, didBecomeDownload: WKDownload) { didBecomeDownload.delegate = this }
    override fun webView(webView: WKWebView, navigationResponse: WKNavigationResponse, didBecomeDownload: WKDownload) { didBecomeDownload.delegate = this }

    override fun download(download: WKDownload, decideDestinationUsingResponse: NSURLResponse, suggestedFilename: String, completionHandler: (NSURL?) -> Unit) {
        onFetching(true)
        val path = temporaryPath(suggestedFilename)
        file = path to decideDestinationUsingResponse.MIMEType
        completionHandler(NSURL.fileURLWithPath(path))
    }

    override fun downloadDidFinish(download: WKDownload) {
        onFetching(false)
        val (path, served) = file ?: return
        val bytes = NSData.dataWithContentsOfFile(path)?.toByteArray() ?: return onFailed()
        val name = path.substringAfterLast('/')
        onFile(name, fileType(name, served), bytes)
    }

    override fun download(download: WKDownload, didFailWithError: NSError, resumeData: NSData?) {
        onFetching(false)
        onFailed()
    }

    override fun webView(
        webView: WKWebView,
        createWebViewWithConfiguration: WKWebViewConfiguration,
        forNavigationAction: WKNavigationAction,
        windowFeatures: WKWindowFeatures,
    ): WKWebView? {
        webView.loadRequest(forNavigationAction.request)
        return null
    }

    override fun webView(webView: WKWebView, runJavaScriptAlertPanelWithMessage: String, initiatedByFrame: WKFrameInfo, completionHandler: () -> Unit) =
        ask(runJavaScriptAlertPanelWithMessage, cancel = false) { completionHandler() }

    override fun webView(webView: WKWebView, runJavaScriptConfirmPanelWithMessage: String, initiatedByFrame: WKFrameInfo, completionHandler: (Boolean) -> Unit) =
        ask(runJavaScriptConfirmPanelWithMessage, cancel = true, completionHandler)

    private fun ask(message: String, cancel: Boolean, answer: (Boolean) -> Unit) {
        val alert = UIAlertController.alertControllerWithTitle(null, message, UIAlertControllerStyleAlert)
        if (cancel) alert.addAction(UIAlertAction.actionWithTitle(R.string.action_cancel.text, UIAlertActionStyleCancel) { answer(false) })
        alert.addAction(UIAlertAction.actionWithTitle(R.string.action_ok.text, UIAlertActionStyleDefault) { answer(true) })

        if (!present(alert)) answer(false)
    }
}

@Composable
fun IosInAppBrowser(url: String, onBack: () -> Unit, visible: Boolean) {
    var title by remember(url) { mutableStateOf(NSURL.URLWithString(url)?.host.orEmpty()) }
    var current by remember(url) { mutableStateOf(url) }
    var loading by remember { mutableStateOf(true) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var fetching by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<Triple<String, String, ByteArray>?>(null) }
    val delegate = remember {
        BrowserDelegate(
            onFetching = { fetching = it },
            onFile = { name, type, bytes -> if (isPreviewable(type)) preview = Triple(name, type, bytes) else shareFile(IosContext, name, type, bytes) },
            onFailed = { AppFeedback.show(R.string.browser_file_failed.text) },
        )
    }
    val view = remember {
        WKWebView(frame = CGRectZero.readValue(), configuration = WKWebViewConfiguration()).apply {
            navigationDelegate = delegate
            UIDelegate = delegate
            allowsBackForwardNavigationGestures = true
            NSURL.URLWithString(url)?.let { loadRequest(NSURLRequest.requestWithURL(it)) }
        }
    }

    LaunchedEffect(view) {
        while (true) {
            view.title?.takeIf { it.isNotBlank() }?.let { title = it }
            view.URL?.absoluteString?.let { current = it }
            loading = view.loading
            canGoBack = view.canGoBack
            canGoForward = view.canGoForward
            delay(300)
        }
    }

    fun goBack() { if (view.canGoBack) view.goBack() else onBack() }
    BackHandler(enabled = visible && preview == null, onBack = ::goBack)

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
            AppTopBar(title = title, onBack = ::goBack)
            if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

            val file = preview
            if (file == null) UIKitView(factory = { view }, modifier = Modifier.fillMaxWidth().weight(1f))
            BrowserBar(canGoBack, canGoForward, current, onBack = { view.goBack() }, onForward = { view.goForward() })
        }
        preview?.let { (name, type, bytes) ->
            Surface(Modifier.fillMaxSize()) { IosAttachmentPreview(name, type, bytes, onBack = { preview = null }) }
        }
    }
    if (fetching) PreparingOverlay(stringResource(R.string.browser_opening_file))
}
