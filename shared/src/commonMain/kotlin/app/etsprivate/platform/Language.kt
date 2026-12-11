package app.etsprivate.platform

fun isFrench(): Boolean = when (appLanguageTag()) {
    "fr" -> true
    "en" -> false
    else -> systemIsFrench()
}

expect fun systemIsFrench(): Boolean

private fun appLanguageTag(): String? = runCatching {
    when (Prefs("settings").getString("language", null)) {
        "FRENCH" -> "fr"
        "ENGLISH" -> "en"
        else -> null
    }
}.getOrNull()

fun formatString(template: String, vararg args: Any?): String {
    val out = StringBuilder()
    var next = 0
    var i = 0
    while (i < template.length) {
        val c = template[i]
        if (c != '%' || i + 1 >= template.length) {
            out.append(c)
            i++
            continue
        }
        if (template[i + 1] == '%') {
            out.append('%')
            i += 2
            continue
        }
        var j = i + 1
        var index: Int? = null
        val digitsStart = j
        while (j < template.length && template[j].isDigit()) j++
        if (j < template.length && template[j] == '$' && j > digitsStart) {
            index = template.substring(digitsStart, j).toInt() - 1
            j++
        } else {
            j = digitsStart
        }
        val zero = j < template.length && template[j] == '0'
        if (zero) j++
        val widthStart = j
        while (j < template.length && template[j].isDigit()) j++
        val width = template.substring(widthStart, j).toIntOrNull() ?: 0
        if (j >= template.length) {
            out.append(template, i, j)
            break
        }
        val arg = args.getOrNull(index ?: next++)
        val text = when (template[j]) {
            'd' -> (arg as? Number)?.toLong()?.toString() ?: arg.toString()
            else -> arg.toString()
        }
        out.append(if (zero) text.padStart(width, '0') else text.padStart(width))
        i = j + 1
    }
    return out.toString()
}

expect val platformName: String
