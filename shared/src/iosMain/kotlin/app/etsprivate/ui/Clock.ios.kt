package app.etsprivate.ui

import app.etsprivate.platform.PlatformContext
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale
import platform.Foundation.currentLocale

actual fun systemUses24Hour(context: PlatformContext): Boolean =
    NSDateFormatter.dateFormatFromTemplate("j", 0u, NSLocale.currentLocale)?.contains("a") != true
