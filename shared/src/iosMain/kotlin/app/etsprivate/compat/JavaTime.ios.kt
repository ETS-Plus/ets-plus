package app.etsprivate.compat

import platform.Foundation.NSCalendar

actual fun systemFirstDayOfWeek(): Int = NSCalendar.currentCalendar.firstWeekday.toInt()
