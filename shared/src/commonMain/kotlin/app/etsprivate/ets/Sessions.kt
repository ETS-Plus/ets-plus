package app.etsprivate.ets

import app.etsprivate.time.localToday
import app.etsprivate.time.nowMillis
import app.etsprivate.time.parseIsoDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn

fun currentSessionOf(sessions: List<SignetsSession>): SignetsSession? {
    val today = localToday().toString()
    val active = sessions.filter { it.endDate.take(10) >= today }
    return active.minByOrNull { it.startDate } ?: sessions.maxByOrNull { it.startDate }
}

fun sessionProgress(session: SignetsSession): Float {
    val zone = TimeZone.currentSystemDefault()
    val start = parseIsoDate(session.startDate)?.atStartOfDayIn(zone)?.toEpochMilliseconds() ?: return 0f
    val end = parseIsoDate(session.endDate)?.atStartOfDayIn(zone)?.toEpochMilliseconds() ?: return 0f
    if (end <= start) return 0f
    val now = nowMillis()
    return ((now - start).toFloat() / (end - start).toFloat()).coerceIn(0f, 1f)
}
