package app.etsprivate.ui.platform

import androidx.compose.runtime.Composable
import app.etsprivate.platform.IosContext
import app.etsprivate.platform.PlatformContext
import app.etsprivate.platform.Storage
import app.etsprivate.platform.joinPath
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSURL
import platform.Foundation.create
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

private fun present(items: List<Any>) {
    val controller = UIActivityViewController(items, null)
    val top = topController() ?: return

    controller.popoverPresentationController?.sourceView = top.view
    top.presentViewController(controller, animated = true, completion = null)
}

actual fun shareText(context: PlatformContext, text: String, subject: String?) = present(listOf(text))

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
actual fun shareFile(context: PlatformContext, filename: String, mimeType: String, bytes: ByteArray) {
    val path = joinPath(joinPath(Storage.cacheDir(), "shared"), filename)
    Storage.write(path, "")
    val data = bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong()) }
    data.writeToFile(path, atomically = true)
    present(listOf(NSURL.fileURLWithPath(path)))
}

actual fun composeMailTo(context: PlatformContext, address: String) = openUrl(context, "mailto:$address")

@Composable
actual fun windowContext(): PlatformContext = IosContext
