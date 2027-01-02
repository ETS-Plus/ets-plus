package app.etsprivate.ui

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import app.etsprivate.platform.PlatformContext
import app.etsprivate.ui.platform.shareFile
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

actual suspend fun sharePicture(context: PlatformContext, image: ImageBitmap, name: String): Boolean {
    val png = runCatching {
        Image.makeFromBitmap(image.asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)?.bytes
    }.getOrNull() ?: return false
    shareFile(context, "$name.png", "image/png", png)
    return true
}
