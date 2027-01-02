package app.etsprivate.mail.proto

import app.etsprivate.platform.decodeCharset
import app.etsprivate.platform.latin1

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
            val headers = Headers.parse(raw.copyOfRange(0, split.first))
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
            return MimePart(headers, body, emptyList(), path)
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
            val text = latin1(body)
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
