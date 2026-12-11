package app.etsprivate.mail

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.Base64
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.Forward
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.automirrored.outlined.ReplyAll
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.Cake
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Drafts
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.MoveToInbox
import androidx.compose.material.icons.outlined.Outbox
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Report
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.content.FileProvider
import app.etsprivate.R
import app.etsprivate.auth.MicrosoftOAuth
import app.etsprivate.auth.OAuthException
import app.etsprivate.auth.OAuthWebView
import app.etsprivate.auth.TokenSet
import app.etsprivate.auth.TokenStore
import app.etsprivate.cache.DiskCache
import app.etsprivate.cache.MemoryCache
import app.etsprivate.cache.loadCached
import app.etsprivate.cache.mapObjects
import app.etsprivate.cache.putOrBlank
import app.etsprivate.json.JSONArray
import app.etsprivate.json.JSONObject
import app.etsprivate.settings.LocaleHelper
import app.etsprivate.settings.MailSwipeAction
import app.etsprivate.settings.Settings
import app.etsprivate.ui.AppBottomSheet
import app.etsprivate.ui.AppFeedback
import app.etsprivate.ui.AppTopBar
import app.etsprivate.ui.CenteredMessage
import app.etsprivate.ui.ConfirmDialog
import app.etsprivate.ui.CopyableValue
import app.etsprivate.ui.FullScreenLoading
import app.etsprivate.ui.InAppBrowser
import app.etsprivate.ui.PreparingOverlay
import app.etsprivate.ui.ShareAsImage
import app.etsprivate.ui.SignInPrompt
import app.etsprivate.ui.ZoomableBox
import app.etsprivate.ui.bleed
import app.etsprivate.ui.rememberDelayedLoading
import app.etsprivate.ui.theme.AppShapes
import app.etsprivate.ui.theme.Spacing
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

fun installAndroidMail() {
    MailPlatform.htmlBody = { html, images, onLinkClick, visible -> AndroidHtmlBodyView(html, images, onLinkClick, visible) }
    MailPlatform.quotedMessage = { html, text, images, modifier -> AndroidQuotedMessage(html, text, images, modifier) }
    MailPlatform.attachmentPreview = { filename, mimeType, bytes, onBack -> AndroidAttachmentPreviewScreen(filename, mimeType, bytes, onBack) }
    MailPlatform.print = { context, title, html -> androidPrintMail(context, title, html) }
    MailPlatform.openWithSystemViewer = { context, filename, mimeType, bytes -> androidOpenWithSystemViewer(context, filename, mimeType, bytes) }
    MailPlatform.openLink = { context, url, openHere -> androidOpenLinkFromMail(context, url, openHere) }
    MailPlatform.htmlText = { html ->
        androidx.core.text.HtmlCompat.fromHtml(html, androidx.core.text.HtmlCompat.FROM_HTML_MODE_LEGACY).toString().trimEnd()
    }
    MailPlatform.htmlTextCompact = { html -> android.text.Html.fromHtml(html, android.text.Html.FROM_HTML_MODE_COMPACT).toString() }
    MailPlatform.saveToDownloads = { context, filename, type, bytes ->
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) null
        else AttachmentSaver.saveToDownloads(context, filename, type, bytes)
    }
    MailPlatform.filePicker = { onPicked ->
        val context = androidx.compose.ui.platform.LocalContext.current
        val scope = androidx.compose.runtime.rememberCoroutineScope()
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
        val file = app.etsprivate.ui.ShareAsImage.renderOrNull(context, html, name, images)
        if (file != null) app.etsprivate.ui.ShareAsImage.sharePng(context, file)
        file != null
    }
    MailPlatform.clearNotification = { context, uid -> MailSync.clearNotification(context, uid) }
}

private var printingView: android.webkit.WebView? = null

internal fun androidPrintMail(context: android.content.Context, title: String, html: String) {
    val view = android.webkit.WebView(context)
    printingView = view
    view.webViewClient = object : android.webkit.WebViewClient() {
        override fun onPageFinished(webView: android.webkit.WebView, url: String?) {
            var host: android.content.Context = context
            while (host !is android.app.Activity && host is android.content.ContextWrapper) host = host.baseContext
            val manager = host.getSystemService(android.content.Context.PRINT_SERVICE) as android.print.PrintManager
            manager.print(title, webView.createPrintDocumentAdapter(title), android.print.PrintAttributes.Builder().build())
            printingView = null
        }
    }
    view.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
}

internal fun androidOpenWithSystemViewer(context: android.content.Context, filename: String, mimeType: String, bytes: ByteArray) {
    val dir = File(context.cacheDir, "attachments").apply { mkdirs() }
    val file = File(dir, filename)
    file.writeBytes(bytes)
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, mimeType.ifBlank { "*/*" })
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, filename))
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
    MediaPlayerView(android.net.Uri.fromFile(file), null, mimeType, filename)
}

@Composable
internal fun MediaPlayerView(uri: android.net.Uri, headers: Map<String, String>?, mimeType: String, title: String) {
    val audio = mimeType.startsWith("audio/")
    var player by remember { mutableStateOf<android.widget.VideoView?>(null) }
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
                    android.widget.VideoView(viewContext).apply {
                        player = this
                        setOnPreparedListener {
                            duration = it.duration
                            ready = true
                            start()
                        }
                        setOnCompletionListener { playing = false }
                        setOnErrorListener { _, what, extra ->
                            android.util.Log.i("Preview", "media failed $mimeType what=$what extra=$extra")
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
    val context = LocalContext.current
    var pages by remember(bytes) { mutableStateOf<List<Bitmap>>(emptyList()) }
    var pageCount by remember(bytes) { mutableStateOf(0) }
    var failed by remember(bytes) { mutableStateOf(false) }

    LaunchedEffect(bytes) {
        val started = android.os.SystemClock.uptimeMillis()
        val ok = withContext(Dispatchers.IO) {
            runCatching {
                val file = File.createTempFile("preview", ".pdf", context.cacheDir)
                try {
                    file.writeBytes(bytes)
                    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                        PdfRenderer(pfd).use { renderer ->
                            withContext(Dispatchers.Main) { pageCount = renderer.pageCount }
                            for (index in 0 until renderer.pageCount) {
                                val bitmap = renderer.openPage(index).use { page ->
                                    Bitmap.createBitmap(page.width * 2, page.height * 2, Bitmap.Config.ARGB_8888).also {
                                        it.eraseColor(android.graphics.Color.WHITE)
                                        page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                    }
                                }
                                withContext(Dispatchers.Main) { pages = pages + bitmap }
                                if (index == 0) {
                                    android.util.Log.i("Preview", "first of ${renderer.pageCount} pages in ${android.os.SystemClock.uptimeMillis() - started}ms")
                                }
                            }
                        }
                    }
                } finally {
                    file.delete()
                }
            }.isSuccess
        }
        if (!ok && pages.isEmpty()) failed = true
    }
    when {
        failed -> Text(
            stringResource(R.string.file_preview_failed),
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(Spacing.double),
        )

        pages.isEmpty() -> if (rememberDelayedLoading(true)) FullScreenLoading()
        else -> Column(modifier = Modifier.fillMaxSize()) {
            val pager = androidx.compose.foundation.pager.rememberPagerState { maxOf(pageCount, pages.size) }
            val settle = androidx.compose.animation.core.spring(
                dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
                stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow,
                visibilityThreshold = 0.5f,
            )
            val fling = androidx.compose.foundation.pager.PagerDefaults.flingBehavior(
                state = pager,
                snapPositionalThreshold = 0.3f,
                snapAnimationSpec = settle,
            )
            androidx.compose.foundation.pager.VerticalPager(
                state = pager,
                flingBehavior = fling,
                beyondViewportPageCount = 1,
                modifier = Modifier.fillMaxWidth().weight(1f).background(MaterialTheme.colorScheme.surfaceContainerHighest),
                key = { it },
            ) { index ->
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    val page = pages.getOrNull(index)
                    if (page == null) {
                        CircularProgressIndicator()
                    } else {
                        ZoomableBox(modifier = Modifier.fillMaxSize()) {
                            Image(
                                page.asImageBitmap(),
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
            if (trimmed.startsWith("[")) app.etsprivate.json.JSONArray(trimmed).toString(2) else app.etsprivate.json.JSONObject(trimmed).toString(2)
        }.getOrDefault(raw)
    }
    val code = !mimeType.startsWith("text/plain") && !mimeType.startsWith("text/markdown")
    androidx.compose.foundation.text.selection.SelectionContainer(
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
) = object : android.webkit.WebViewClient() {
    override fun shouldOverrideUrlLoading(view: android.webkit.WebView?, request: android.webkit.WebResourceRequest?): Boolean {
        val url = request?.url?.toString() ?: return false
        onLinkClick(url)
        return true
    }

    override fun shouldInterceptRequest(view: android.webkit.WebView?, request: android.webkit.WebResourceRequest?): android.webkit.WebResourceResponse? {
        val url = request?.url?.toString() ?: return null
        if (!url.startsWith("cid:")) return null
        val image = inlineImages[url.removePrefix("cid:")] ?: return null
        val bytes = Base64.decode(image.base64, Base64.NO_WRAP)
        return android.webkit.WebResourceResponse(image.mimeType, "utf-8", java.io.ByteArrayInputStream(bytes))
    }

    override fun onPageFinished(view: android.webkit.WebView?, url: String?) {
        onFinished()
    }

    override fun onPageCommitVisible(view: android.webkit.WebView?, url: String?) {
        onFinished()
    }

    override fun onReceivedError(view: android.webkit.WebView?, request: android.webkit.WebResourceRequest?, error: android.webkit.WebResourceError?) {
        android.util.Log.w("MailBody", "error ${error?.errorCode} ${error?.description} ${request?.url?.toString()?.take(160)}")
    }

    override fun onReceivedHttpError(view: android.webkit.WebView?, request: android.webkit.WebResourceRequest?, errorResponse: android.webkit.WebResourceResponse?) {
        android.util.Log.w("MailBody", "http ${errorResponse?.statusCode} ${request?.url?.toString()?.take(160)}")
    }
}

private object MailDbg {
    private var nextScreen = 0
    fun nextScreenId() = ++nextScreen
    fun id(view: android.webkit.WebView?) =
        if (view == null) "none" else "v@" + Integer.toHexString(System.identityHashCode(view))
    fun log(screen: Int, what: String) {
        MailClock.mark("#$screen $what")
    }
    fun holder(what: String) {
        MailClock.mark("   holder: $what")
    }
}

private object LastRenderedBody {
    private var html: String? = null
    private var owner: android.app.Activity? = null
    private var view: android.webkit.WebView? = null

    private fun activityOf(context: android.content.Context): android.app.Activity? {
        var c: android.content.Context? = context
        while (c is android.content.ContextWrapper) {
            if (c is android.app.Activity) return c
            c = c.baseContext
        }
        return null
    }

    fun matches(context: android.content.Context, forHtml: String): Boolean {
        val result = view != null && html == forHtml && owner === activityOf(context)
        MailDbg.holder("matches=$result held=${MailDbg.id(view)} sameHtml=${html == forHtml} sameOwner=${owner === activityOf(context)}")
        return result
    }

    fun take(context: android.content.Context): android.webkit.WebView? {
        if (owner !== activityOf(context)) {
            clear()
            return null
        }

        val taken = view ?: run { MailDbg.holder("take -> empty"); return null }
        MailDbg.holder("take -> ${MailDbg.id(taken)} (parent=${taken.parent != null})")
        view = null
        html = null
        owner = null
        (taken.parent as? android.view.ViewGroup)?.removeView(taken)
        return taken
    }

    fun keep(context: android.content.Context, forHtml: String, webView: android.webkit.WebView) {
        (webView.parent as? android.view.ViewGroup)?.removeView(webView)
        if (view != null && view !== webView) {
            MailDbg.holder("keep ${MailDbg.id(webView)} REJECTED, slot has ${MailDbg.id(view)} -> destroying")
            webView.destroy()
            return
        }
        MailDbg.holder("keep ${MailDbg.id(webView)}")
        html = forHtml
        owner = activityOf(context)
        view = webView
    }

    fun clear() {
        MailDbg.holder("clear (held=${MailDbg.id(view)})")
        view?.takeIf { it.parent == null }?.destroy()
        view = null
        html = null
        owner = null
    }
}

@Composable
internal fun AndroidHtmlBodyView(
    html: String,
    inlineImages: Map<String, MailInlineImage>,
    onLinkClick: (String) -> Unit,

    visible: Boolean = true,
) {
    val screenId = remember { MailDbg.nextScreenId() }
    val wrapped = remember(html) { wrapEmailHtml(html) }
    MailDbg.log(screenId, "compose html=${html.length}/${wrapped.length} chars")
    val context = LocalContext.current

    val reusing = remember(wrapped) { LastRenderedBody.matches(context, wrapped) }
    remember(wrapped) { MailDbg.log(screenId, "reusing=$reusing") }

    val loadedHtml = remember(wrapped) {
        androidx.compose.runtime.mutableStateOf(if (reusing) wrapped else null)
    }
    var pageFinished by remember(html) { mutableStateOf(reusing) }
    var hasLoadedOnce by remember(html) { mutableStateOf(reusing) }

    var webView by remember { mutableStateOf<android.webkit.WebView?>(null) }
    val currentHtml by rememberUpdatedState(wrapped)
    DisposableEffect(Unit) {
        onDispose {
            MailDbg.log(screenId, "dispose, view=${MailDbg.id(webView)}")
            webView?.let { LastRenderedBody.keep(context, currentHtml, it) }
        }
    }
    LaunchedEffect(pageFinished) {
        if (pageFinished) {
            delay(180)
            hasLoadedOnce = true
            MailDbg.log(screenId, "revealed")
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
                LastRenderedBody.take(viewContext)?.also {
                    webView = it
                    MailDbg.log(screenId, "factory took ${MailDbg.id(it)}")
                } ?: android.webkit.WebView(viewContext).apply {
                    webView = this
                    MailDbg.log(screenId, "factory CREATED ${MailDbg.id(this)}")

                    layoutParams = android.view.ViewGroup.LayoutParams(
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    setBackgroundColor(android.graphics.Color.WHITE)
                    settings.javaScriptEnabled = false

                    settings.setSupportMultipleWindows(true)
                    webChromeClient = object : android.webkit.WebChromeClient() {
                        override fun onCreateWindow(
                            view: android.webkit.WebView?,
                            isDialog: Boolean,
                            isUserGesture: Boolean,
                            resultMsg: android.os.Message?,
                        ): Boolean {
                            val here = view ?: return false
                            val transport = resultMsg?.obj as? android.webkit.WebView.WebViewTransport ?: return false

                            val popup = android.webkit.WebView(here.context)
                            var handed = false
                            fun handOver(target: String?) {
                                if (handed || target.isNullOrBlank() || target == "about:blank") return
                                handed = true
                                onLinkClick(target)
                                popup.post { popup.destroy() }
                            }
                            popup.webViewClient = object : android.webkit.WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    v: android.webkit.WebView?,
                                    request: android.webkit.WebResourceRequest?,
                                ): Boolean {
                                    handOver(request?.url?.toString())
                                    return true
                                }

                                override fun onPageStarted(v: android.webkit.WebView?, pageUrl: String?, favicon: android.graphics.Bitmap?) {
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
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                        @Suppress("DEPRECATION")
                        settings.forceDark = android.webkit.WebSettings.FORCE_DARK_OFF
                    }
                    loadedHtml.value = wrapped
                    tag = wrapped
                    post {
                        MailDbg.log(screenId, "factory load runs, stillWanted=${tag == wrapped}")
                        if (tag == wrapped) loadDataWithBaseURL(null, wrapped, "text/html", "utf-8", null)
                    }
                }
            },

            update = { view ->
                view.visibility = if (visible) android.view.View.VISIBLE else android.view.View.INVISIBLE

                view.webViewClient = bodyWebViewClient(inlineImages, onLinkClick) {
                    pageFinished = true
                }
                MailDbg.log(screenId, "update on ${MailDbg.id(view)} needsLoad=${loadedHtml.value != wrapped} visible=$visible")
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

internal fun androidOpenLinkFromMail(context: android.content.Context, url: String, openHere: (String) -> Unit) {
    val uri = android.net.Uri.parse(url)
    val host = uri.host.orEmpty().lowercase()
    val ets = host == "etsmtl.ca" || host.endsWith(".etsmtl.ca")
    val web = uri.scheme.equals("http", ignoreCase = true) || uri.scheme.equals("https", ignoreCase = true)
    if (web && ets) {
        openHere(url)
        return
    }
    val opened = runCatching {
        context.startActivity(
            android.content.Intent(android.content.Intent.ACTION_VIEW, uri).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.isSuccess

    if (!opened && web) openHere(url)
}

internal fun androidReadAttachment(context: Context, uri: Uri): OutgoingAttachment? = runCatching {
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
        wrapEmailHtml(html ?: "<pre style=\"white-space:pre-wrap;font-family:inherit\">${escapeHtml(text)}</pre>")
    }
    Row(modifier = modifier.height(height)) {
        Box(
            modifier = Modifier
                .padding(start = 16.dp, top = Spacing.half, bottom = Spacing.half)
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
                    webViewClient = object : android.webkit.WebViewClient() {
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
                            request: android.webkit.WebResourceRequest?,
                        ): android.webkit.WebResourceResponse? {
                            val url = request?.url?.toString() ?: return null
                            if (!url.startsWith("cid:")) return null
                            val image = images[url.removePrefix("cid:")] ?: return null
                            val bytes = android.util.Base64.decode(image.base64, android.util.Base64.NO_WRAP)
                            return android.webkit.WebResourceResponse(
                                image.mimeType,
                                "utf-8",
                                java.io.ByteArrayInputStream(bytes),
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
