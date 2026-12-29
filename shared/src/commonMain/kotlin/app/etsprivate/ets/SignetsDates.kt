package app.etsprivate.ets

import app.etsprivate.time.formatDate
import app.etsprivate.time.localNow

fun String.signetsMinute(): String = replace('T', ' ').take(16)

fun String.signetsHour(): String = signetsMinute().drop(11)

fun nowMinute(): String = formatDate(localNow(), "yyyy-MM-dd HH:mm", false)

fun termOrder(code: String): Int {
    val year = code.filter { it.isDigit() }.toIntOrNull() ?: 0
    val season = when (code.firstOrNull()?.uppercaseChar()) {
        'A' -> 2
        'E', 'É' -> 1
        else -> 0
    }
    return year * 3 + season
}

fun courseNamed(courses: List<SignetsCourse>, acronym: String, term: String?): SignetsCourse? {
    val taken = courses.filter { it.acronym.equals(acronym, ignoreCase = true) }
    return taken.firstOrNull { it.session == term } ?: taken.maxByOrNull { termOrder(it.session) }
}

fun marksSessionOf(sessions: List<SignetsSession>, today: String = isoToday()): SignetsSession? {
    val started = sessions.filter { it.startDate.take(10) <= today }
    return started.filter { it.endDate.take(10) >= today }.minByOrNull { it.startDate }
        ?: started.maxByOrNull { it.startDate }
        ?: sessions.minByOrNull { it.startDate }
}
