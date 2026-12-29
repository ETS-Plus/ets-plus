package app.etsprivate.mail

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.etsprivate.mail.proto.htmlToText
import app.etsprivate.platform.PlatformContext

object MailPlatform {
    var htmlBody: (@Composable (html: String, pictures: Boolean, images: Map<String, MailInlineImage>, onLinkClick: (String) -> Unit, visible: Boolean) -> Unit)? = null
    var quotedMessage: (@Composable (html: String?, text: String, images: Map<String, MailInlineImage>, modifier: Modifier) -> Unit)? = null
    var attachmentPreview: (@Composable (filename: String, mimeType: String, bytes: ByteArray, onBack: () -> Unit) -> Unit)? = null
    var print: (PlatformContext, title: String, html: String) -> Unit = { _, _, _ -> }
    var openWithSystemViewer: (PlatformContext, filename: String, mimeType: String, bytes: ByteArray) -> Unit = { _, _, _, _ -> }
    var openLink: (PlatformContext, url: String, openHere: (String) -> Unit) -> Unit = { _, url, openHere -> openHere(url) }

    var htmlTextCompact: (String) -> String = { htmlToText(it) }

    var htmlText: (String) -> String = { htmlToText(it).trimEnd() }

    var saveToDownloads: suspend (PlatformContext, filename: String, mimeType: String, bytes: ByteArray) -> Boolean? = { _, _, _, _ -> null }

    var filePicker: (@Composable (onPicked: (List<OutgoingAttachment>) -> Unit) -> () -> Unit)? = null

    var shareHtmlPicture: suspend (PlatformContext, html: String, name: String, images: Map<String, Pair<String, String>>) -> Boolean = { _, _, _, _ -> false }

    var clearNotification: (PlatformContext, uid: Long) -> Unit = { _, _ -> }
}
