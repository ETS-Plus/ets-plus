package app.etsprivate.mail

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ContentResolver
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.Message
import android.print.PrintAttributes
import android.print.PrintManager
import android.provider.OpenableColumns
import android.text.Html
import android.util.Base64
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.core.text.HtmlCompat
import app.etsprivate.json.JSONArray
import app.etsprivate.json.JSONObject
import app.etsprivate.res.R
import app.etsprivate.res.getString
import app.etsprivate.res.stringResource
import app.etsprivate.ui.AppFeedback
import app.etsprivate.ui.AppTopBar
import app.etsprivate.ui.FullScreenLoading
import app.etsprivate.ui.InAppBrowser
import app.etsprivate.ui.ShareAsImage
import app.etsprivate.ui.ZoomableBox
import app.etsprivate.ui.rememberDelayedLoading
import app.etsprivate.ui.rememberPdf
import app.etsprivate.ui.rememberPdfPage
import app.etsprivate.ui.sharePicture
import app.etsprivate.ui.theme.Spacing
import java.io.ByteArrayInputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun installAndroidMail() {
    MailPlatform.htmlBody = { html, pictures, images, onLinkClick, visible -> AndroidHtmlBodyView(html, pictures, images, onLinkClick, visible) }
    MailPlatform.quotedMessage = { html, text, images, modifier -> AndroidQuotedMessage(html, text, images, modifier) }
    MailPlatform.attachmentPreview = { filename, mimeType, bytes, onBack -> AndroidAttachmentPreviewScreen(filename, mimeType, bytes, onBack) }
    MailPlatform.print = { context, title, html -> androidPrintMail(context, title, html) }
    MailPlatform.openWithSystemViewer = { context, filename, mimeType, bytes -> androidOpenWithSystemViewer(context, filename, mimeType, bytes) }
    MailPlatform.openLink = { context, url, openHere -> androidOpenLinkFromMail(context, url, openHere) }
    MailPlatform.htmlText = { html ->
        HtmlCompat.fromHtml(html, HtmlCompat.FROM_HTML_MODE_LEGACY).toString().trimEnd()
    }
    MailPlatform.htmlTextCompact = { html -> Html.fromHtml(html, Html.FROM_HTML_MODE_COMPACT).toString() }
    MailPlatform.saveFile = { context, filename, type, bytes ->
        when {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q -> Saved.NEEDS_ANDROID_10
            AttachmentSaver.saveToDownloads(context, filename, type, bytes) -> Saved.DONE
            else -> Saved.FAILED
        }
    }
    MailPlatform.filePicker = { onPicked ->
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
            if (uris.isEmpty()) return@rememberLauncherForActivityResult
            scope.launch {
                val picked = withContext(Dispatchers.IO) { uris.mapNotNull { androidReadAttachment(context, it) } }
                onPicked(picked)
            }
        }
        val pick: () -> Unit = { launcher.launch("*/*") }
        pick
    }
    MailPlatform.shareHtmlPicture = { context, html, name, images ->
        val picture = ShareAsImage.renderOrNull(context, html, images)
        picture != null && sharePicture(context, picture.asImageBitmap(), name)
    }
    MailPlatform.clearNotification = { context, uid -> MailSync.clearNotification(context, uid) }
}

private var printingView: WebView? = null

internal fun androidPrintMail(context: Context, title: String, html: String) {
    val view = WebView(context)
    printingView = view
    view.webViewClient = object : WebViewClient() {
        override fun onPageFinished(webView: WebView, url: String?) {
            var host: Context = context
            while (host !is Activity && host is ContextWrapper) host = host.baseContext
            val manager = host.getSystemService(Context.PRINT_SERVICE) as PrintManager
            manager.print(title, webView.createPrintDocumentAdapter(title), PrintAttributes.Builder().build())
            printingView = null
        }
    }
    view.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
}

internal fun androidOpenWithSystemViewer(context: Context, filename: String, mimeType: String, bytes: ByteArray): Boolean {
    val dir = File(context.cacheDir, "attachments").apply { mkdirs() }

    val file = File(dir, File(filename).name)
    file.writeBytes(bytes)
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, mimeType.ifBlank { "*/*" })
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    return try {
        context.startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        false
    }
}

@Composable
internal fun AndroidAttachmentPreviewScreen(filename: String, mimeType: String, bytes: ByteArray, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val savedMessage = stringResource(R.string.mail_attachment_saved)
    val saveFailedMessage = stringResource(R.string.mail_attachment_save_failed)
    val openLabel = stringResource(R.string.action_open)
    val scope = rememberCoroutineScope()

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        AppTopBar(title = filename, onBack = onBack, actions = {
            IconButton(onClick = {
                scope.launch {
                    val saved = withContext(Dispatchers.IO) { AttachmentSaver.save(context, filename, mimeType, bytes) }

                    if (saved != null) {
                        AppFeedback.show(savedMessage, openLabel) { AttachmentSaver.open(context, saved, mimeType) }
                    } else {
                        AppFeedback.show(saveFailedMessage)
                    }
                }
            }) {
                Icon(Icons.Outlined.Download, contentDescription = stringResource(R.string.mail_attachment_saved))
            }
        })
        Box(modifier = Modifier.fillMaxSize().weight(1f)) {
            when {
                mimeType == "application/pdf" -> PdfPreview(bytes)
                isMedia(mimeType) -> MediaPreview(filename, mimeType, bytes)
                isText(mimeType) -> TextPreview(filename, mimeType, bytes)
                else -> ImagePreview(bytes)
            }
        }
    }
}

@Composable
private fun MediaPreview(filename: String, mimeType: String, bytes: ByteArray) {
    val context = LocalContext.current
    val file = remember(bytes) {
        val extension = filename.substringAfterLast('.', "").takeIf { it.isNotBlank() }?.let { ".$it" } ?: ""
        File.createTempFile("media", extension, context.cacheDir).apply { writeBytes(bytes) }
    }
    DisposableEffect(file) { onDispose { file.delete() } }
    MediaPlayerView(Uri.fromFile(file), null, mimeType, filename)
}

@Composable
internal fun MediaPlayerView(uri: Uri, headers: Map<String, String>?, mimeType: String, title: String) {
    val audio = mimeType.startsWith("audio/")
    var player by remember { mutableStateOf<VideoView?>(null) }
    var ready by remember(uri) { mutableStateOf(false) }
    var playing by remember(uri) { mutableStateOf(false) }
    var failed by remember(uri) { mutableStateOf(false) }
    var position by remember(uri) { mutableStateOf(0) }
    var duration by remember(uri) { mutableStateOf(0) }
    var dragging by remember(uri) { mutableStateOf<Float?>(null) }
    LaunchedEffect(player, ready) {
        val view = player ?: return@LaunchedEffect
        while (ready) {
            if (dragging == null) position = view.currentPosition
            playing = view.isPlaying
            delay(250)
        }
    }
    DisposableEffect(Unit) { onDispose { player?.stopPlayback() } }

    Column(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { viewContext ->
                    VideoView(viewContext).apply {
                        player = this
                        setOnPreparedListener {
                            duration = it.duration
                            ready = true
                            start()
                        }
                        setOnCompletionListener { playing = false }
                        setOnErrorListener { _, what, extra ->
                            Log.i("Preview", "media failed $mimeType what=$what extra=$extra")
                            failed = true
                            true
                        }
                        setVideoURI(uri, headers)
                    }
                },
            )
            when {
                failed -> Text(stringResource(R.string.file_preview_failed), color = Color.White, modifier = Modifier.padding(Spacing.double))

                audio -> Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(Spacing.double)) {
                    Icon(Icons.Outlined.Audiotrack, contentDescription = null, tint = Color.White, modifier = Modifier.size(64.dp))
                    Text(title, color = Color.White, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = Spacing.default))
                }
                !ready -> CircularProgressIndicator(color = Color.White)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.default, vertical = Spacing.half),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                enabled = ready,
                onClick = {
                    val view = player ?: return@IconButton
                    if (view.isPlaying) view.pause() else view.start()
                    playing = view.isPlaying
                },
            ) {
                Icon(
                    if (playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                    contentDescription = stringResource(if (playing) R.string.media_pause else R.string.media_play),
                    tint = Color.White,
                )
            }
            Slider(
                value = dragging ?: position.toFloat(),
                valueRange = 0f..duration.coerceAtLeast(1).toFloat(),
                enabled = ready && duration > 0,
                onValueChange = { dragging = it },
                onValueChangeFinished = {
                    dragging?.let { player?.seekTo(it.toInt()); position = it.toInt() }
                    dragging = null
                },
                modifier = Modifier.weight(1f).padding(horizontal = Spacing.half),
            )
            Text(
                "${mediaTime((dragging ?: position.toFloat()).toInt())} / ${mediaTime(duration)}",
                color = Color.White,
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

private fun mediaTime(millis: Int): String {
    val seconds = (millis / 1000).coerceAtLeast(0)
    return if (seconds >= 3600) {
        "%d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60)
    } else {
        "%d:%02d".format(seconds / 60, seconds % 60)
    }
}

@Composable
private fun ImagePreview(bytes: ByteArray) {
    val bitmap = remember(bytes) { runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull() }
    Box(modifier = Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        if (bitmap != null) {
            ZoomableBox(modifier = Modifier.fillMaxSize()) {
                Image(bitmap, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            }
        } else {
            CircularProgressIndicator()
        }
    }
}

@Composable
private fun PdfPreview(bytes: ByteArray) {
    val opened = rememberPdf(bytes)
    val pdf = opened?.getOrNull()
    when {
        opened?.isFailure == true -> Text(
            stringResource(R.string.file_preview_failed),
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(Spacing.double),
        )
        pdf == null -> if (rememberDelayedLoading(true)) FullScreenLoading()
        else -> Column(modifier = Modifier.fillMaxSize()) {
            val pager = androidx.compose.foundation.pager.rememberPagerState { pdf.pageCount }
            val settle = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow,
                visibilityThreshold = 0.5f,
            )
            val fling = PagerDefaults.flingBehavior(
                state = pager,
                snapPositionalThreshold = 0.3f,
                snapAnimationSpec = settle,
            )
            VerticalPager(
                state = pager,
                flingBehavior = fling,
                beyondViewportPageCount = 1,
                modifier = Modifier.fillMaxWidth().weight(1f).background(MaterialTheme.colorScheme.surfaceContainerHighest),
                key = { it },
            ) { index ->
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    val page = rememberPdfPage(pdf, index)
                    if (page == null) {
                        CircularProgressIndicator()
                    } else {
                        ZoomableBox(modifier = Modifier.fillMaxSize()) {
                            Image(
                                page,
                                contentDescription = null,
                                modifier = Modifier.fillMaxWidth().align(Alignment.Center),
                                contentScale = ContentScale.FillWidth,
                            )
                        }
                    }
                }
            }
            if (pager.pageCount > 1) {
                val scope = rememberCoroutineScope()
                PageBar(
                    page = pager.currentPage + 1,
                    total = pager.pageCount,
                    onPrevious = { scope.launch { pager.animateScrollToPage(pager.currentPage - 1, animationSpec = settle) } },
                    onNext = { scope.launch { pager.animateScrollToPage(pager.currentPage + 1, animationSpec = settle) } },
                )
            }
        }
    }
}

@Composable
private fun PageBar(page: Int, total: Int, onPrevious: () -> Unit, onNext: () -> Unit) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.half),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "$page / $total",
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(horizontal = Spacing.oneHalf),
        )
        Spacer(modifier = Modifier.weight(1f))
        IconButton(onClick = onPrevious, enabled = page > 1) {
            Icon(Icons.Outlined.KeyboardArrowUp, contentDescription = stringResource(R.string.action_previous))
        }
        IconButton(onClick = onNext, enabled = page < total) {
            Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = stringResource(R.string.action_next))
        }
    }
}

@Composable
private fun TextPreview(filename: String, mimeType: String, bytes: ByteArray) {
    val text = remember(bytes) {
        val raw = String(bytes, Charsets.UTF_8).removePrefix("\uFEFF")
        val json = mimeType.endsWith("json") || filename.endsWith(".json", ignoreCase = true)
        if (!json) raw else runCatching {
            val trimmed = raw.trim()
            if (trimmed.startsWith("[")) JSONArray(trimmed).toString(2) else JSONObject(trimmed).toString(2)
        }.getOrDefault(raw)
    }
    val code = !mimeType.startsWith("text/plain") && !mimeType.startsWith("text/markdown")
    SelectionContainer(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = if (code) FontFamily.Monospace else null,
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.double),
        )
    }
}

private fun bodyWebViewClient(
    inlineImages: Map<String, MailInlineImage>,
    onLinkClick: (String) -> Unit,
    onFinished: () -> Unit,
) = object : WebViewClient() {
    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
        val url = request?.url?.toString() ?: return false

        if (request.hasGesture()) onLinkClick(url)
        return true
    }

    override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
        val url = request?.url?.toString() ?: return null
        if (!url.startsWith("cid:")) return null
        val image = inlineImages[url.removePrefix("cid:")] ?: return null
        val bytes = Base64.decode(image.base64, Base64.NO_WRAP)
        return WebResourceResponse(image.mimeType, "utf-8", ByteArrayInputStream(bytes))
    }

    override fun onPageFinished(view: WebView?, url: String?) {
        onFinished()
    }

    override fun onPageCommitVisible(view: WebView?, url: String?) {
        onFinished()
    }

    override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
        Log.w("MailBody", "error ${error?.errorCode} ${error?.description} ${request?.url?.toString()?.substringBefore('?')?.take(160)}")
    }

    override fun onReceivedHttpError(view: WebView?, request: WebResourceRequest?, errorResponse: WebResourceResponse?) {
        Log.w("MailBody", "http ${errorResponse?.statusCode} ${request?.url?.toString()?.substringBefore('?')?.take(160)}")
    }
}

private object LastRenderedBody {
    private var html: String? = null
    private var owner: Activity? = null
    private var view: WebView? = null

    private fun activityOf(context: Context): Activity? {
        var c: Context? = context
        while (c is ContextWrapper) {
            if (c is Activity) return c
            c = c.baseContext
        }
        return null
    }

    fun matches(context: Context, forHtml: String): Boolean {
        return view != null && html == forHtml && owner === activityOf(context)
    }

    fun take(context: Context): WebView? {
        if (owner !== activityOf(context)) {
            clear()
            return null
        }

        val taken = view ?: return null
        view = null
        html = null
        owner = null
        (taken.parent as? ViewGroup)?.removeView(taken)
        return taken
    }

    fun keep(context: Context, forHtml: String, webView: WebView) {
        (webView.parent as? ViewGroup)?.removeView(webView)
        if (view != null && view !== webView) {
            webView.destroy()
            return
        }
        html = forHtml
        owner = activityOf(context)
        view = webView
    }

    fun clear() {
        view?.takeIf { it.parent == null }?.destroy()
        view = null
        html = null
        owner = null
    }
}

@Composable
internal fun AndroidHtmlBodyView(
    html: String,
    pictures: Boolean,
    inlineImages: Map<String, MailInlineImage>,
    onLinkClick: (String) -> Unit,

    visible: Boolean = true,
) {
    val wrapped = remember(html, pictures) { wrapEmailHtml(html, pictures) }
    val context = LocalContext.current

    val reusing = remember(wrapped) { LastRenderedBody.matches(context, wrapped) }

    val loadedHtml = remember(wrapped) {
        mutableStateOf(if (reusing) wrapped else null)
    }
    var pageFinished by remember(html) { mutableStateOf(reusing) }
    var hasLoadedOnce by remember(html) { mutableStateOf(reusing) }

    var webView by remember { mutableStateOf<WebView?>(null) }
    val currentHtml by rememberUpdatedState(wrapped)
    DisposableEffect(Unit) {
        onDispose {
            webView?.let { LastRenderedBody.keep(context, currentHtml, it) }
        }
    }
    LaunchedEffect(pageFinished) {
        if (pageFinished) {
            delay(180)
            hasLoadedOnce = true
        }
    }

    val revealAlpha = if (hasLoadedOnce) 1f else 0f
    val showLoading = rememberDelayedLoading(!hasLoadedOnce)
    Box(modifier = Modifier.fillMaxSize().background(Color.White)) {
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = Spacing.quarter, vertical = Spacing.half)
                .alpha(revealAlpha),
            factory = { viewContext ->
                LastRenderedBody.take(viewContext)?.also { webView = it } ?: WebView(viewContext).apply {
                    webView = this

                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    setBackgroundColor(android.graphics.Color.WHITE)
                    settings.javaScriptEnabled = false

                    settings.setSupportMultipleWindows(true)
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
                                onLinkClick(target)
                                popup.post { popup.destroy() }
                            }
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
                    }
                    settings.useWideViewPort = true
                    settings.loadWithOverviewMode = true
                    settings.setSupportZoom(true)
                    settings.builtInZoomControls = true
                    settings.displayZoomControls = false
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        @Suppress("DEPRECATION")
                        settings.forceDark = WebSettings.FORCE_DARK_OFF
                    }
                    loadedHtml.value = wrapped
                    tag = wrapped
                    post {
                        if (tag == wrapped) loadDataWithBaseURL(null, wrapped, "text/html", "utf-8", null)
                    }
                }
            },

            update = { view ->
                view.visibility = if (visible) View.VISIBLE else View.INVISIBLE

                view.webViewClient = bodyWebViewClient(inlineImages, onLinkClick) {
                    pageFinished = true
                }
                if (loadedHtml.value != wrapped) {
                    loadedHtml.value = wrapped

                    view.post {
                        view.loadDataWithBaseURL(null, wrapped, "text/html", "utf-8", null)
                    }
                }
            },
        )
        if (showLoading) {
            FullScreenLoading(modifier = Modifier.background(Color.White), onLightBackground = true)
        }
    }
}

internal fun androidOpenLinkFromMail(context: Context, url: String, openHere: (String) -> Unit) {
    val uri = Uri.parse(url)
    val host = uri.host.orEmpty().lowercase()
    val ets = host == "etsmtl.ca" || host.endsWith(".etsmtl.ca")
    val web = uri.scheme.equals("http", ignoreCase = true) || uri.scheme.equals("https", ignoreCase = true)
    if (web && ets) {
        openHere(url)
        return
    }
    val opened = runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.isSuccess

    if (!opened && web) openHere(url)
}

internal fun androidReadAttachment(context: Context, uri: Uri): OutgoingAttachment? = runCatching {
    if (uri.scheme != ContentResolver.SCHEME_CONTENT) return null
    val resolver = context.contentResolver
    val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
    val mimeType = resolver.getType(uri) ?: "application/octet-stream"
    var filename = "attachment"
    resolver.query(uri, null, null, null, null)?.use { cursor ->
        val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (nameIndex >= 0 && cursor.moveToFirst()) filename = cursor.getString(nameIndex)
    }
    OutgoingAttachment(filename, mimeType, bytes)
}.getOrNull()

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun AndroidQuotedMessage(
    html: String?,
    text: String,
    images: Map<String, MailInlineImage>,
    modifier: Modifier = Modifier,
) {
    var height by remember(html, text) { mutableStateOf(240.dp) }

    val nestedScroll = rememberNestedScrollInteropConnection()

    val document = remember(html, text) {
        wrapEmailHtml(html ?: "<pre style=\"white-space:pre-wrap;font-family:inherit\">${escapeHtml(text)}</pre>", pictures = true)
    }
    Row(modifier = modifier.height(height)) {
        Box(
            modifier = Modifier
                .padding(start = Spacing.oneHalf, top = Spacing.half, bottom = Spacing.half)
                .width(3.dp)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.outlineVariant),
        )
        AndroidView(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(start = Spacing.default)
                .nestedScroll(nestedScroll),
            factory = { context ->
                WebView(context).apply {
                    setBackgroundColor(android.graphics.Color.WHITE)
                    settings.javaScriptEnabled = false
                    settings.useWideViewPort = true
                    settings.loadWithOverviewMode = true
                    isVerticalScrollBarEnabled = false
                    isNestedScrollingEnabled = true
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?) = true

                        override fun onPageFinished(view: WebView?, url: String?) {
                            listOf(0L, 250L, 800L).forEach { delay ->
                                view?.postDelayed({
                                    val measured = view.contentHeight
                                    if (measured > 0) height = maxOf(height, (measured + 16).dp)
                                }, delay)
                            }
                        }

                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): WebResourceResponse? {
                            val url = request?.url?.toString() ?: return null
                            if (!url.startsWith("cid:")) return null
                            val image = images[url.removePrefix("cid:")] ?: return null
                            val bytes = Base64.decode(image.base64, Base64.NO_WRAP)
                            return WebResourceResponse(
                                image.mimeType,
                                "utf-8",
                                ByteArrayInputStream(bytes),
                            )
                        }
                    }
                }
            },
            update = { view ->
                if (view.tag != document) {
                    view.tag = document
                    view.loadDataWithBaseURL(null, document, "text/html", "UTF-8", null)
                }
            },
        )
    }
}
