package app.etsprivate.ets

import java.text.DecimalFormatSymbols
import java.util.Locale

internal fun formatMark(value: Double?, outOf: Double, asPercent: Boolean, locale: Locale): String =
    app.etsprivate.shared.formatMark(value, outOf, asPercent, DecimalFormatSymbols.getInstance(locale).decimalSeparator)
