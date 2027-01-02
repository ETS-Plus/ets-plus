package app.etsprivate.platform

fun plainText(text: String): String =
    decomposeAccents(text).filter { it.category != CharCategory.NON_SPACING_MARK }.lowercase()

expect fun decomposeAccents(text: String): String

expect fun inflate(data: ByteArray): ByteArray

fun latin1(bytes: ByteArray): String = buildString(bytes.size) { bytes.forEach { append((it.toInt() and 0xff).toChar()) } }

private val cp1252High = charArrayOf(
    '€', '�', '‚', 'ƒ', '„', '…', '†', '‡',
    'ˆ', '‰', 'Š', '‹', 'Œ', '�', 'Ž', '�',
    '�', '‘', '’', '“', '”', '•', '–', '—',
    '˜', '™', 'š', '›', 'œ', '�', 'ž', 'Ÿ',
)

fun windows1252(bytes: ByteArray): String = buildString(bytes.size) {
    bytes.forEach {
        val b = it.toInt() and 0xff
        append(if (b in 0x80..0x9f) cp1252High[b - 0x80] else b.toChar())
    }
}

fun decodeCharset(bytes: ByteArray, charset: String): String = when (charset.trim().trim('"').lowercase()) {
    "utf-8", "utf8", "us-ascii", "ascii", "" -> bytes.decodeToString()
    "iso-8859-1", "latin1", "latin-1", "iso8859-1" -> latin1(bytes)
    "windows-1252", "cp1252" -> windows1252(bytes)
    else -> platformDecode(bytes, charset) ?: bytes.decodeToString()
}

expect fun platformDecode(bytes: ByteArray, charset: String): String?
