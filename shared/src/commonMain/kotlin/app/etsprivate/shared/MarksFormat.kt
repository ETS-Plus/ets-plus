package app.etsprivate.shared

import kotlin.math.abs
import kotlin.math.roundToInt

fun formatMark(value: Double?, outOf: Double, asPercent: Boolean, decimalSeparator: Char): String {
    if (value == null) return "—"
    if (outOf <= 0.0) return formatTotal(value, decimalSeparator)
    if (asPercent) return "${((value / outOf) * 100).roundToInt()}%"
    return "${formatTotal(value, decimalSeparator)}/${formatTotal(outOf, decimalSeparator)}"
}

private fun formatTotal(value: Double, separator: Char): String {
    val scaled = (value * 100).roundToInt()
    val negative = scaled < 0
    val absScaled = abs(scaled)
    val whole = absScaled / 100
    val frac = absScaled % 100
    val body = when {
        frac == 0 -> whole.toString()
        frac % 10 == 0 -> "$whole$separator${frac / 10}"
        else -> "$whole$separator${frac.toString().padStart(2, '0')}"
    }
    return if (negative) "-$body" else body
}
