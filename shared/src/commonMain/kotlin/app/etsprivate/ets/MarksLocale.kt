package app.etsprivate.ets

import app.etsprivate.compat.Locale

fun formatMark(value: Double?, outOf: Double, asPercent: Boolean, locale: Locale): String =
    app.etsprivate.shared.formatMark(value, outOf, asPercent, if (locale.isFrench) ',' else '.')
