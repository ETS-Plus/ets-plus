package app.etsprivate.ios

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import app.etsprivate.AppShell
import app.etsprivate.NotificationTarget
import app.etsprivate.mail.ComposeDraft
import app.etsprivate.mail.OutgoingAttachment
import app.etsprivate.mail.Saved
import app.etsprivate.mail.fileType
import app.etsprivate.res.R
import app.etsprivate.ui.AppFeedback
import app.etsprivate.ui.platform.present
import app.etsprivate.ui.platform.temporaryFile
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.Foundation.NSData
import platform.Foundation.NSURL
import platform.Foundation.dataWithContentsOfURL
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UniformTypeIdentifiers.UTTypeItem
import platform.darwin.NSObject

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
        val name = url.lastPathComponent ?: "attachment"
        return OutgoingAttachment(name, fileType(name, null), data.toByteArray())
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
            present(UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeItem), asCopy = true).apply {
                allowsMultipleSelection = true
                this.delegate = delegate
            })
        }
    }
}

private class SaveDelegate(val onDone: (Saved) -> Unit) : NSObject(), UIDocumentPickerDelegateProtocol {
    override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) = onDone(Saved.DONE)
    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) = onDone(Saved.CANCELLED)
}

suspend fun saveToFiles(filename: String, bytes: ByteArray): Saved = withContext(Dispatchers.Main) {
    val url = temporaryFile(filename, bytes) ?: return@withContext Saved.FAILED
    val done = CompletableDeferred<Saved>()
    val delegate = SaveDelegate { done.complete(it) }
    val picker = UIDocumentPickerViewController(forExportingURLs = listOf(url), asCopy = true)
    picker.delegate = delegate
    present(picker)

    done.await().also { picker.delegate = null; delegate.hashCode() }
}

fun openShared(url: NSURL) {
    val file = read(url)
    if (file == null) return AppFeedback.show(R.string.share_target_unreadable.text)
    AppShell.pendingShare = ComposeDraft(sharedAttachments = listOf(file))
    IosPending.target = NotificationTarget(tab = NotificationTarget.TAB_MAIL)
}
