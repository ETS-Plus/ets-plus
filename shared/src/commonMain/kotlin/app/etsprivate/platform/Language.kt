package app.etsprivate.platform

import kotlin.math.abs
import kotlin.math.roundToLong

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
        var decimals = 6
        if (j < template.length && template[j] == '.') {
            val from = ++j
            while (j < template.length && template[j].isDigit()) j++
            decimals = template.substring(from, j).toIntOrNull() ?: 0
        }
        if (j >= template.length) {
            out.append(template, i, j)
            break
        }
        val arg = args.getOrNull(index ?: next++)
        val text = when (template[j]) {
            'd' -> (arg as? Number)?.toLong()?.toString() ?: arg.toString()
            'f' -> (arg as? Number)?.let { fixed(it.toDouble(), decimals, comma = isFrench()) } ?: arg.toString()
            else -> arg.toString()
        }
        out.append(if (zero) text.padStart(width, '0') else text.padStart(width))
        i = j + 1
    }
    return out.toString()
}

internal fun fixed(value: Double, decimals: Int, comma: Boolean): String {
    var scale = 1L
    repeat(decimals) { scale *= 10 }
    val scaled = (abs(value) * scale).roundToLong()
    val sign = if (value < 0 && scaled > 0) "-" else ""
    if (decimals == 0) return "$sign$scaled"
    return "$sign${scaled / scale}${if (comma) ',' else '.'}${(scaled % scale).toString().padStart(decimals, '0')}"
}

expect val platformName: String
