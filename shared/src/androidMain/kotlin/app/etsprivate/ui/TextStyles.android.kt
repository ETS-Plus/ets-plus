package app.etsprivate.ui

import androidx.compose.ui.text.PlatformTextStyle

actual fun noFontPadding(): PlatformTextStyle? =
    PlatformTextStyle(includeFontPadding = false)
