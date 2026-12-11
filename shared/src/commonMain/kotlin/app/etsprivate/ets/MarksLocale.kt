package app.etsprivate.ets

fun formatMark(value: Double?, outOf: Double, asPercent: Boolean, locale: app.etsprivate.compat.Locale): String =
    app.etsprivate.shared.formatMark(value, outOf, asPercent, if (locale.isFrench) ',' else '.')
