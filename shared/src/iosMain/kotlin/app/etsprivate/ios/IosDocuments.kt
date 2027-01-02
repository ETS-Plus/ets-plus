@file:OptIn(ExperimentalForeignApi::class)

package app.etsprivate.ios

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import app.etsprivate.ets.STM_FORM_FIELDS
import app.etsprivate.ets.STM_PROOF_URL
import app.etsprivate.platform.IosContext
import app.etsprivate.ui.platform.shareFile
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.skia.Image
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.UIKit.UIApplication
import platform.UIKit.UIImage
import platform.UIKit.UIImagePNGRepresentation
import platform.UIKit.UIPrintInfo
import platform.UIKit.UIPrintInteractionController
import platform.UIKit.viewPrintFormatter
import platform.WebKit.WKNavigation
import platform.WebKit.WKNavigationDelegateProtocol
import platform.WebKit.WKSnapshotConfiguration
import platform.WebKit.WKWebView
import platform.WebKit.WKWebViewConfiguration
import platform.darwin.NSObject
import platform.posix.memcpy

private const val PAGE_WIDTH = 390.0

private const val MOST_HEIGHT = 12_000.0

private class LoadedPage(val onLoaded: (Boolean) -> Unit) : NSObject(), WKNavigationDelegateProtocol {
    override fun webView(webView: WKWebView, didFinishNavigation: WKNavigation?) = onLoaded(true)

    @Suppress("CONFLICTING_OVERLOADS", "PARAMETER_NAME_CHANGED_ON_OVERRIDE")
    override fun webView(webView: WKWebView, didFailProvisionalNavigation: WKNavigation?, withError: NSError) = onLoaded(false)
}

private suspend fun <T> withPage(html: String, use: suspend (WKWebView) -> T): T? = withContext(Dispatchers.Main) {
    val loaded = CompletableDeferred<Boolean>()
    val delegate = LoadedPage { loaded.complete(it) }
    val config = WKWebViewConfiguration().apply { defaultWebpagePreferences.allowsContentJavaScript = false }
    val view = WKWebView(frame = CGRectMake(0.0, 0.0, PAGE_WIDTH, 600.0), configuration = config)
    view.navigationDelegate = delegate
    view.userInteractionEnabled = false
    UIApplication.sharedApplication.keyWindow?.insertSubview(view, atIndex = 0)
    try {
        view.loadHTMLString(html, baseURL = null)
        if (withTimeoutOrNull(15_000) { loaded.await() } == true) use(view) else null
    } finally {
        view.navigationDelegate = null
        delegate.hashCode()
        view.removeFromSuperview()
    }
}

suspend fun shareHtmlPicture(html: String, name: String, images: Map<String, Pair<String, String>>): Boolean {
    var page = html
    images.forEach { (cid, image) -> page = page.replace("cid:$cid", "data:${image.first};base64,${image.second}") }
    val png = withPage(page) { view ->
        val height = CompletableDeferred<Double>()
        view.evaluateJavaScript("document.documentElement.scrollHeight") { result, _ -> height.complete((result as? Number)?.toDouble() ?: 0.0) }
        val tall = height.await().coerceIn(1.0, MOST_HEIGHT)
        view.setFrame(CGRectMake(0.0, 0.0, PAGE_WIDTH, tall))

        delay(300)
        val picture = CompletableDeferred<UIImage?>()
        view.takeSnapshotWithConfiguration(WKSnapshotConfiguration().apply { rect = CGRectMake(0.0, 0.0, PAGE_WIDTH, tall) }) { image, _ -> picture.complete(image) }
        picture.await()?.let { UIImagePNGRepresentation(it) }?.toByteArray()
    } ?: return false
    shareFile(IosContext, "$name.png", "image/png", png)
    return true
}

fun printHtml(title: String, html: String) {
    CoroutineScope(Dispatchers.Main).launch {
        withPage(html) { view ->
            val done = CompletableDeferred<Unit>()
            UIPrintInteractionController.sharedPrintController.apply {
                printInfo = UIPrintInfo.printInfo().apply { jobName = title }
                printFormatter = view.viewPrintFormatter()
                presentAnimated(true) { _, _, _ -> done.complete(Unit) }
            }
            done.await()
        }
    }
}

private val MAKE_DOCUMENT = """
(function () {
  window.etsplus = '';
  var body = new URLSearchParams(JSON.parse(FIELDS));
  fetch(location.href, { method: 'POST', body: body, credentials: 'same-origin' })
    .then(function (r) { return r.blob(); })
    .then(function (blob) {
      var reader = new FileReader();
      reader.onload = function () { window.etsplus = reader.result.split(',')[1] || 'none'; };
      reader.readAsDataURL(blob);
    })
    .catch(function () { window.etsplus = 'none'; });
  return 'asked';
})();
""".trimIndent().replace("FIELDS", STM_FORM_FIELDS.trimEnd(';'))

@OptIn(ExperimentalEncodingApi::class)
suspend fun iosStmDocument(): ByteArray? = withContext(Dispatchers.Main) {
    val page = IosHiddenPage()
    try {
        val ready = CompletableDeferred<Boolean>()
        page.onLoaded = { url ->
            when {
                url == null -> Unit
                url.contains("Erreur", ignoreCase = true) -> ready.complete(false)

                url.startsWith(STM_PROOF_URL, ignoreCase = true) -> ready.complete(true)
            }
        }
        page.open(STM_PROOF_URL)
        if (!ready.await()) return@withContext null
        page.script(MAKE_DOCUMENT) {}
        var answer: String? = null
        while (answer.isNullOrEmpty()) {
            delay(300)
            val read = CompletableDeferred<String?>()
            page.script("window.etsplus") { read.complete(it) }
            answer = read.await()
        }
        runCatching { Base64.decode(answer) }.getOrNull()
    } finally {
        page.close()
    }
}

fun appIcon(): ImageBitmap? = UIImage.imageNamed("AppIcon60x60")
    ?.let { UIImagePNGRepresentation(it) }?.toByteArray()
    ?.let { Image.makeFromEncoded(it).toComposeImageBitmap() }

internal fun NSData.toByteArray(): ByteArray = ByteArray(length.toInt()).also { out ->
    if (out.isNotEmpty()) out.usePinned { memcpy(it.addressOf(0), bytes, length) }
}
