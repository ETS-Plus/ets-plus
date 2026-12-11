package app.etsprivate.ui

import app.etsprivate.platform.PlatformContext

actual fun systemUses24Hour(context: PlatformContext): Boolean = android.text.format.DateFormat.is24HourFormat(context)
