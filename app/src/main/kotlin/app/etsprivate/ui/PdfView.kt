package app.etsprivate.ui

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import app.etsprivate.res.R
import app.etsprivate.res.stringResource
import app.etsprivate.ui.theme.Spacing
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.withContext

class PdfPages internal constructor(private val file: File) : AutoCloseable {
    private val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer = try {
        PdfRenderer(descriptor)
    } catch (e: Exception) {
        descriptor.close()
        throw e
    }
    private var closed = false
    val pageCount: Int = renderer.pageCount

    val ratio: Float = if (pageCount == 0) 1f else renderer.openPage(0).use { it.width.toFloat() / it.height }

    @Synchronized
    fun page(index: Int): ImageBitmap? {
        if (closed) return null
        return runCatching {
            renderer.openPage(index).use { page ->
                val scale = minOf(2f, 3_000f / maxOf(page.width, page.height))
                Bitmap.createBitmap((page.width * scale).toInt(), (page.height * scale).toInt(), Bitmap.Config.ARGB_8888).also {
                    it.eraseColor(android.graphics.Color.WHITE)
                    page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                }.asImageBitmap()
            }
        }.getOrNull()
    }

    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        runCatching { renderer.close() }
        runCatching { descriptor.close() }
        file.delete()
    }
}

@Composable
fun rememberPdf(bytes: ByteArray): Result<PdfPages>? {
    val context = LocalContext.current
    var opened by remember(bytes) { mutableStateOf<Result<PdfPages>?>(null) }
    LaunchedEffect(bytes) {
        var pages: PdfPages? = null
        try {
            opened = withContext(Dispatchers.IO) {
                runCatching {
                    val file = File.createTempFile("document", ".pdf", context.cacheDir)
                    try {
                        file.writeBytes(bytes)
                        PdfPages(file).also { pages = it }
                    } catch (e: Exception) {
                        file.delete()
                        throw e
                    }
                }
            }
            awaitCancellation()
        } finally {
            withContext(NonCancellable + Dispatchers.IO) { pages?.close() }
        }
    }
    return opened
}

@Composable
fun rememberPdfPage(pdf: PdfPages, index: Int): ImageBitmap? {
    val page by produceState<ImageBitmap?>(null, pdf, index) {
        value = withContext(Dispatchers.IO) { pdf.page(index) }
    }
    return page
}

@Composable
fun PdfView(bytes: ByteArray, modifier: Modifier = Modifier) {
    val opened = rememberPdf(bytes)
    val pdf = opened?.getOrNull()
    when {
        opened?.isFailure == true -> Text(
            stringResource(R.string.mail_attachment_save_failed),
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(Spacing.double),
        )
        pdf == null -> FullScreenLoading()
        else -> ZoomableBox(modifier = modifier.fillMaxSize().background(Color.Black)) {
            LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                items(pdf.pageCount) { index ->
                    val page = rememberPdfPage(pdf, index)
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.half)) {
                        if (page == null) {
                            Box(modifier = Modifier.fillMaxWidth().aspectRatio(pdf.ratio))
                        } else {
                            Image(page, contentDescription = null, modifier = Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
                        }
                    }
                }
            }
        }
    }
}
