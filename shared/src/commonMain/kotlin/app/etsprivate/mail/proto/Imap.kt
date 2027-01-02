package app.etsprivate.mail.proto

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

sealed interface ImapValue

data class ImapAtom(val text: String) : ImapValue
class ImapString(val bytes: ByteArray) : ImapValue {
    val text: String get() = bytes.decodeToString()
    override fun toString() = text
}
data object ImapNil : ImapValue
data class ImapList(val items: List<ImapValue>) : ImapValue

val ImapValue?.str: String?
    get() = when (this) {
        is ImapAtom -> text
        is ImapString -> text
        else -> null
    }

val ImapValue?.list: List<ImapValue> get() = (this as? ImapList)?.items ?: emptyList()

class ImapLine(val text: String, val literals: List<ByteArray>) {
    fun values(): List<ImapValue> = ImapTokenizer(text, literals).all()
}

private class ImapTokenizer(private val s: String, private val literals: List<ByteArray>) {
    private var i = 0

    fun all(): List<ImapValue> {
        val out = mutableListOf<ImapValue>()
        while (true) {
            skipSpace()
            if (i >= s.length) return out
            if (s[i] == ')') { i++; continue }
            out += value() ?: return out
        }
    }

    private fun skipSpace() {
        while (i < s.length && s[i] == ' ') i++
    }

    private fun value(): ImapValue? {
        skipSpace()
        if (i >= s.length) return null
        return when (s[i]) {
            '(' -> {
                i++
                val items = mutableListOf<ImapValue>()
                while (true) {
                    skipSpace()
                    if (i >= s.length) break
                    if (s[i] == ')') { i++; break }
                    items += value() ?: break
                }
                ImapList(items)
            }
            '"' -> {
                i++
                val sb = StringBuilder()
                while (i < s.length && s[i] != '"') {
                    if (s[i] == '\\' && i + 1 < s.length) i++
                    sb.append(s[i])
                    i++
                }
                i++
                ImapString(latin1Bytes(sb.toString()))
            }
            '\u0000' -> {
                val end = s.indexOf('\u0001', i)
                val index = s.substring(i + 1, end).toInt()
                i = end + 1
                ImapString(literals[index])
            }
            else -> {
                val start = i
                var depth = 0
                while (i < s.length) {
                    val c = s[i]
                    if (c == '[') depth++
                    if (c == ']') depth--
                    if (depth == 0 && (c == ' ' || c == '(' || c == ')')) break
                    if (depth == 0 && c == '\u0000') break
                    i++
                }
                val text = s.substring(start, i)
                if (text.equals("NIL", ignoreCase = true)) ImapNil else ImapAtom(text)
            }
        }
    }
}

internal fun latin1Bytes(text: String) = ByteArray(text.length) { text[it].code.toByte() }

class ImapResult(val status: String, val text: String) {
    val ok get() = status == "OK"

    fun code(name: String): List<String>? {
        val m = Regex("\\[$name ([^\\]]*)\\]", RegexOption.IGNORE_CASE).find(text) ?: return null
        return m.groupValues[1].split(' ')
    }
}

class ImapException(message: String, val auth: Boolean = false) : Exception(message)

sealed interface ImapArg
data class Raw(val text: String) : ImapArg
class Literal(val bytes: ByteArray) : ImapArg

fun imapString(text: String): ImapArg =
    if (text.all { it.code in 32..126 }) Raw("\"" + text.replace("\\", "\\\\").replace("\"", "\\\"") + "\"")
    else Literal(text.encodeToByteArray())

class ImapConnection(host: String, port: Int = 993, tls: Boolean = true) {
    private val socket = MailSocket(host, port, tls)
    private val reader = MailReader(socket)
    private var tag = 0

    var answered = 0
        private set

    init {
        readLine() ?: throw MailIoException("No greeting")
    }

    private fun readLine(): ImapLine? {
        val first = reader.readLine() ?: return null
        val text = StringBuilder()
        val literals = mutableListOf<ByteArray>()
        var line = first
        while (true) {
            val m = Regex("\\{(\\d+)\\+?\\}$").find(line)
            if (m == null) {
                text.append(line)
                break
            }
            text.append(line, 0, m.range.first)
            text.append('\u0000').append(literals.size).append('\u0001')
            literals += reader.readBytes(m.groupValues[1].toInt())
            line = reader.readLine() ?: break
        }
        return ImapLine(text.toString(), literals)
    }

    fun command(vararg parts: ImapArg): Pair<List<ImapLine>, ImapResult> {
        val t = "A" + (++tag)
        val untagged = mutableListOf<ImapLine>()
        val pending = StringBuilder("$t ")
        for (part in parts) {
            when (part) {
                is Raw -> pending.append(part.text)
                is Literal -> {
                    pending.append("{").append(part.bytes.size).append("}\r\n")
                    socket.write(pending.toString().encodeToByteArray())
                    pending.clear()
                    while (true) {
                        val l = readLine() ?: throw MailIoException("Connection closed")
                        if (l.text.startsWith("+")) break
                        if (l.text.startsWith("$t ")) return untagged to result(t, l)
                        untagged += l
                    }
                    socket.write(part.bytes)
                }
            }
        }
        pending.append("\r\n")
        socket.write(pending.toString().encodeToByteArray())
        while (true) {
            val l = readLine() ?: throw MailIoException("Connection closed")
            if (l.text.startsWith("$t ")) return untagged to result(t, l)
            if (l.text.startsWith("+")) {
                socket.write("\r\n".encodeToByteArray())
                continue
            }
            untagged += l
        }
    }

    private fun result(tag: String, line: ImapLine): ImapResult {
        answered++
        val rest = line.text.substring(tag.length + 1)
        return ImapResult(rest.substringBefore(' ').uppercase(), rest.substringAfter(' ', ""))
    }

    fun command(text: String) = command(Raw(text))

    fun ok(vararg parts: ImapArg): List<ImapLine> {
        val (lines, result) = command(*parts)
        if (!result.ok) throw ImapException(result.text)
        return lines
    }

    fun ok(text: String) = ok(Raw(text))

    @OptIn(ExperimentalEncodingApi::class)
    fun authenticate(email: String, accessToken: String) {
        val sasl = "user=$email\u0001auth=Bearer $accessToken\u0001\u0001"
        val (_, result) = command("AUTHENTICATE XOAUTH2 " + Base64.Default.encode(sasl.encodeToByteArray()))
        if (!result.ok) throw ImapException(result.text, auth = true)
    }

    fun close() {
        runCatching { socket.write("A${++tag} LOGOUT\r\n".encodeToByteArray()) }
        socket.close()
    }
}

class FetchItem(val number: Int, val items: Map<String, ImapValue>) {
    val uid: Long? get() = items["UID"].str?.toLongOrNull()
    val flags: List<String> get() = items["FLAGS"].list.mapNotNull { it.str }

    fun body(prefix: String): ByteArray? =
        items.entries.firstOrNull { it.key.startsWith(prefix.uppercase()) }?.value?.let { (it as? ImapString)?.bytes }
}

fun fetchItems(lines: List<ImapLine>): List<FetchItem> = lines.mapNotNull { line ->
    val v = line.values()
    if (v.size < 4 || v[0].str != "*" || !v[2].str.equals("FETCH", ignoreCase = true)) return@mapNotNull null
    val number = v[1].str?.toIntOrNull() ?: return@mapNotNull null
    val pairs = v[3].list
    val map = LinkedHashMap<String, ImapValue>()
    var i = 0
    while (i + 1 < pairs.size) {
        map[pairs[i].str.orEmpty().uppercase()] = pairs[i + 1]
        i += 2
    }
    FetchItem(number, map)
}

@OptIn(ExperimentalEncodingApi::class)
object FolderNames {
    private val b64 = Base64.Default.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL)

    fun encode(name: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < name.length) {
            val c = name[i]
            if (c.code in 0x20..0x7e) {
                out.append(if (c == '&') "&-" else c.toString())
                i++
                continue
            }
            val start = i
            while (i < name.length && name[i].code !in 0x20..0x7e) i++
            val run = name.substring(start, i)
            val bytes = ByteArray(run.length * 2)
            run.forEachIndexed { k, ch ->
                bytes[2 * k] = (ch.code shr 8).toByte()
                bytes[2 * k + 1] = ch.code.toByte()
            }
            out.append('&').append(b64.encode(bytes).trimEnd('=').replace('/', ',')).append('-')
        }
        return out.toString()
    }

    fun decode(name: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < name.length) {
            val c = name[i]
            if (c != '&') {
                out.append(c)
                i++
                continue
            }
            val end = name.indexOf('-', i)
            if (end < 0) { out.append(name.substring(i)); break }
            if (end == i + 1) {
                out.append('&')
            } else {
                val bytes = runCatching { b64.decode(name.substring(i + 1, end).replace(',', '/')) }.getOrNull()
                if (bytes == null) out.append(name, i, end + 1)
                else for (k in 0 until bytes.size / 2) {
                    out.append((((bytes[2 * k].toInt() and 0xff) shl 8) or (bytes[2 * k + 1].toInt() and 0xff)).toChar())
                }
            }
            i = end + 1
        }
        return out.toString()
    }
}

class StructurePart(
    val type: String,
    val params: Map<String, String>,
    val encoding: String?,
    val disposition: String?,
    val dispositionParams: Map<String, String>,
    val section: String,
    val children: List<StructurePart>,
    val contentId: String? = null,

    private val octets: Long = -1,
) {
    val isMultipart get() = type.startsWith("multipart/")

    val charset get() = params["charset"] ?: "utf-8"

    val path: String get() = if (section == "TEXT") "" else section.split('.').joinToString(".") { "${it.toInt() - 1}" }

    val size: Long get() = if (octets > 0 && encoding.equals("base64", ignoreCase = true)) octets * 57 / 78 else octets

    fun leaves(): List<StructurePart> = if (isMultipart) children.flatMap { it.leaves() } else listOf(this)

    val filename: String?
        get() = (dispositionParams["filename"] ?: params["name"])?.let { decodeWords(it) }

    companion object {
        fun parse(value: ImapValue?, section: String = ""): StructurePart? {
            val items = value.list
            if (items.isEmpty()) return null
            if (items[0] is ImapList) {
                val children = items.takeWhile { it is ImapList }
                    .mapIndexedNotNull { i, child -> parse(child, if (section.isEmpty()) "${i + 1}" else "$section.${i + 1}") }
                val rest = items.drop(children.size)
                val subtype = rest.getOrNull(0).str.orEmpty().lowercase()
                return StructurePart("multipart/$subtype", params(rest.getOrNull(1)), null, null, emptyMap(), section, children)
            }
            val type = items[0].str.orEmpty().lowercase() + "/" + items.getOrNull(1).str.orEmpty().lowercase()
            val extensionAt = when {
                type.startsWith("text/") -> 8
                type == "message/rfc822" -> 10
                else -> 7
            }
            val disposition = items.getOrNull(extensionAt + 1).list
            return StructurePart(
                type = type,
                params = params(items.getOrNull(2)),
                encoding = items.getOrNull(5).str,
                disposition = disposition.getOrNull(0).str?.lowercase(),
                dispositionParams = params(disposition.getOrNull(1)),
                section = section.ifEmpty { "TEXT" },
                children = emptyList(),
                contentId = items.getOrNull(3).str?.trim()?.trim('<', '>'),
                octets = items.getOrNull(6).str?.toLongOrNull() ?: -1,
            )
        }

        private fun params(value: ImapValue?): Map<String, String> {
            val list = value.list
            val out = linkedMapOf<String, String>()
            var i = 0
            while (i + 1 < list.size) {
                out[list[i].str.orEmpty().lowercase()] = list[i + 1].str.orEmpty()
                i += 2
            }
            return splitParams("x; " + out.entries.joinToString("; ") { "${it.key}=\"${it.value.replace("\"", "\\\"")}\"" }).second
        }
    }
}
