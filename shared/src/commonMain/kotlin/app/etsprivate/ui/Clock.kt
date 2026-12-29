package app.etsprivate.ui

import app.etsprivate.platform.PlatformContext as Context
import app.etsprivate.platform.formatString
import app.etsprivate.platform.isFrench
import app.etsprivate.platform.prefs
import app.etsprivate.time.formatDate
import app.etsprivate.time.localDateTimeOf
import kotlinx.datetime.LocalDateTime
import app.etsprivate.platform.getEnum

enum class ClockMode { SYSTEM, H24, H12 }

object Clock {
    private const val PREFS = "app_settings"
    private const val KEY = "clock_mode"

    fun mode(context: Context): ClockMode =
        context.prefs(PREFS).getEnum(KEY, ClockMode.SYSTEM)

    fun setMode(context: Context, mode: ClockMode) {
        context.prefs(PREFS).putString(KEY, mode.name)
    }

    fun is24(context: Context): Boolean = when (mode(context)) {
        ClockMode.SYSTEM -> systemUses24Hour(context)
        ClockMode.H24 -> true
        ClockMode.H12 -> false
    }

    fun pattern(context: Context): String = if (is24(context)) "HH:mm" else "h:mm a"

    fun format(context: Context, millis: Long): String =
        formatDate(localDateTimeOf(millis), pattern(context), isFrench())

    fun minutes(context: Context, minutes: Int): String {
        if (is24(context)) return formatString("%02d:%02d", minutes / 60, minutes % 60)
        val time = LocalDateTime(2000, 1, 1, (minutes / 60) % 24, minutes % 60)
        return formatDate(time, pattern(context), isFrench())
    }

    fun hhmm(context: Context, text: String): String {
        val match = Regex("^(\\d{1,2}):(\\d{2})").find(text.trim()) ?: return text
        return minutes(context, match.groupValues[1].toInt() * 60 + match.groupValues[2].toInt())
    }

    fun hourLabel(context: Context, hour: Int): String {
        if (is24(context)) return if (isFrench()) "$hour h" else formatString("%02d:00", hour)
        val h = hour % 12
        return "${if (h == 0) 12 else h} ${if (hour < 12) "AM" else "PM"}"
    }

    fun withTime(context: Context, datePattern: String): String =
        datePattern.replace(Regex("H{1,2}:mm"), pattern(context))
}

expect fun systemUses24Hour(context: Context): Boolean
