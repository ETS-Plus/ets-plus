package app.etsprivate.platform

import platform.Foundation.NSBundle

actual fun systemIsFrench(): Boolean =
    (NSBundle.mainBundle.preferredLocalizations.firstOrNull() as? String)?.startsWith("fr") == true
actual val platformName: String = "iOS"
