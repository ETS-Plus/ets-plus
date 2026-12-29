package app.etsprivate.xml

class XmlPullParser(private val xml: String) {
    companion object {
        const val START_DOCUMENT = 0
        const val END_DOCUMENT = 1
        const val START_TAG = 2
        const val END_TAG = 3
        const val TEXT = 4
    }

    var eventType: Int = START_DOCUMENT
        private set
    var name: String? = null
        private set
    var text: String = ""
        private set

    private var pos = 0
    private var pendingEnd: String? = null

    init {
        next()
    }

    fun next(): Int {
        pendingEnd?.let {
            pendingEnd = null
            return emit(END_TAG, it, "")
        }
        while (true) {
            if (pos >= xml.length) return emit(END_DOCUMENT, null, "")
            if (xml[pos] != '<') return readText()
            when {
                xml.startsWith("<!--", pos) -> skipPast("-->")
                xml.startsWith("<![CDATA[", pos) -> return readText()
                xml.startsWith("<?", pos) -> skipPast("?>")
                xml.startsWith("<!", pos) -> skipPast(">")
                xml.startsWith("</", pos) -> {
                    val end = xml.indexOf('>', pos).let { if (it < 0) xml.length else it }
                    val tag = xml.substring(pos + 2, end).trim()
                    pos = end + 1
                    return emit(END_TAG, tag, "")
                }
                else -> return readStartTag()
            }
        }
    }

    private fun emit(type: Int, tag: String?, body: String): Int {
        eventType = type
        name = tag
        text = body
        return type
    }

    private fun skipPast(marker: String) {
        val i = xml.indexOf(marker, pos)
        pos = if (i < 0) xml.length else i + marker.length
    }

    private fun readStartTag(): Int {
        var i = pos + 1
        var quote: Char? = null
        while (i < xml.length) {
            val c = xml[i]
            if (quote != null) {
                if (c == quote) quote = null
            } else if (c == '"' || c == '\'') {
                quote = c
            } else if (c == '>') {
                break
            }
            i++
        }
        val inner = xml.substring(pos + 1, minOf(i, xml.length))
        pos = i + 1
        val selfClosing = inner.endsWith("/")
        val tag = inner.removeSuffix("/").trim().takeWhile { !it.isWhitespace() }
        if (selfClosing) pendingEnd = tag
        return emit(START_TAG, tag, "")
    }

    private fun readText(): Int {
        val sb = StringBuilder()
        while (pos < xml.length) {
            if (xml.startsWith("<![CDATA[", pos)) {
                val end = xml.indexOf("]]>", pos + 9).let { if (it < 0) xml.length else it }
                sb.append(xml, pos + 9, end)
                pos = minOf(end + 3, xml.length)
                continue
            }
            if (xml[pos] == '<') break
            val next = xml.indexOf('<', pos).let { if (it < 0) xml.length else it }
            sb.append(decodeEntities(xml.substring(pos, next)))
            pos = next
        }
        return emit(TEXT, null, sb.toString())
    }
}

private val NAMED_ENTITIES: Map<String, String> = (
    "nbsp iexcl cent pound curren yen brvbar sect uml copy ordf laquo not shy reg macr deg plusmn " +
        "sup2 sup3 acute micro para middot cedil sup1 ordm raquo frac14 frac12 frac34 iquest Agrave " +
        "Aacute Acirc Atilde Auml Aring AElig Ccedil Egrave Eacute Ecirc Euml Igrave Iacute Icirc Iuml " +
        "ETH Ntilde Ograve Oacute Ocirc Otilde Ouml times Oslash Ugrave Uacute Ucirc Uuml Yacute THORN " +
        "szlig agrave aacute acirc atilde auml aring aelig ccedil egrave eacute ecirc euml igrave iacute " +
        "icirc iuml eth ntilde ograve oacute ocirc otilde ouml divide oslash ugrave uacute ucirc uuml " +
        "yacute thorn yuml"
    ).split(' ').withIndex().associate { (i, name) -> name to (160 + i).toChar().toString() } + mapOf(
    "lsquo" to "\u2018", "rsquo" to "\u2019", "ldquo" to "\u201C", "rdquo" to "\u201D", "hellip" to "\u2026",
    "ndash" to "\u2013", "mdash" to "\u2014", "bull" to "\u2022", "euro" to "\u20AC", "trade" to "\u2122",
    "oelig" to "\u0153", "OElig" to "\u0152",
)

fun decodeEntities(s: String): String {
    if ('&' !in s) return s
    val out = StringBuilder(s.length)
    var i = 0
    while (i < s.length) {
        val c = s[i]
        if (c == '&') {
            val semi = s.indexOf(';', i)
            if (semi > i && semi - i <= 10) {
                val entity = s.substring(i + 1, semi)
                val decoded = when {
                    entity == "amp" -> "&"
                    entity == "lt" -> "<"
                    entity == "gt" -> ">"
                    entity == "quot" -> "\""
                    entity == "apos" -> "'"
                    entity.startsWith("#x") || entity.startsWith("#X") ->
                        entity.substring(2).toIntOrNull(16)?.let { codePointToString(it) }
                    entity.startsWith("#") -> entity.substring(1).toIntOrNull()?.let { codePointToString(it) }
                    else -> NAMED_ENTITIES[entity]
                }
                if (decoded != null) {
                    out.append(decoded)
                    i = semi + 1
                    continue
                }
            }
        }
        out.append(c)
        i++
    }
    return out.toString()
}

private fun codePointToString(cp: Int): String = when {
    cp < 0x10000 -> cp.toChar().toString()
    else -> {
        val v = cp - 0x10000
        charArrayOf((0xD800 + (v shr 10)).toChar(), (0xDC00 + (v and 0x3FF)).toChar()).concatToString()
    }
}
