package app.etsprivate.ui

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Message
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.ServiceWorkerClientCompat
import androidx.webkit.ServiceWorkerControllerCompat
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import app.etsprivate.auth.AdfsFixes
import app.etsprivate.mail.AttachmentPreviewScreen
import app.etsprivate.mail.AttachmentSaver
import app.etsprivate.mail.MediaPlayerView
import app.etsprivate.mail.fileType
import app.etsprivate.mail.isMedia
import app.etsprivate.mail.isPreviewable
import app.etsprivate.mail.openWithSystemViewer
import app.etsprivate.res.R
import app.etsprivate.res.stringResource
import app.etsprivate.ui.theme.Spacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.ktor.client.request.header
import io.ktor.client.statement.readRawBytes
import io.ktor.client.statement.request
import io.ktor.http.isSuccess

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AndroidInAppBrowser(url: String, onBack: () -> Unit, visible: Boolean = true) {
    val noAppMessage = stringResource(R.string.browser_no_app)
    val fileFailed = stringResource(R.string.browser_file_failed)
    val openingFile = stringResource(R.string.browser_opening_file)

    var preview by remember { mutableStateOf<Triple<String, String, ByteArray>?>(null) }

    var stream by remember { mutableStateOf<MediaStream?>(null) }
    var fetching by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    var pendingFiles by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    val pickFiles = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        pendingFiles?.onReceiveValue(
            WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data),
        )
        pendingFiles = null
    }
    var loading by remember { mutableStateOf(true) }

    var pageFinished by remember { mutableStateOf(false) }
    var hasLoadedOnce by remember { mutableStateOf(false) }

    LaunchedEffect(pageFinished) {
        if (pageFinished) {
            delay(120)
            hasLoadedOnce = true
        }
    }

    LaunchedEffect(Unit) {
        delay(1500)
        hasLoadedOnce = true
    }
    var title by remember { mutableStateOf(Uri.parse(url).host.orEmpty()) }
    var webView by remember { mutableStateOf<WebView?>(null) }

    var currentUrl by remember { mutableStateOf(url) }
    var historyKey by remember { mutableIntStateOf(0) }
    val backgroundColor = MaterialTheme.colorScheme.surface.toArgb()

    fun goBack() {
        val view = webView
        if (view != null && view.canGoBack()) view.goBack() else onBack()
    }
    BackHandler(enabled = visible, onBack = ::goBack)

    Box(modifier = Modifier.fillMaxSize()) {
    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        AppTopBar(title = title, onBack = ::goBack)
        if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        Box(modifier = Modifier.fillMaxWidth().weight(1f).background(MaterialTheme.colorScheme.surface)) {
            AndroidView(
                modifier = Modifier.fillMaxSize().alpha(if (hasLoadedOnce) 1f else 0f),
                factory = { context ->
                    WebView(context).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        setBackgroundColor(backgroundColor)
                        webView = this
                        with(settings) {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            databaseEnabled = true
                            useWideViewPort = true
                            loadWithOverviewMode = true

                            setSupportMultipleWindows(true)
                            javaScriptCanOpenWindowsAutomatically = true

                            userAgentString = userAgentString.replace(" wv", "")

                            setSupportZoom(true)
                            builtInZoomControls = true
                            displayZoomControls = false
                        }

                        if (WebViewFeature.isFeatureSupported(
                                WebViewFeature.SERVICE_WORKER_BASIC_USAGE,
                            )
                        ) {
                            ServiceWorkerControllerCompat.getInstance()
                                .setServiceWorkerClient(object : ServiceWorkerClientCompat() {
                                    override fun shouldInterceptRequest(
                                        request: WebResourceRequest,
                                    ): WebResourceResponse? = null
                                })
                        }

                        if (WebViewFeature.isFeatureSupported(
                                WebViewFeature.OFF_SCREEN_PRERASTER,
                            )
                        ) {
                            WebSettingsCompat.setOffscreenPreRaster(settings, true)
                        }
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE

                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        webChromeClient = object : WebChromeClient() {
                            override fun onCreateWindow(
                                view: WebView?,
                                isDialog: Boolean,
                                isUserGesture: Boolean,
                                resultMsg: Message?,
                            ): Boolean {
                                val here = view ?: return false
                                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                                val popup = WebView(here.context)
                                var handed = false
                                fun handOver(target: String?) {
                                    if (handed || target.isNullOrBlank() || target == "about:blank") return
                                    handed = true
                                    here.loadUrl(target)
                                    popup.post { popup.destroy() }
                                }
                                popup.settings.javaScriptEnabled = true
                                popup.webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        v: WebView?,
                                        request: WebResourceRequest?,
                                    ): Boolean {
                                        handOver(request?.url?.toString())
                                        return true
                                    }

                                    override fun onPageStarted(v: WebView?, pageUrl: String?, favicon: Bitmap?) {
                                        handOver(pageUrl)
                                    }
                                }
                                transport.webView = popup
                                resultMsg.sendToTarget()
                                return true
                            }

                            override fun onConsoleMessage(message: ConsoleMessage?): Boolean {
                                if (message?.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                                    Log.i("Browser", "console ${message.message()?.take(200)} @${message.sourceId()?.substringBefore('?')?.takeLast(60)}:${message.lineNumber()}")
                                }
                                return false
                            }

                            override fun onShowFileChooser(
                                webView: WebView?,
                                filePathCallback: ValueCallback<Array<Uri>>?,
                                fileChooserParams: FileChooserParams?,
                            ): Boolean {
                                val callback = filePathCallback ?: return false
                                val intent = runCatching { fileChooserParams?.createIntent() }.getOrNull() ?: run {
                                    callback.onReceiveValue(null)
                                    return true
                                }
                                if (fileChooserParams?.mode == FileChooserParams.MODE_OPEN_MULTIPLE) {
                                    intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                                }

                                pendingFiles?.onReceiveValue(null)
                                pendingFiles = callback
                                runCatching { pickFiles.launch(intent) }.onFailure {
                                    pendingFiles = null
                                    callback.onReceiveValue(null)
                                }
                                return true
                            }

                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                if (newProgress % 25 == 0) {
                                    Log.i("Browser", "progress $newProgress on ${view?.url?.substringBefore('?')}")
                                }
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?,
                            ): Boolean {
                                val uri = request?.url ?: return false
                                val scheme = uri.scheme?.lowercase()
                                if (scheme == "http" || scheme == "https") return false
                                val intent = if (scheme == "intent") {
                                    runCatching {
                                        Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME).apply {
                                            addCategory(Intent.CATEGORY_BROWSABLE)
                                            component = null
                                            selector = null
                                        }
                                    }.getOrNull()
                                } else {
                                    Intent(Intent.ACTION_VIEW, uri)
                                }
                                val opened = intent != null && runCatching {
                                    view?.context?.startActivity(
                                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                    )
                                }.isSuccess
                                if (!opened) AppFeedback.show(noAppMessage)
                                return true
                            }

                            override fun onPageStarted(view: WebView?, pageUrl: String?, favicon: Bitmap?) {
                                loading = true
                                pageUrl?.let {
                                    title = Uri.parse(it).host.orEmpty()
                                    currentUrl = it
                                }
                                historyKey++
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?,
                            ) {
                                Log.i(
                                    "Browser",
                                    "error ${error?.errorCode} ${error?.description} on ${request?.url?.toString()?.substringBefore('?')}",
                                )
                            }

                            override fun onReceivedHttpError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                response: WebResourceResponse?,
                            ) {
                                Log.i("Browser", "http ${response?.statusCode} on ${request?.url?.toString()?.substringBefore('?')}")
                            }

                            override fun onPageCommitVisible(view: WebView?, pageUrl: String?) {
                                hasLoadedOnce = true
                            }

                            override fun onPageFinished(view: WebView?, pageUrl: String?) {
                                loading = false
                                pageFinished = true
                                AdfsFixes.apply(view, "InAppBrowser", pageUrl)
                                pageUrl?.let { currentUrl = it }
                                historyKey++
                                view?.title?.takeIf { it.isNotBlank() }?.let { title = it }
                            }
                        }

                        setDownloadListener { downloadUrl, userAgent, disposition, mimeType, _ ->
                            val viewContext = this.context
                            val name = URLUtil.guessFileName(downloadUrl, disposition, mimeType)
                            val type = typeOf(name, mimeType)
                            if (isMedia(type)) {
                                stream = MediaStream(
                                    name,
                                    type,
                                    downloadUrl,
                                    buildMap {
                                        CookieManager.getInstance().getCookie(downloadUrl)?.let { put("Cookie", it) }
                                        userAgent?.let { put("User-Agent", it) }
                                    },
                                )
                                return@setDownloadListener
                            }
                            scope.launch {
                                fetching = true
                                val file = withContext(Dispatchers.IO) {
                                    runCatching { fetchFile(downloadUrl, userAgent, disposition, mimeType) }
                                        .onFailure { Log.i("Browser", "file failed: ${it.javaClass.simpleName}") }
                                        .getOrNull()
                                }
                                fetching = false
                                when {
                                    file == null -> AppFeedback.show(fileFailed)
                                    isPreviewable(file.second) -> preview = file
                                    else -> withContext(Dispatchers.IO) {
                                        runCatching { openWithSystemViewer(viewContext, file.first, file.second, file.third) }
                                    }.onFailure { AppFeedback.show(fileFailed) }
                                }
                            }
                        }
                        loadUrl(url)
                    }
                },

                update = { view ->
                    view.visibility = if (visible) View.VISIBLE else View.INVISIBLE
                },
            )

            if (!hasLoadedOnce) {
                FullScreenLoading(modifier = Modifier.background(MaterialTheme.colorScheme.surface))
            }
        }

        BrowserBar(
            canGoBack = remember(historyKey, webView) { webView?.canGoBack() == true },
            canGoForward = remember(historyKey, webView) { webView?.canGoForward() == true },
            url = currentUrl,
            onBack = { webView?.goBack() },
            onForward = { webView?.goForward() },
        )
    }

    preview?.let { (filename, mimeType, bytes) ->
        AttachmentPreviewScreen(filename = filename, mimeType = mimeType, bytes = bytes, onBack = { preview = null })
    }
    stream?.let { media ->
        MediaStreamScreen(media, onBack = { stream = null })
    }
    if (fetching) PreparingOverlay(openingFile)
    }
}

private class MediaStream(val name: String, val mimeType: String, val url: String, val headers: Map<String, String>)

private fun typeOf(name: String, served: String?): String = fileType(name, served)

@Composable
private fun MediaStreamScreen(media: MediaStream, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val saved = stringResource(R.string.mail_attachment_saved)
    val failed = stringResource(R.string.mail_attachment_save_failed)
    val openLabel = stringResource(R.string.action_open)
    var saving by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        AppTopBar(title = media.name, onBack = onBack, actions = {
            IconButton(
                enabled = !saving,
                onClick = {
                    scope.launch {
                        saving = true
                        val ok = withContext(Dispatchers.IO) {
                            runCatching {
                                val (name, type, bytes) = fetchFile(media.url, media.headers["User-Agent"], null, media.mimeType)
                                AttachmentSaver.save(context, name, type, bytes)?.let { it to type }
                            }.getOrNull()
                        }
                        saving = false
                        if (ok != null) {
                            AppFeedback.show(saved, openLabel) { AttachmentSaver.open(context, ok.first, ok.second) }
                        } else {
                            AppFeedback.show(failed)
                        }
                    }
                },
            ) {
                Icon(Icons.Outlined.Download, contentDescription = saved)
            }
        })
        Box(modifier = Modifier.fillMaxSize().weight(1f)) {
            MediaPlayerView(Uri.parse(media.url), media.headers, media.mimeType, media.name)
        }
    }
}

private suspend fun fetchFile(url: String, userAgent: String?, disposition: String?, mimeType: String?): Triple<String, String, ByteArray> {
    val response = fetchAsPage(url) { userAgent?.let { header("User-Agent", it) } }
    check(response.status.isSuccess()) { "HTTP ${response.status.value}" }
    val served = (response.headers["Content-Type"] ?: mimeType).orEmpty()
    val name = URLUtil.guessFileName(
        response.request.url.toString(),
        response.headers["Content-Disposition"] ?: disposition,
        served.substringBefore(';').trim(),
    )
    return Triple(name, typeOf(name, served), response.readRawBytes())
}

@Composable
private fun BrowserBar(
    canGoBack: Boolean,
    canGoForward: Boolean,
    url: String,
    onBack: () -> Unit,
    onForward: () -> Unit,
) {
    val context = LocalContext.current
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.half),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = {
                context.getSystemService(ClipboardManager::class.java)
                    ?.setPrimaryClip(ClipData.newPlainText(url, url))
            },
        ) {
            Icon(Icons.Outlined.ContentCopy, contentDescription = stringResource(R.string.action_copy_link))
        }
        IconButton(
            onClick = {
                runCatching {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse(url))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            },
        ) {
            Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = stringResource(R.string.action_open_in_browser))
        }
        Spacer(modifier = Modifier.weight(1f))
        IconButton(onClick = onBack, enabled = canGoBack) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.action_previous))
        }
        IconButton(onClick = onForward, enabled = canGoForward) {
            Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = stringResource(R.string.action_next))
        }
    }
}
