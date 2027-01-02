package app.etsprivate.ui.platform

import androidx.compose.runtime.Composable
import app.etsprivate.ios.toNSData
import app.etsprivate.platform.IosContext
import app.etsprivate.platform.PlatformContext
import app.etsprivate.platform.Storage
import app.etsprivate.platform.joinPath
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSURL
import platform.Foundation.writeToFile
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIViewController
import platform.UIKit.UIWindowScene
import platform.UIKit.popoverPresentationController

@Composable
actual fun platformContext(): PlatformContext = IosContext

actual fun openUrl(context: PlatformContext, url: String) {
    val u = NSURL.URLWithString(url) ?: return
    UIApplication.sharedApplication.openURL(u, emptyMap<Any?, Any?>(), null)
}

private fun topController(): UIViewController? {
    val scene = UIApplication.sharedApplication.connectedScenes.firstOrNull { it is UIWindowScene } as? UIWindowScene
    var top = scene?.keyWindow?.rootViewController
    while (top?.presentedViewController != null) top = top.presentedViewController
    return top
}

internal fun present(page: UIViewController): Boolean {
    val top = topController() ?: return false

    page.popoverPresentationController?.sourceView = top.view
    top.presentViewController(page, animated = true, completion = null)
    return true
}

private fun share(item: Any) { present(UIActivityViewController(listOf(item), null)) }

actual fun shareText(context: PlatformContext, text: String, subject: String?) = share(text)

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
actual fun shareFile(context: PlatformContext, filename: String, mimeType: String, bytes: ByteArray) {
    temporaryFile(filename, bytes)?.let { share(it) }
}

internal fun temporaryPath(filename: String): String {
    val path = joinPath(joinPath(Storage.cacheDir(), "shared"), filename.substringAfterLast('/').ifBlank { "file" })
    Storage.write(path, "")
    Storage.delete(path)
    return path
}

internal fun temporaryFile(filename: String, bytes: ByteArray): NSURL? {
    val path = temporaryPath(filename)
    return if (bytes.toNSData().writeToFile(path, atomically = true)) NSURL.fileURLWithPath(path) else null
}

actual fun composeMailTo(context: PlatformContext, address: String) = openUrl(context, "mailto:$address")

@Composable
actual fun windowContext(): PlatformContext = IosContext
