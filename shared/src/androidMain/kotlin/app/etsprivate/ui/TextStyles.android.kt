package app.etsprivate.ui

actual fun noFontPadding(): androidx.compose.ui.text.PlatformTextStyle? =
    androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false)
