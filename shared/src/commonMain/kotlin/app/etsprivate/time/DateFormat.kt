package app.etsprivate.time

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.number

fun formatDate(dateTime: LocalDateTime, pattern: String, french: Boolean): String {
    val out = StringBuilder()
    var i = 0
    while (i < pattern.length) {
        val c = pattern[i]
        if (c == '\'') {
            val end = pattern.indexOf('\'', i + 1).let { if (it < 0) pattern.length else it }
            if (end == i + 1) out.append('\'') else out.append(pattern, i + 1, end)
            i = end + 1
            continue
        }
        if (!c.isLetter()) {
            out.append(c)
            i++
            continue
        }
        var n = 1
        while (i + n < pattern.length && pattern[i + n] == c) n++
        out.append(field(dateTime, c, n, french))
        i += n
    }
    return out.toString()
}

fun formatDate(date: LocalDate, pattern: String, french: Boolean): String =
    formatDate(LocalDateTime(date, LocalTime(0, 0)), pattern, french)

private fun field(t: LocalDateTime, letter: Char, count: Int, french: Boolean): String = when (letter) {
    'y' -> if (count == 2) (t.year % 100).pad(2) else t.year.toString()

    'M', 'L' -> when {
        count >= 4 -> monthName(t.month.number, french)
        count == 3 -> monthShort(t.month.number, french)
        else -> t.month.number.pad(count)
    }
    'd' -> t.day.pad(count)
    'E' -> when {
        count >= 5 -> dayNarrow(t.dayOfWeek, french)
        count == 4 -> dayName(t.dayOfWeek, french)
        else -> dayShort(t.dayOfWeek, french)
    }
    'H' -> t.hour.pad(count)
    'h' -> (if (t.hour % 12 == 0) 12 else t.hour % 12).pad(count)
    'a' -> if (t.hour < 12) "AM" else "PM"
    'm' -> t.minute.pad(count)
    's' -> t.second.pad(count)
    else -> letter.toString().repeat(count)
}

private fun Int.pad(width: Int) = toString().padStart(width, '0')

private val monthsFr = listOf("janvier", "février", "mars", "avril", "mai", "juin", "juillet", "août",
    "septembre", "octobre", "novembre", "décembre")
private val monthsEn = listOf("January", "February", "March", "April", "May", "June", "July", "August",
    "September", "October", "November", "December")
private val monthsShortFr = listOf("janv.", "févr.", "mars", "avr.", "mai", "juin", "juil.", "août",
    "sept.", "oct.", "nov.", "déc.")
private val monthsShortEn = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
private val daysFr = listOf("lundi", "mardi", "mercredi", "jeudi", "vendredi", "samedi", "dimanche")
private val daysEn = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
private val daysShortFr = listOf("lun.", "mar.", "mer.", "jeu.", "ven.", "sam.", "dim.")
private val daysShortEn = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
private val daysNarrowFr = listOf("L", "M", "M", "J", "V", "S", "D")
private val daysNarrowEn = listOf("M", "T", "W", "T", "F", "S", "S")

fun monthName(month: Int, french: Boolean) = (if (french) monthsFr else monthsEn)[month - 1]
fun monthShort(month: Int, french: Boolean) = (if (french) monthsShortFr else monthsShortEn)[month - 1]
fun dayName(day: DayOfWeek, french: Boolean) = (if (french) daysFr else daysEn)[day.ordinal]
fun dayShort(day: DayOfWeek, french: Boolean) = (if (french) daysShortFr else daysShortEn)[day.ordinal]
fun dayNarrow(day: DayOfWeek, french: Boolean) = (if (french) daysNarrowFr else daysNarrowEn)[day.ordinal]

fun parseIsoDate(s: String): LocalDate? = runCatching { LocalDate.parse(s.trim().take(10)) }.getOrNull()

fun parseIsoDateTime(s: String): LocalDateTime? {
    val t = s.trim().replace(' ', 'T')
    val withSeconds = if (Regex("""^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}$""").matches(t)) "$t:00" else t.take(19)
    return runCatching { LocalDateTime.parse(withSeconds) }.getOrNull()
}
