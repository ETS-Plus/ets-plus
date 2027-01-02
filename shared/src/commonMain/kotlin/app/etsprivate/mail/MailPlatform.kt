package app.etsprivate.mail

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.etsprivate.mail.proto.htmlToText
import app.etsprivate.platform.PlatformContext

enum class Saved {
    DONE, FAILED,

    CANCELLED,
    NEEDS_ANDROID_10,
}

object MailPlatform {
    var htmlBody: (@Composable (html: String, pictures: Boolean, images: Map<String, MailInlineImage>, onLinkClick: (String) -> Unit, visible: Boolean) -> Unit)? = null
    var quotedMessage: (@Composable (html: String?, text: String, images: Map<String, MailInlineImage>, modifier: Modifier) -> Unit)? = null
    var attachmentPreview: (@Composable (filename: String, mimeType: String, bytes: ByteArray, onBack: () -> Unit) -> Unit)? = null
    var print: (PlatformContext, title: String, html: String) -> Unit = { _, _, _ -> }

    var openWithSystemViewer: (PlatformContext, filename: String, mimeType: String, bytes: ByteArray) -> Boolean = { _, _, _, _ -> true }
    var openLink: (PlatformContext, url: String, openHere: (String) -> Unit) -> Unit = { _, url, openHere -> openHere(url) }

    var htmlTextCompact: (String) -> String = { htmlToText(it) }

    var htmlText: (String) -> String = { htmlToText(it).trimEnd() }

    var saveFile: suspend (PlatformContext, filename: String, mimeType: String, bytes: ByteArray) -> Saved = { _, _, _, _ -> Saved.FAILED }

    var filePicker: (@Composable (onPicked: (List<OutgoingAttachment>) -> Unit) -> () -> Unit)? = null

    var shareHtmlPicture: suspend (PlatformContext, html: String, name: String, images: Map<String, Pair<String, String>>) -> Boolean = { _, _, _, _ -> false }

    var clearNotification: (PlatformContext, uid: Long) -> Unit = { _, _ -> }
}
