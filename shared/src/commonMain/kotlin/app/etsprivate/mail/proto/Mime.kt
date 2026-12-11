package app.etsprivate.mail.proto

import app.etsprivate.mail.MailAddress
import app.etsprivate.platform.decodeCharset
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.toInstant
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

class Headers(val lines: List<Pair<String, String>>) {
    operator fun get(name: String): String? = lines.firstOrNull { it.first.equals(name, ignoreCase = true) }?.second
    fun all(name: String): List<String> = lines.filter { it.first.equals(name, ignoreCase = true) }.map { it.second }

    companion object {
        fun parse(text: String): Headers {
            val out = mutableListOf<Pair<String, String>>()
            for (raw in text.split("\r\n", "\n")) {
                if (raw.isEmpty()) continue
                if ((raw[0] == ' ' || raw[0] == '\t') && out.isNotEmpty()) {
                    val (n, v) = out.removeAt(out.size - 1)
                    out += n to (v + " " + raw.trim())
                    continue
                }
                val colon = raw.indexOf(':')
                if (colon <= 0) continue
                out += raw.substring(0, colon).trim() to raw.substring(colon + 1).trim()
            }
            return Headers(out)
        }
    }
}

class ContentType(val type: String, val params: Map<String, String>) {
    fun isA(pattern: String): Boolean =
        if (pattern.endsWith("/*")) type.startsWith(pattern.dropLast(1)) else type == pattern

    companion object {
        fun parse(value: String?): ContentType {
            if (value.isNullOrBlank()) return ContentType("text/plain", mapOf("charset" to "us-ascii"))
            val parts = splitParams(value)
            return ContentType(parts.first.lowercase(), parts.second)
        }
    }
}

fun splitParams(value: String): Pair<String, Map<String, String>> {
    val pieces = mutableListOf<String>()
    val sb = StringBuilder()
    var quoted = false
    for (c in value) {
        when {
            c == '"' -> { quoted = !quoted; sb.append(c) }
            c == ';' && !quoted -> { pieces += sb.toString(); sb.clear() }
            else -> sb.append(c)
        }
    }
    pieces += sb.toString()
    val raw = linkedMapOf<String, String>()
    for (p in pieces.drop(1)) {
        val eq = p.indexOf('=')
        if (eq <= 0) continue
        val k = p.substring(0, eq).trim().lowercase()
        var v = p.substring(eq + 1).trim()
        if (v.length >= 2 && v.startsWith("\"") && v.endsWith("\"")) v = v.substring(1, v.length - 1).replace("\\\"", "\"")
        raw[k] = v
    }

    val params = linkedMapOf<String, String>()
    val continued = linkedMapOf<String, MutableList<Triple<Int, Boolean, String>>>()
    for ((k, v) in raw) {
        val m = Regex("^([^*]+)\\*(\\d+)?(\\*)?$").find(k)
        if (m == null) { params[k] = v; continue }
        val base = m.groupValues[1]
        val index = m.groupValues[2].toIntOrNull() ?: 0
        val encoded = m.groupValues[3] == "*" || (m.groupValues[2].isEmpty())
        continued.getOrPut(base) { mutableListOf() } += Triple(index, encoded, v)
    }
    for ((base, list) in continued) {
        val sorted = list.sortedBy { it.first }
        var charset = "utf-8"
        val bytes = mutableListOf<Byte>()
        sorted.forEachIndexed { i, (_, encoded, v) ->
            var text = v
            if (encoded && i == 0 && text.count { it == '\'' } >= 2) {
                charset = text.substringBefore('\'').ifBlank { "utf-8" }
                text = text.substringAfter('\'').substringAfter('\'')
            }
            if (encoded) bytes += percentDecode(text).toList() else bytes += text.encodeToByteArray().toList()
        }
        params[base] = decodeCharset(bytes.toByteArray(), charset)
    }
    return pieces[0].trim() to params
}

private fun percentDecode(s: String): ByteArray {
    val out = ArrayList<Byte>(s.length)
    var i = 0
    while (i < s.length) {
        if (s[i] == '%' && i + 2 < s.length) {
            val hex = s.substring(i + 1, i + 3).toIntOrNull(16)
            if (hex != null) {
                out += hex.toByte()
                i += 3
                continue
            }
        }
        s.substring(i, i + 1).encodeToByteArray().forEach { out += it }
        i++
    }
    return out.toByteArray()
}

@OptIn(ExperimentalEncodingApi::class)
fun decodeWords(text: String): String {
    val word = Regex("=\\?([^?]+)\\?([bBqQ])\\?([^?]*)\\?=")
    if (!word.containsMatchIn(text)) return text
    val out = StringBuilder()
    var pendingCharset: String? = null
    val pending = mutableListOf<Byte>()
    fun flush() {
        pendingCharset?.let { out.append(decodeCharset(pending.toByteArray(), it)) }
        pendingCharset = null
        pending.clear()
    }
    var last = 0
    for (m in word.findAll(text)) {
        val between = text.substring(last, m.range.first)
        if (between.isNotBlank() || pendingCharset == null) {
            flush()
            out.append(between)
        }
        val charset = m.groupValues[1].substringBefore('*')
        if (pendingCharset != null && !pendingCharset.equals(charset, ignoreCase = true)) flush()
        pendingCharset = charset
        val data = m.groupValues[3]
        val bytes = if (m.groupValues[2].equals("b", ignoreCase = true)) {
            runCatching { Base64.Default.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL).decode(data) }.getOrDefault(ByteArray(0))
        } else {
            quotedPrintable(data.replace('_', ' ').encodeToByteArray())
        }
        pending += bytes.toList()
        last = m.range.last + 1
    }
    flush()
    out.append(text.substring(last))
    return out.toString()
}

fun quotedPrintable(raw: ByteArray): ByteArray {
    val out = ArrayList<Byte>(raw.size)
    var i = 0
    while (i < raw.size) {
        val b = raw[i]
        if (b == '='.code.toByte()) {
            if (i + 1 < raw.size && (raw[i + 1] == '\r'.code.toByte() || raw[i + 1] == '\n'.code.toByte())) {
                i += if (raw[i + 1] == '\r'.code.toByte() && i + 2 < raw.size && raw[i + 2] == '\n'.code.toByte()) 3 else 2
                continue
            }
            if (i + 2 < raw.size) {
                val hex = raw.copyOfRange(i + 1, i + 3).decodeToString().toIntOrNull(16)
                if (hex != null) { out += hex.toByte(); i += 3; continue }
            }
        }
        out += b
        i++
    }
    return out.toByteArray()
}

@OptIn(ExperimentalEncodingApi::class)
fun decodeTransfer(raw: ByteArray, encoding: String?): ByteArray = when (encoding?.trim()?.lowercase()) {
    "base64" -> {
        val clean = raw.filter { it.toInt().toChar() !in " \t\r\n" }.toByteArray()
        val usable = clean.copyOf(clean.size - clean.size % 4)
        runCatching { Base64.Default.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL).decode(usable) }.getOrDefault(ByteArray(0))
    }
    "quoted-printable" -> quotedPrintable(raw)
    else -> raw
}

fun parseAddresses(value: String?): List<MailAddress> {
    if (value.isNullOrBlank()) return emptyList()
    val decoded = value
    val items = mutableListOf<String>()
    val sb = StringBuilder()
    var quoted = false
    var angle = false
    for (c in decoded) {
        when {
            c == '"' -> { quoted = !quoted; sb.append(c) }
            c == '<' && !quoted -> { angle = true; sb.append(c) }
            c == '>' && !quoted -> { angle = false; sb.append(c) }
            (c == ',' || c == ';') && !quoted && !angle -> { items += sb.toString(); sb.clear() }
            c == ':' && !quoted && !angle && '@' !in sb -> sb.clear()
            else -> sb.append(c)
        }
    }
    items += sb.toString()
    return items.mapNotNull { item ->
        val t = item.trim()
        if (t.isEmpty()) return@mapNotNull null
        val lt = t.lastIndexOf('<')
        if (lt >= 0) {
            val address = t.substring(lt + 1).substringBefore('>').trim()
            val name = t.substring(0, lt).trim().removeSurrounding("\"").replace("\\\"", "\"")
            MailAddress(decodeWords(name).trim(), address)
        } else if ('@' in t) {
            MailAddress("", t.substringBefore(' ').trim())
        } else {
            null
        }
    }
}

private val months = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

fun parseMailDate(value: String?): Long? {
    if (value.isNullOrBlank()) return null
    val m = Regex("(\\d{1,2})\\s+([A-Za-z]{3})[a-z]*\\s+(\\d{2,4})\\s+(\\d{1,2}):(\\d{2})(?::(\\d{2}))?\\s*([+-]\\d{4}|[A-Za-z]{1,5})?")
        .find(value) ?: return null
    val g = m.groupValues
    val month = months.indexOf(g[2].lowercase()) + 1
    if (month == 0) return null
    var year = g[3].toInt()
    if (year < 100) year += if (year < 50) 2000 else 1900
    val offset = g[7].let { z ->
        when {
            z.startsWith("+") || z.startsWith("-") -> {
                val sign = if (z[0] == '-') -1 else 1
                sign * (z.substring(1, 3).toInt() * 3600 + z.substring(3, 5).toInt() * 60)
            }
            else -> mapOf("EDT" to -4, "EST" to -5, "CDT" to -5, "CST" to -6, "MDT" to -6, "MST" to -7, "PDT" to -7, "PST" to -8)[z.uppercase()]
                ?.times(3600) ?: 0
        }
    }
    return runCatching {
        LocalDateTime(LocalDate(year, month, g[1].toInt()), LocalTime(g[4].toInt(), g[5].toInt(), g[6].toIntOrNull() ?: 0))
            .toInstant(UtcOffset(seconds = offset)).toEpochMilliseconds()
    }.getOrNull()
}

class MimePart(
    val headers: Headers,
    val body: ByteArray,
    val children: List<MimePart>,
    val path: String,
) {
    val contentType: ContentType = ContentType.parse(headers["Content-Type"])
    val encoding: String? get() = headers["Content-Transfer-Encoding"]
    val disposition: String? get() = headers["Content-Disposition"]?.let { splitParams(it).first.lowercase() }
    val filename: String?
        get() = headers["Content-Disposition"]?.let { splitParams(it).second["filename"] }
            ?.let { decodeWords(it) }
            ?: contentType.params["name"]?.let { decodeWords(it) }
    val contentId: String? get() = headers["Content-ID"]?.trim()?.trim('<', '>')

    fun decoded(): ByteArray = decodeTransfer(body, encoding)
    fun text(): String = decodeCharset(decoded(), contentType.params["charset"] ?: "utf-8")

    fun resolve(path: String): MimePart? {
        if (path.isBlank()) return this
        var current = this
        for (index in path.split(".")) {
            current = current.children.getOrNull(index.toIntOrNull() ?: return null) ?: return null
        }
        return current
    }

    companion object {
        fun parse(raw: ByteArray, path: String = ""): MimePart {
            val split = headerEnd(raw)
            val headerText = app.etsprivate.platform.latin1(raw.copyOfRange(0, split.first))
            val headers = Headers(Headers.parse(headerText).lines.map { (k, v) -> k to utf8IfValid(v) })
            val body = if (split.second <= raw.size) raw.copyOfRange(split.second, raw.size) else ByteArray(0)
            val type = ContentType.parse(headers["Content-Type"])
            if (type.isA("multipart/*")) {
                val boundary = type.params["boundary"]
                if (boundary != null) {
                    val pieces = splitMultipart(body, boundary)
                    return MimePart(headers, body, pieces.mapIndexed { i, piece ->
                        parse(piece, if (path.isEmpty()) "$i" else "$path.$i")
                    }, path)
                }
            }
            if (type.isA("message/rfc822") && headers["Content-Disposition"]?.startsWith("attachment", true) != true) {
            }
            return MimePart(headers, body, emptyList(), path)
        }

        private fun utf8IfValid(latin: String): String {
            if (latin.all { it.code < 0x80 }) return latin
            val bytes = ByteArray(latin.length) { latin[it].code.toByte() }
            val text = bytes.decodeToString()
            return if ('�' in text) latin else text
        }

        private fun headerEnd(raw: ByteArray): Pair<Int, Int> {
            for (i in 0 until raw.size - 1) {
                if (raw[i] == '\n'.code.toByte() && raw[i + 1] == '\n'.code.toByte()) return i + 1 to i + 2
                if (i + 3 < raw.size && raw[i] == '\r'.code.toByte() && raw[i + 1] == '\n'.code.toByte() &&
                    raw[i + 2] == '\r'.code.toByte() && raw[i + 3] == '\n'.code.toByte()
                ) return i + 2 to i + 4
            }
            if (raw.isNotEmpty() && (raw[0] == '\r'.code.toByte() || raw[0] == '\n'.code.toByte())) return 0 to (if (raw[0] == '\r'.code.toByte()) 2 else 1)
            return raw.size to raw.size + 1
        }

        private fun splitMultipart(body: ByteArray, boundary: String): List<ByteArray> {
            val text = app.etsprivate.platform.latin1(body)
            val delimiter = "--$boundary"
            val parts = mutableListOf<ByteArray>()
            var index = text.indexOf(delimiter)
            while (index >= 0) {
                var start = index + delimiter.length
                if (text.startsWith("--", start)) break
                start = text.indexOf('\n', start).let { if (it < 0) text.length else it + 1 }
                val next = text.indexOf("\n$delimiter", start)
                val end = if (next < 0) text.length else next
                var stop = end
                if (stop > start && text[stop - 1] == '\r') stop--
                parts += body.copyOfRange(start, maxOf(start, stop))
                if (next < 0) break
                index = next + 1
            }
            return parts
        }
    }
}

@OptIn(ExperimentalEncodingApi::class)
fun encodeWord(text: String): String =
    if (text.all { it.code in 32..126 }) text else "=?UTF-8?B?" + Base64.Default.encode(text.encodeToByteArray()) + "?="

private fun formatAddress(address: String, name: String? = null): String =
    if (name.isNullOrBlank()) address else {
        val shown = if (name.all { it.code in 32..126 }) "\"" + name.replace("\"", "\\\"") + "\"" else encodeWord(name)
        "$shown <$address>"
    }

@OptIn(ExperimentalEncodingApi::class)
private fun base64Lines(bytes: ByteArray): String =
    Base64.Default.encode(bytes).chunked(76).joinToString("\r\n")

fun composeMessage(
    fromEmail: String,
    fromName: String?,
    to: List<String>,
    cc: List<String>,
    bcc: List<String>,
    subject: String,
    body: String,
    htmlBody: String?,
    attachments: List<app.etsprivate.mail.OutgoingAttachment>,
    inReplyTo: String?,
    references: String?,
    keepBcc: Boolean,
    dateHeader: String,
    messageId: String,
): ByteArray {
    val sb = StringBuilder()
    fun header(name: String, value: String) { sb.append(name).append(": ").append(value).append("\r\n") }
    header("Date", dateHeader)
    header("From", formatAddress(fromEmail, fromName))
    if (to.isNotEmpty()) header("To", to.joinToString(", "))
    if (cc.isNotEmpty()) header("Cc", cc.joinToString(", "))
    if (keepBcc && bcc.isNotEmpty()) header("Bcc", bcc.joinToString(", "))
    header("Message-ID", messageId)
    header("Subject", encodeWord(subject))
    inReplyTo?.let { header("In-Reply-To", it) }
    references?.let { header("References", it) }
    header("MIME-Version", "1.0")
    fun textPart(content: String, type: String) =
        "Content-Type: $type; charset=UTF-8\r\nContent-Transfer-Encoding: base64\r\n\r\n" +
            base64Lines(content.encodeToByteArray()) + "\r\n"
    val stamp = messageId.trim('<', '>').substringBefore('@')
    val alternative = htmlBody?.let {
        val b = "alt_$stamp"
        "Content-Type: multipart/alternative; boundary=\"$b\"\r\n\r\n" +
            "--$b\r\n" + textPart(body, "text/plain") +
            "--$b\r\n" + textPart(it, "text/html") +
            "--$b--\r\n"
    }
    if (attachments.isEmpty()) {
        sb.append(alternative ?: textPart(body, "text/plain"))
    } else {
        val b = "mix_$stamp"
        sb.append("Content-Type: multipart/mixed; boundary=\"$b\"\r\n\r\n")
        sb.append("--$b\r\n").append(alternative ?: textPart(body, "text/plain"))
        for (a in attachments) {
            val name = encodeWord(a.filename).replace("\"", "")
            sb.append("--$b\r\n")
            sb.append("Content-Type: ${a.mimeType}; name=\"$name\"\r\n")
            sb.append("Content-Transfer-Encoding: base64\r\n")
            sb.append("Content-Disposition: attachment; filename=\"$name\"\r\n\r\n")
            sb.append(base64Lines(a.bytes)).append("\r\n")
        }
        sb.append("--$b--\r\n")
    }
    return sb.toString().encodeToByteArray()
}
