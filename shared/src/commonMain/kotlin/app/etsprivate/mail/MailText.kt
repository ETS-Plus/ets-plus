package app.etsprivate.mail

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import kotlinx.coroutines.flow.first

class OwnDraft(val written: String, val header: String?, val quotedHtml: String)

fun splitOwnDraft(html: String): OwnDraft? {
    val open = Regex("<blockquote[^>]*>", RegexOption.IGNORE_CASE).find(html) ?: return null
    val close = html.lastIndexOf("</blockquote>", ignoreCase = true)
    if (close < open.range.last) return null
    val quoted = html.substring(open.range.last + 1, close)
    var head = html.substring(0, open.range.first)
    head = Regex("(?is)^.*?<body[^>]*>").replace(head, "")
    var header: String? = null
    val lastP = Regex("(?is)<p[^>]*>(.*?)</p>\\s*$").find(head)
    if (lastP != null) {
        header = htmlText(lastP.groupValues[1]).ifBlank { null }
        head = head.substring(0, lastP.range.first)
    }
    return OwnDraft(htmlText(head), header, quoted)
}

fun htmlText(html: String): String = MailPlatform.htmlText(html)

fun quotableText(body: MailBody?): String {
    if (body == null) return ""
    val html = body.html ?: return body.text
    return MailPlatform.htmlTextCompact(html).trim()
}

@Composable
fun linkedText(raw: String, onLink: (String) -> Unit): AnnotatedString {
    val style = TextLinkStyles(
        style = SpanStyle(
            color = MaterialTheme.colorScheme.primary,
            textDecoration = TextDecoration.Underline,
        ),
    )
    return buildAnnotatedString {
        var last = 0
        LINK_REGEX.findAll(raw).forEach { found ->
            val text = found.value.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '>', '"', '\'')
            append(raw.substring(last, found.range.first))
            val url = if (text.startsWith("www.", ignoreCase = true)) "https://$text" else text
            withLink(
                LinkAnnotation.Clickable(
                    tag = url,
                    styles = style,
                    linkInteractionListener = { onLink(url) },
                ),
            ) {
                append(text)
            }
            last = found.range.first + text.length
        }
        append(raw.substring(last))
    }
}

private val LINK_REGEX = Regex("""(https?://|www\.)[^\s<>"']+""", RegexOption.IGNORE_CASE)

private val CHARSET_META_REGEX = Regex("<meta[^>]*charset=[^>]*>", RegexOption.IGNORE_CASE)

private val VIEWPORT_META_REGEX = Regex("<meta[^>]*name=[\"']viewport[\"'][^>]*>", RegexOption.IGNORE_CASE)

private val HEAD_TAG_REGEX = Regex("<head[^>]*>", RegexOption.IGNORE_CASE)

private val HTML_TAG_REGEX = Regex("<html[^>]*>", RegexOption.IGNORE_CASE)

fun wrapEmailHtml(html: String, pictures: Boolean): String {
    val cleaned = html.replace(CHARSET_META_REGEX, "").replace(VIEWPORT_META_REGEX, "")

    val baseline = """
        <meta charset="utf-8">
        <meta name="viewport" content="width=device-width">
        <style>body { width: 100% !important; box-sizing: border-box !important; margin: 0 !important; padding: 0 !important; overflow-wrap: break-word; word-wrap: break-word; }</style>
    """.trimIndent()
    val page = insertAfterFirst(cleaned, HEAD_TAG_REGEX, baseline)
        ?: insertAfterFirst(cleaned, HTML_TAG_REGEX, "<head>$baseline</head>")
        ?: "<html><head>$baseline</head><body>$cleaned</body></html>"
    if (pictures) return page

    return insertAfterFirst(page, DOCTYPE_REGEX, NOTHING_REMOTE) ?: (NOTHING_REMOTE + page)
}

private val DOCTYPE_REGEX = Regex("^\\s*<!doctype[^>]*>", RegexOption.IGNORE_CASE)

private const val NOTHING_REMOTE =
    "<meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'none'; style-src 'unsafe-inline'; img-src data: cid:\">"

private val REMOTE_PICTURE_REGEX =
    Regex("(?:\\b(?:src|srcset|background)\\s*=\\s*[\"']?|url\\(\\s*(?:[\"']|&quot;|&#39;)?)\\s*(?:https?:)?//", RegexOption.IGNORE_CASE)

fun hasRemotePictures(html: String): Boolean = REMOTE_PICTURE_REGEX.containsMatchIn(html)

private fun insertAfterFirst(html: String, tag: Regex, insertion: String): String? {
    val match = tag.find(html) ?: return null
    val insertAt = match.range.last + 1
    return html.substring(0, insertAt) + insertion + html.substring(insertAt)
}

fun MailBody.asPage(pictures: Boolean): String = wrapEmailHtml(html ?: "<pre>${escapeHtml(quotableText(this))}</pre>", pictures)
