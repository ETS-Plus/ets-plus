package app.etsprivate.ui

import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.content.FileProvider
import app.etsprivate.platform.PlatformContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

actual suspend fun sharePicture(context: PlatformContext, image: ImageBitmap, name: String): Boolean {
    val file = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = image.asAndroidBitmap()

            val plain = if (bitmap.config == Bitmap.Config.HARDWARE) bitmap.copy(Bitmap.Config.ARGB_8888, false) else bitmap
            val directory = File(context.cacheDir, "shared").apply { mkdirs() }
            File(directory, "$name.png").also { f -> f.outputStream().use { plain.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        }.getOrNull()
    } ?: return false
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, null))
    return true
}
