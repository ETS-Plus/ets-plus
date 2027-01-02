package app.etsprivate.widget

import app.etsprivate.platform.PlatformContext as Context

import app.etsprivate.cache.TextCache
import app.etsprivate.cache.mapObjects
import app.etsprivate.ets.EtsData
import app.etsprivate.ets.SignetsActivityOccurrence
import app.etsprivate.ets.SignetsCourse
import app.etsprivate.ets.SignetsEvaluation
import app.etsprivate.ets.activityFromJson
import app.etsprivate.ets.courseSummaryFromJson
import app.etsprivate.ets.decodeEtsData
import app.etsprivate.ets.marksSessionOf
import app.etsprivate.ets.nowMinute
import app.etsprivate.ets.scheduledFinals
import app.etsprivate.ets.sessionActivitiesKey
import app.etsprivate.ets.withFinals
import app.etsprivate.ets.signetsMinute
import app.etsprivate.ets.summaryKey
import app.etsprivate.json.JSONArray
import app.etsprivate.json.JSONObject
import app.etsprivate.ets.dayAheadLabel
import app.etsprivate.ets.isoToday
import app.etsprivate.ets.newestMark
import app.etsprivate.ets.nextClassDay
import app.etsprivate.time.formatDate
import app.etsprivate.time.localDateTimeOf

object WidgetData {
    class Classes(val ahead: String?, val activities: List<SignetsActivityOccurrence>)

    fun school(context: Context): EtsData? =
        TextCache.read("ets/home")?.let { runCatching { decodeEtsData(it) }.getOrNull() }

    fun classes(context: Context): Classes? {
        val data = school(context) ?: return null
        val all = termClasses(context, data) ?: return null

        val today = isoToday()
        fun on(day: String) = all.filter { it.start.startsWith(day) }.sortedBy { it.start }
        val todays = on(today)

        if (todays.any { it.end.signetsMinute() > nowMinute() }) return Classes(null, todays)
        val next = nextClassDay(all, today) ?: return Classes(null, todays)
        return Classes(dayAheadLabel(context, next), on(next))
    }

    fun termClasses(context: Context, data: EtsData): List<SignetsActivityOccurrence>? {
        val session = data.currentSession ?: return null
        val raw = TextCache.read(sessionActivitiesKey(session)) ?: return null
        val listed = runCatching { JSONArray(raw).mapObjects { activityFromJson(it) } }.getOrNull() ?: return null
        return withFinals(listed, scheduledFinals(context, data.courses.filter { it.session == session.shortName }))
    }

    fun classAfter(context: Context, millis: Long): SignetsActivityOccurrence? {
        val at = formatDate(localDateTimeOf(millis), "yyyy-MM-dd HH:mm", false)
        return school(context)?.let { termClasses(context, it) }.orEmpty()
            .filter { it.start.take(10) == at.take(10) && it.end.signetsMinute() > at }.minByOrNull { it.start }
    }

    fun marks(context: Context, limit: Int = 4): List<Pair<SignetsCourse, SignetsEvaluation>> {
        val data = school(context) ?: return emptyList()

        val term = marksSessionOf(data.sessions)?.shortName
        val courses = data.courses.filter { it.session == term }.ifEmpty { data.courses }
        return courses
            .mapNotNull { course ->
                val raw = TextCache.read("ets/elementsEvaluation/${summaryKey(course)}")
                val summary = raw?.takeIf { it != "null" }
                    ?.let { runCatching { courseSummaryFromJson(JSONObject(it)) }.getOrNull() }
                newestMark(context, course, summary)?.let { course to it }
            }
            .take(limit)
    }
}
