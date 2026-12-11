package app.etsprivate.compat

import app.etsprivate.time.formatDate
import app.etsprivate.time.nowMillis
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone as KZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.offsetAt
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

class Locale(val language: String) {
    companion object {
        val US = Locale("en")
        val ENGLISH = Locale("en")
        val CANADA = Locale("en")
        val FRENCH = Locale("fr")
        val CANADA_FRENCH = Locale("fr")

        fun getDefault() = if (app.etsprivate.platform.isFrench()) FRENCH else ENGLISH
    }

    val isFrench get() = language == "fr"
    override fun equals(other: Any?) = other is Locale && other.language == language
    override fun hashCode() = language.hashCode()
}

class TimeZone private constructor(internal val zone: KZone) {
    companion object {
        fun getTimeZone(id: String) = TimeZone(if (id == "UTC" || id == "GMT") KZone.UTC else KZone.of(id))
        fun getDefault() = TimeZone(KZone.currentSystemDefault())
    }
}

class Date(var time: Long = nowMillis()) {
    override fun equals(other: Any?) = other is Date && other.time == time
    override fun hashCode() = time.hashCode()
    fun before(other: Date) = time < other.time
    fun after(other: Date) = time > other.time
}

expect fun systemFirstDayOfWeek(): Int

class Calendar private constructor(private var zone: KZone, millis: Long) {
    companion object {
        const val ERA = 0
        const val YEAR = 1
        const val MONTH = 2
        const val WEEK_OF_YEAR = 3
        const val DATE = 5
        const val DAY_OF_MONTH = 5
        const val DAY_OF_YEAR = 6
        const val DAY_OF_WEEK = 7
        const val HOUR = 10
        const val HOUR_OF_DAY = 11
        const val MINUTE = 12
        const val SECOND = 13
        const val MILLISECOND = 14
        const val SUNDAY = 1
        const val MONDAY = 2
        const val TUESDAY = 3
        const val WEDNESDAY = 4
        const val THURSDAY = 5
        const val FRIDAY = 6
        const val SATURDAY = 7
        const val JANUARY = 0
        const val DECEMBER = 11

        fun getInstance() = Calendar(KZone.currentSystemDefault(), nowMillis())
        fun getInstance(zone: TimeZone) = Calendar(zone.zone, nowMillis())
        fun getInstance(@Suppress("UNUSED_PARAMETER") locale: Locale) = getInstance()
    }

    private var instant: Long = millis

    private val pending = LinkedHashMap<Int, Int>()

    var timeInMillis: Long
        get() {
            complete()
            return instant
        }
        set(value) {
            pending.clear()
            instant = value
        }

    var firstDayOfWeek: Int = systemFirstDayOfWeek()
    var minimalDaysInFirstWeek: Int = 1

    var time: Date
        get() = Date(timeInMillis)
        set(value) { timeInMillis = value.time }

    var timeZone: TimeZone
        get() = TimeZone.getTimeZone("UTC").let { if (zone == KZone.UTC) it else TimeZone.getDefault() }
        set(value) { zone = value.zone }

    private fun local(): LocalDateTime = Instant.fromEpochMilliseconds(timeInMillis).toLocalDateTime(zone)
    private fun millisOfSecond() = ((timeInMillis % 1000) + 1000) % 1000

    private fun setLocal(date: LocalDate, hour: Long, minute: Long, second: Long, millis: Long) {
        val total = ((hour * 60 + minute) * 60 + second) * 1000 + millis
        val days = total.floorDiv(86_400_000L)
        val rest = total.mod(86_400_000L)
        val day = date.plus(DatePeriod(days = days.toInt()))
        val time = LocalTime.fromMillisecondOfDay(rest.toInt())
        val wall = LocalDateTime(day, time)
        val first = wall.toInstant(zone).toEpochMilliseconds()

        val later = first + 3_600_000L
        instant = if (Instant.fromEpochMilliseconds(later).toLocalDateTime(zone) == wall) later else first
    }

    private fun offsetAt(millis: Long): Long =
        zone.offsetAt(Instant.fromEpochMilliseconds(millis)).totalSeconds * 1000L

    private fun dow(date: LocalDate) = date.dayOfWeek.isoDayNumber % 7 + 1

    fun get(field: Int): Int {
        val t = local()
        return when (field) {
            ERA -> 1
            YEAR -> t.year
            MONTH -> t.month.number - 1
            DAY_OF_MONTH -> t.day
            DAY_OF_YEAR -> t.dayOfYear
            DAY_OF_WEEK -> dow(t.date)
            HOUR_OF_DAY -> t.hour
            HOUR -> t.hour % 12
            MINUTE -> t.minute
            SECOND -> t.second
            MILLISECOND -> millisOfSecond().toInt()
            WEEK_OF_YEAR -> weekOfYear(t.date)
            else -> throw IllegalArgumentException("field $field")
        }
    }

    private fun weekStart(date: LocalDate): LocalDate {
        val back = (dow(date) - firstDayOfWeek + 7) % 7
        return date.plus(DatePeriod(days = -back))
    }

    private fun weekOfYear(date: LocalDate): Int {
        fun firstWeekStart(year: Int): LocalDate {
            val jan1 = LocalDate(year, 1, 1)
            val start = weekStart(jan1)
            val daysInYear = 7 - (jan1.toEpochDays() - start.toEpochDays()).toInt()
            return if (daysInYear >= minimalDaysInFirstWeek) start else start.plus(DatePeriod(days = 7))
        }
        val next = firstWeekStart(date.year + 1)
        if (date >= next) return 1
        var first = firstWeekStart(date.year)
        if (date < first) first = firstWeekStart(date.year - 1)
        return ((date.toEpochDays() - first.toEpochDays()) / 7).toInt() + 1
    }

    fun set(field: Int, value: Int) {
        if (field !in setOf(YEAR, MONTH, DAY_OF_MONTH, DAY_OF_YEAR, DAY_OF_WEEK, HOUR_OF_DAY, HOUR, MINUTE, SECOND, MILLISECOND)) {
            throw IllegalArgumentException("field $field")
        }
        pending.remove(field)
        pending[field] = value
    }

    private fun complete() {
        if (pending.isEmpty()) return
        val sets = LinkedHashMap(pending)
        pending.clear()
        val t = Instant.fromEpochMilliseconds(instant).toLocalDateTime(zone)
        val y = (sets[YEAR] ?: t.year).toLong()
        var m = (sets[MONTH] ?: (t.month.number - 1)).toLong()
        var d = (sets[DAY_OF_MONTH] ?: t.day).toLong()
        val h = when {
            sets.containsKey(HOUR_OF_DAY) && (!sets.containsKey(HOUR) || sets.keys.indexOf(HOUR_OF_DAY) > sets.keys.indexOf(HOUR)) -> sets.getValue(HOUR_OF_DAY).toLong()
            sets.containsKey(HOUR) -> (t.hour / 12) * 12L + sets.getValue(HOUR)
            else -> t.hour.toLong()
        }
        val mi = (sets[MINUTE] ?: t.minute).toLong()
        val sec = (sets[SECOND] ?: t.second).toLong()
        val ms = (sets[MILLISECOND] ?: (((instant % 1000) + 1000) % 1000).toInt()).toLong()

        val dayFields = listOf(DAY_OF_YEAR, DAY_OF_MONTH, DAY_OF_WEEK).filter { it in sets }
        val last = dayFields.maxByOrNull { sets.keys.indexOf(it) }
        if (last == DAY_OF_YEAR) { m = 0; d = sets.getValue(DAY_OF_YEAR).toLong() }
        val yearShift = m.floorDiv(12L)
        val month = m.mod(12L).toInt() + 1
        var date = LocalDate((y + yearShift).toInt(), month, 1).plus(DatePeriod(days = (d - 1).toInt()))
        if (last == DAY_OF_WEEK) {
            val start = weekStart(date)
            date = start.plus(DatePeriod(days = (sets.getValue(DAY_OF_WEEK) - firstDayOfWeek + 7) % 7))
        }
        setLocal(date, h, mi, sec, ms)
    }

    fun set(year: Int, month: Int, day: Int) {
        set(YEAR, year); set(MONTH, month); set(DAY_OF_MONTH, day)
    }

    fun set(year: Int, month: Int, day: Int, hour: Int, minute: Int) {
        set(year, month, day); set(HOUR_OF_DAY, hour); set(MINUTE, minute)
    }

    fun set(year: Int, month: Int, day: Int, hour: Int, minute: Int, second: Int) {
        set(year, month, day, hour, minute); set(SECOND, second)
    }

    fun add(field: Int, amount: Int) {
        if (amount == 0) return
        val t = local()
        when (field) {
            YEAR, MONTH -> {
                val months = if (field == YEAR) amount * 12 else amount
                val total = t.year * 12L + (t.month.number - 1) + months
                val year = total.floorDiv(12L).toInt()
                val month = total.mod(12L).toInt() + 1
                val last = LocalDate(year, month, 1).plus(DatePeriod(months = 1)).plus(DatePeriod(days = -1)).day
                setLocal(LocalDate(year, month, minOf(t.day, last)), t.hour.toLong(), t.minute.toLong(), t.second.toLong(), millisOfSecond())
            }
            DAY_OF_MONTH, DAY_OF_YEAR, DAY_OF_WEEK, WEEK_OF_YEAR -> {
                val days = if (field == WEEK_OF_YEAR) amount * 7 else amount
                val oldOffset = offsetAt(instant)
                val timeOfDay = t.time.toMillisecondOfDay().toLong()
                val date = t.date.plus(DatePeriod(days = days))
                var next = date.toEpochDays() * 86_400_000L + timeOfDay - oldOffset
                val diff = oldOffset - offsetAt(next)
                if (diff != 0L) {
                    val moved = next + diff
                    if (Instant.fromEpochMilliseconds(moved).toLocalDateTime(zone).date == date) next = moved
                }
                instant = next
            }
            HOUR_OF_DAY, HOUR -> instant += amount * 3_600_000L
            MINUTE -> instant += amount * 60_000L
            SECOND -> instant += amount * 1_000L
            MILLISECOND -> instant += amount
            else -> throw IllegalArgumentException("field $field")
        }
    }

    fun getActualMaximum(field: Int): Int {
        val t = local()
        return when (field) {
            DAY_OF_MONTH -> LocalDate(t.year, t.month.number, 1).plus(DatePeriod(months = 1)).plus(DatePeriod(days = -1)).day
            DAY_OF_YEAR -> LocalDate(t.year, 12, 31).dayOfYear
            else -> throw IllegalArgumentException("field $field")
        }
    }

    fun before(other: Any?) = other is Calendar && timeInMillis < other.timeInMillis
    fun after(other: Any?) = other is Calendar && timeInMillis > other.timeInMillis

    fun clone(): Any = Calendar(zone, timeInMillis).also {
        it.firstDayOfWeek = firstDayOfWeek
        it.minimalDaysInFirstWeek = minimalDaysInFirstWeek
    }

    override fun equals(other: Any?) = other is Calendar && other.timeInMillis == timeInMillis && other.zone == zone
    override fun hashCode() = timeInMillis.hashCode()
}

class ParseException(message: String, val errorOffset: Int) : Exception(message)

class SimpleDateFormat(private val pattern: String, private val locale: Locale = Locale.getDefault()) {
    var timeZone: TimeZone = TimeZone.getDefault()

    fun format(date: Date): String = format(date.time)

    fun format(value: Any): String = when (value) {
        is Date -> format(value.time)
        is Number -> format(value.toLong())
        else -> throw IllegalArgumentException("Cannot format $value")
    }

    private fun format(millis: Long): String =
        formatDate(Instant.fromEpochMilliseconds(millis).toLocalDateTime(timeZone.zone), pattern, locale.isFrench)

    fun parse(text: String): Date? {
        var y = 1970; var mo = 1; var d = 1; var h = 0; var mi = 0; var s = 0
        var i = 0
        var p = 0
        while (p < pattern.length) {
            val c = pattern[p]
            if (c == '\'') {
                val end = pattern.indexOf('\'', p + 1).let { if (it < 0) pattern.length else it }
                val literal = pattern.substring(p + 1, end)
                if (!text.startsWith(literal, i)) throw ParseException("Unparseable date: \"$text\"", i)
                i += literal.length
                p = end + 1
                continue
            }
            if (!c.isLetter()) {
                if (i >= text.length || text[i] != c) throw ParseException("Unparseable date: \"$text\"", i)
                i++
                p++
                continue
            }
            var n = 1
            while (p + n < pattern.length && pattern[p + n] == c) n++
            p += n
            val start = i
            val nextIsLetter = p < pattern.length && pattern[p].isLetter()
            val maxDigits = if (nextIsLetter) n else Int.MAX_VALUE
            while (i < text.length && text[i].isDigit() && i - start < maxDigits) i++
            val number = text.substring(start, i).toIntOrNull() ?: throw ParseException("Unparseable date: \"$text\"", start)
            when (c) {
                'y' -> y = number
                'M' -> mo = number
                'd' -> d = number
                'H' -> h = number
                'm' -> mi = number
                's' -> s = number
                else -> throw ParseException("Unsupported pattern letter $c", start)
            }
        }
        val cal = Calendar.getInstance(timeZone)
        cal.set(y, mo - 1, d, h, mi, s)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.time
    }
}

object DateFormat {
    const val MEDIUM = 2

    fun getDateInstance(@Suppress("UNUSED_PARAMETER") style: Int, locale: Locale): SimpleDateFormat =
        SimpleDateFormat(if (locale.isFrench) "d MMM yyyy" else "MMM d, yyyy", locale)
}

fun frenchCollator(): Comparator<String> = compareBy<String> { app.etsprivate.platform.plainText(it) }.thenBy { it.lowercase() }
