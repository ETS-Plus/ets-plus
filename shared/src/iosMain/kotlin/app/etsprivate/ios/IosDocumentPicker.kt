package app.etsprivate.ios

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import app.etsprivate.mail.OutgoingAttachment
import app.etsprivate.mail.fileType
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSURL
import platform.Foundation.dataWithContentsOfURL
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIWindowScene
import platform.UniformTypeIdentifiers.UTTypeItem
import platform.darwin.NSObject
import platform.posix.memcpy

private class PickerDelegate(var onPicked: (List<OutgoingAttachment>) -> Unit) : NSObject(), UIDocumentPickerDelegateProtocol {
    override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
        onPicked(didPickDocumentsAtURLs.mapNotNull { (it as? NSURL)?.let(::read) })
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun read(url: NSURL): OutgoingAttachment? {
    val access = url.startAccessingSecurityScopedResource()
    try {
        val data = NSData.dataWithContentsOfURL(url) ?: return null
        val bytes = ByteArray(data.length.toInt())
        if (bytes.isNotEmpty()) bytes.usePinned { memcpy(it.addressOf(0), data.bytes, data.length) }
        val name = url.lastPathComponent ?: "attachment"
        return OutgoingAttachment(name, fileType(name, null), bytes)
    } finally {
        if (access) url.stopAccessingSecurityScopedResource()
    }
}

@Composable
fun rememberDocumentPicker(onPicked: (List<OutgoingAttachment>) -> Unit): () -> Unit {
    val latest = rememberUpdatedState(onPicked)
    val delegate = remember { PickerDelegate { latest.value(it) } }
    return remember {
        {
            val picker = UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeItem), asCopy = true).apply {
                allowsMultipleSelection = true
                this.delegate = delegate
            }
            val scene = UIApplication.sharedApplication.connectedScenes.firstOrNull { it is UIWindowScene } as? UIWindowScene
            var top = scene?.keyWindow?.rootViewController
            while (top?.presentedViewController != null) top = top.presentedViewController
            top?.presentViewController(picker, animated = true, completion = null)
        }
    }
}
