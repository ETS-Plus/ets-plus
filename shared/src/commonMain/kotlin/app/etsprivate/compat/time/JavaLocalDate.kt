package app.etsprivate.compat.time

import app.etsprivate.compat.Locale
import app.etsprivate.compat.systemFirstDayOfWeek
import app.etsprivate.time.formatDate
import app.etsprivate.time.localToday
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.daysUntil
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.monthsUntil
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.LocalDate as KDate

class LocalDate internal constructor(internal val d: KDate) : Comparable<LocalDate> {
    companion object {
        fun parse(text: CharSequence) = LocalDate(KDate.parse(text.toString()))
        fun now() = LocalDate(localToday())
        fun of(year: Int, month: Int, day: Int) = LocalDate(KDate(year, month, day))
    }

    val year get() = d.year
    val monthValue get() = d.month.number
    val dayOfMonth get() = d.day
    val dayOfWeek get() = DayOfWeek.of(d.dayOfWeek.isoDayNumber)
    fun lengthOfMonth() = KDate(d.year, d.month.number, 1).plus(DatePeriod(months = 1)).plus(DatePeriod(days = -1)).day
    fun plusDays(n: Long) = LocalDate(d.plus(DatePeriod(days = n.toInt())))
    fun minusDays(n: Long) = plusDays(-n)
    fun plusWeeks(n: Long) = plusDays(n * 7)
    fun plusMonths(n: Long) = LocalDate(d.plus(DatePeriod(months = n.toInt())))
    fun minusMonths(n: Long) = plusMonths(-n)
    fun isBefore(other: LocalDate) = d < other.d
    fun isAfter(other: LocalDate) = d > other.d
    fun toEpochDay() = d.toEpochDays()
    fun format(formatter: DateTimeFormatter) = formatter.format(this)
    override fun compareTo(other: LocalDate) = d.compareTo(other.d)
    override fun equals(other: Any?) = other is LocalDate && other.d == d
    override fun hashCode() = d.hashCode()
    override fun toString() = d.toString()
}

class YearMonth private constructor(val year: Int, val monthValue: Int) {
    companion object {
        fun from(date: LocalDate) = YearMonth(date.year, date.monthValue)
        fun of(year: Int, month: Int) = YearMonth(year, month)
    }

    fun atDay(day: Int) = LocalDate.of(year, monthValue, day)
    fun lengthOfMonth() = atDay(1).lengthOfMonth()
    fun plusMonths(n: Long) = from(atDay(1).plusMonths(n))
    fun minusMonths(n: Long) = plusMonths(-n)
    fun format(formatter: DateTimeFormatter) = formatter.format(atDay(1))
    override fun equals(other: Any?) = other is YearMonth && other.year == year && other.monthValue == monthValue
    override fun hashCode() = year * 12 + monthValue
}

enum class DayOfWeek {
    MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY, SATURDAY, SUNDAY;

    val value get() = ordinal + 1
    fun plus(days: Long) = entries[((ordinal + days) % 7 + 7).toInt() % 7]

    fun getDisplayName(style: TextStyle, locale: Locale): String {
        val k = kotlinx.datetime.DayOfWeek.entries[ordinal]
        return when (style) {
            TextStyle.NARROW -> app.etsprivate.time.dayNarrow(k, locale.isFrench)
            TextStyle.SHORT -> app.etsprivate.time.dayShort(k, locale.isFrench)
            TextStyle.FULL -> app.etsprivate.time.dayName(k, locale.isFrench)
        }
    }

    companion object {
        fun of(value: Int) = entries[value - 1]
    }
}

enum class TextStyle { FULL, SHORT, NARROW }

class DateTimeFormatter private constructor(private val pattern: String, private val locale: Locale) {
    companion object {
        fun ofPattern(pattern: String, locale: Locale = Locale.getDefault()) = DateTimeFormatter(pattern, locale)
    }

    fun format(date: LocalDate): String = formatDate(date.d, pattern, locale.isFrench)
}

class WeekFields private constructor() {
    companion object {
        fun of(@Suppress("UNUSED_PARAMETER") locale: Locale) = WeekFields()
    }

    val firstDayOfWeek: DayOfWeek get() = DayOfWeek.entries[(systemFirstDayOfWeek() + 5) % 7]
}

enum class ChronoUnit {
    DAYS, MONTHS;

    fun between(a: LocalDate, b: LocalDate): Long = when (this) {
        DAYS -> a.d.daysUntil(b.d).toLong()
        MONTHS -> a.d.monthsUntil(b.d).toLong()
    }

    fun between(a: YearMonth, b: YearMonth): Long = ((b.year - a.year) * 12 + (b.monthValue - a.monthValue)).toLong()
}
