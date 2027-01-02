package app.etsprivate.ui

import android.text.format.DateFormat
import app.etsprivate.platform.PlatformContext

actual fun systemUses24Hour(context: PlatformContext): Boolean = DateFormat.is24HourFormat(context)
