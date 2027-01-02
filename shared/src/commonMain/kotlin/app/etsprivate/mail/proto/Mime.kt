package app.etsprivate.mail.proto

import app.etsprivate.mail.MailAddress
import app.etsprivate.mail.OutgoingAttachment
import app.etsprivate.platform.decodeCharset
import app.etsprivate.platform.latin1
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.toInstant

class Headers(val lines: List<Pair<String, String>>) {
    operator fun get(name: String): String? = lines.firstOrNull { it.first.equals(name, ignoreCase = true) }?.second

    companion object {
        fun parse(raw: ByteArray): Headers = Headers(
            parse(latin1(raw)).lines.map { (name, value) ->
                name to (latin1Bytes(value).decodeToString().takeIf { '\uFFFD' !in it } ?: value)
            },
        )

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
    val out = ByteArray(raw.size)
    var n = 0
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
                if (hex != null) { out[n++] = hex.toByte(); i += 3; continue }
            }
        }
        out[n++] = b
        i++
    }
    return out.copyOf(n)
}

@OptIn(ExperimentalEncodingApi::class)
fun decodeTransfer(raw: ByteArray, encoding: String?): ByteArray = when (encoding?.trim()?.lowercase()) {
    "base64" -> {
        val clean = ByteArray(raw.size)
        var n = 0
        for (b in raw) if (b > ' '.code) clean[n++] = b
        runCatching { Base64.Default.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL).decode(clean, 0, n - n % 4) }.getOrDefault(ByteArray(0))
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
        } else {
            MailAddress("", if ('@' in t) t.substringBefore(' ') else t)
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

private val String.isPlain get() = all { it.code in 32..126 }

@OptIn(ExperimentalEncodingApi::class)
fun encodeWord(text: String): String {
    if (text.isPlain) return text
    val pieces = mutableListOf("")
    var i = 0
    while (i < text.length) {
        val end = if (text[i].isHighSurrogate() && i + 1 < text.length) i + 2 else i + 1
        val next = text.substring(i, end)
        if ((pieces.last() + next).encodeToByteArray().size > 45) pieces += next else pieces[pieces.lastIndex] += next
        i = end
    }
    return pieces.joinToString("\r\n ") { "=?UTF-8?B?" + Base64.Default.encode(it.encodeToByteArray()) + "?=" }
}

private fun fileParam(name: String, value: String): String =
    if (value.isPlain) "$name=\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
    else "$name*=UTF-8''" + value.encodeToByteArray().joinToString("") { b ->
        val c = (b.toInt() and 0xff).toChar()
        if (c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c in ".-_") "$c"
        else "%" + b.toUByte().toString(16).uppercase().padStart(2, '0')
    }

private fun formatAddress(address: String, name: String? = null): String =
    if (name.isNullOrBlank()) address
    else (if (name.isPlain) "\"" + name.replace("\\", "\\\\").replace("\"", "\\\"") + "\"" else encodeWord(name)) + " <$address>"

@OptIn(ExperimentalEncodingApi::class)
fun composeMessage(
    fromEmail: String,
    fromName: String?,
    to: List<String>,
    cc: List<String>,
    bcc: List<String>,
    subject: String,
    body: String,
    htmlBody: String?,
    attachments: List<OutgoingAttachment>,
    inReplyTo: String?,
    references: String?,
    keepBcc: Boolean,
    dateHeader: String,
    messageId: String,
): ByteArray {
    val out = mutableListOf<ByteArray>()
    fun write(text: String) { out += text.encodeToByteArray() }

    fun header(name: String, values: List<String>, separator: String) {
        val clean = values.map { v -> v.filterNot { it == '\r' || it == '\n' } }.filter { it.isNotBlank() }
        if (clean.isNotEmpty()) write("$name: " + clean.joinToString("$separator\r\n ") + "\r\n")
    }
    fun ids(name: String, value: String?) = header(name, value.orEmpty().split(Regex("\\s+")), "")
    write("Date: $dateHeader\r\nFrom: ${formatAddress(fromEmail, fromName)}\r\n")
    header("To", to, ",")
    header("Cc", cc, ",")
    if (keepBcc) header("Bcc", bcc, ",")
    write("Message-ID: $messageId\r\nSubject: ${encodeWord(subject)}\r\n")
    ids("In-Reply-To", inReplyTo)
    ids("References", references)
    write("MIME-Version: 1.0\r\n")

    fun content(bytes: ByteArray, headers: String) {
        write("$headers\r\nContent-Transfer-Encoding: base64\r\n\r\n")
        out += Base64.Mime.encodeToByteArray(bytes)
        write("\r\n")
    }
    val stamp = messageId.trim('<', '>').substringBefore('@')
    fun words() {
        val plain = "Content-Type: text/plain; charset=UTF-8"
        if (htmlBody == null) return content(body.encodeToByteArray(), plain)
        val b = "alt_$stamp"
        write("Content-Type: multipart/alternative; boundary=\"$b\"\r\n\r\n--$b\r\n")
        content(body.encodeToByteArray(), plain)
        write("--$b\r\n")
        content(htmlBody.encodeToByteArray(), "Content-Type: text/html; charset=UTF-8")
        write("--$b--\r\n")
    }
    if (attachments.isEmpty()) {
        words()
    } else {
        val b = "mix_$stamp"
        write("Content-Type: multipart/mixed; boundary=\"$b\"\r\n\r\n--$b\r\n")
        words()
        for (a in attachments) {
            write("--$b\r\n")
            content(
                a.bytes,
                "Content-Type: ${a.mimeType}; ${fileParam("name", a.filename)}\r\n" +
                    "Content-Disposition: attachment; ${fileParam("filename", a.filename)}",
            )
        }
        write("--$b--\r\n")
    }
    val message = ByteArray(out.sumOf { it.size })
    out.fold(0) { at, piece -> piece.copyInto(message, at); at + piece.size }
    return message
}
