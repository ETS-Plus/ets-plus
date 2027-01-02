@file:OptIn(ExperimentalComposeUiApi::class, ExperimentalForeignApi::class)

package app.etsprivate.ios

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.UIKitView
import app.etsprivate.ets.HiddenPage
import app.etsprivate.mail.MailInlineImage
import app.etsprivate.mail.isText
import app.etsprivate.mail.wrapEmailHtml
import app.etsprivate.platform.IosContext
import app.etsprivate.ui.AppTopBar
import app.etsprivate.ui.ZoomableBox
import app.etsprivate.ui.platform.shareFile
import app.etsprivate.ui.theme.Spacing
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.readValue
import kotlinx.cinterop.usePinned
import org.jetbrains.skia.Image
import platform.Foundation.NSURL
import platform.Foundation.NSURLComponents
import platform.Foundation.NSURLQueryItem
import platform.Foundation.NSURLRequest
import platform.Foundation.create
import platform.UIKit.UIApplication
import platform.WebKit.WKNavigation
import platform.WebKit.WKNavigationAction
import platform.WebKit.WKNavigationActionPolicy
import platform.WebKit.WKNavigationDelegateProtocol
import platform.WebKit.WKNavigationTypeLinkActivated
import platform.WebKit.WKWebView
import platform.WebKit.WKWebViewConfiguration
import platform.WebKit.WKWebsiteDataStore
import platform.darwin.NSObject

private class Navigator(
    var decide: (NSURL?, linkTap: Boolean) -> Boolean,
    var finished: (WKWebView) -> Unit = {},
    var failed: (String) -> Unit = {},
) : NSObject(), WKNavigationDelegateProtocol {
    override fun webView(
        webView: WKWebView,
        decidePolicyForNavigationAction: WKNavigationAction,
        decisionHandler: (WKNavigationActionPolicy) -> Unit,
    ) {
        val url = decidePolicyForNavigationAction.request.URL
        val allow = decide(url, decidePolicyForNavigationAction.navigationType == WKNavigationTypeLinkActivated)
        decisionHandler(if (allow) WKNavigationActionPolicy.WKNavigationActionPolicyAllow else WKNavigationActionPolicy.WKNavigationActionPolicyCancel)
    }

    override fun webView(webView: WKWebView, didFinishNavigation: WKNavigation?) = finished(webView)

    @Suppress("CONFLICTING_OVERLOADS", "PARAMETER_NAME_CHANGED_ON_OVERRIDE")
    override fun webView(webView: WKWebView, didFailProvisionalNavigation: WKNavigation?, withError: platform.Foundation.NSError) =
        failed(withError.localizedDescription)
}

@OptIn(ExperimentalForeignApi::class)
@Composable
fun IosOAuthWebView(authorizeUrl: String, redirectPrefix: String, onCode: (String) -> Unit, onError: (String) -> Unit, onCancel: () -> Unit) {
    BackHandler(onBack = onCancel)
    val navigator = remember {
        Navigator(decide = { _, _ -> true })
    }
    navigator.decide = { url, _ ->
        val text = url?.absoluteString.orEmpty()
        if (text.startsWith(redirectPrefix)) {
            val items = NSURLComponents(uRL = url!!, resolvingAgainstBaseURL = false).queryItems.orEmpty()
                .mapNotNull { it as? NSURLQueryItem }
            val code = items.firstOrNull { it.name == "code" }?.value
            val error = items.firstOrNull { it.name == "error_description" }?.value ?: items.firstOrNull { it.name == "error" }?.value

            val token = text.substringAfter("://token=", "")
            if (token.isNotEmpty()) onCode(token) else if (code != null) onCode(code) else onError(error ?: "No code in the redirect")
            false
        } else {
            true
        }
    }
    navigator.failed = { message -> if (!message.contains(redirectPrefix.substringBefore(':'))) onError(message) }
    UIKitView(
        factory = {
            val config = WKWebViewConfiguration().apply { if (redirectPrefix.startsWith("msauth")) websiteDataStore = WKWebsiteDataStore.nonPersistentDataStore() }
            WKWebView(frame = platform.CoreGraphics.CGRectZero.readValue(), configuration = config).apply {
                navigationDelegate = navigator
                loadRequest(NSURLRequest.requestWithURL(NSURL.URLWithString(authorizeUrl)!!))
            }
        },
        modifier = Modifier.fillMaxSize(),
    )
}

@OptIn(ExperimentalForeignApi::class)
class IosHiddenPage : HiddenPage {
    override var onLoaded: (String?) -> Unit = {}
    private val navigator = Navigator(decide = { _, _ -> true }, finished = { onLoaded(it.URL?.absoluteString) })
    private val view = WKWebView(frame = platform.CoreGraphics.CGRectMake(0.0, 0.0, 1.0, 1.0), configuration = WKWebViewConfiguration()).apply {
        navigationDelegate = navigator
        userInteractionEnabled = false
        UIApplication.sharedApplication.keyWindow?.insertSubview(this, atIndex = 0)
    }

    override fun open(url: String) {
        view.loadRequest(NSURLRequest.requestWithURL(NSURL.URLWithString(url)!!))
    }

    override fun script(js: String, answer: (String?) -> Unit) = view.evaluateJavaScript(js) { result, _ -> answer(result as? String) }

    override fun close() {
        view.navigationDelegate = null
        view.stopLoading()
        view.removeFromSuperview()
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun noScripts() = WKWebViewConfiguration().apply { defaultWebpagePreferences.allowsContentJavaScript = false }

fun inlineCidImages(html: String, images: Map<String, MailInlineImage>): String {
    var out = html
    images.forEach { (cid, image) -> out = out.replace("cid:$cid", "data:${image.mimeType};base64,${image.base64}") }
    return out
}

@OptIn(ExperimentalForeignApi::class)
@Composable
fun IosHtmlView(html: String, images: Map<String, MailInlineImage>, onLinkClick: (String) -> Unit, modifier: Modifier = Modifier, pictures: Boolean = true, scrolls: Boolean = false) {
    var height by remember(html) { mutableStateOf(200.dp) }
    val navigator = remember { Navigator(decide = { _, _ -> true }) }
    navigator.decide = { url, linkTap ->
        if (linkTap && url != null) onLinkClick(url.absoluteString.orEmpty())

        !linkTap && url?.scheme == "about"
    }
    navigator.finished = { view ->
        view.evaluateJavaScript("document.documentElement.scrollHeight") { result, _ ->
            (result as? Number)?.toDouble()?.let { if (it > 0) height = it.dp }
        }
    }
    val page = remember(html, images, pictures) { wrapEmailHtml(inlineCidImages(html, images), pictures) }
    key(page) { UIKitView(
        factory = {
            WKWebView(frame = platform.CoreGraphics.CGRectZero.readValue(), configuration = noScripts()).apply {
                navigationDelegate = navigator
                scrollView.scrollEnabled = scrolls
                opaque = false
                loadHTMLString(page, baseURL = null)
            }
        },
        update = { view -> if (view.URL == null) view.loadHTMLString(page, baseURL = null) },
        modifier = if (scrolls) modifier.fillMaxSize() else modifier.fillMaxWidth().height(height),
    ) }
}

@OptIn(ExperimentalForeignApi::class)
@Composable
fun DocumentView(mimeType: String, bytes: ByteArray) = key(bytes) { UIKitView(
    factory = {
        WKWebView(frame = platform.CoreGraphics.CGRectZero.readValue(), configuration = noScripts()).apply {
            loadData(bytes.toNSData(), MIMEType = mimeType, characterEncodingName = "utf-8", baseURL = NSURL.URLWithString("about:blank")!!)
        }
    },
    modifier = Modifier.fillMaxSize(),
) }

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
@Composable
fun IosAttachmentPreview(filename: String, mimeType: String, bytes: ByteArray, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize()) {
        AppTopBar(title = filename, onBack = onBack, actions = {
            IconButton(onClick = { shareFile(IosContext, filename, mimeType, bytes) }) {
                Icon(Icons.Outlined.Share, contentDescription = null)
            }
        })
        Box(Modifier.fillMaxSize()) {
            when {
                mimeType.startsWith("image/") -> {
                    val image = remember(bytes) {
                        runCatching { Image.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()
                    }
                    if (image != null) {
                        ZoomableBox(modifier = Modifier.fillMaxSize()) {
                            androidx.compose.foundation.Image(image, contentDescription = filename, modifier = Modifier.fillMaxSize())
                        }
                    }
                }
                mimeType.startsWith("text/") || isText(mimeType) -> {
                    SelectionContainer {
                        Text(
                            bytes.decodeToString(),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.oneHalf),
                        )
                    }
                }
                else -> DocumentView(mimeType, bytes)
            }
        }
    }
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal fun ByteArray.toNSData(): platform.Foundation.NSData = if (isEmpty()) platform.Foundation.NSData() else usePinned {
    platform.Foundation.NSData.create(bytes = it.addressOf(0), length = size.toULong())
}
