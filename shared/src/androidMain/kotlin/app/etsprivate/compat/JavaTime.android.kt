package app.etsprivate.compat

actual fun systemFirstDayOfWeek(): Int = java.util.Calendar.getInstance().firstDayOfWeek
