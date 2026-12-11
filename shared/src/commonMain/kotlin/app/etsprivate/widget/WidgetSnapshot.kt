package app.etsprivate.widget

import androidx.compose.ui.graphics.toArgb
import app.etsprivate.ets.CourseColors
import app.etsprivate.ets.formatMark
import app.etsprivate.ets.sessionProgress
import app.etsprivate.json.JSONArray
import app.etsprivate.json.JSONObject
import app.etsprivate.platform.PlatformContext
import app.etsprivate.platform.Storage
import app.etsprivate.platform.joinPath
import app.etsprivate.res.R
import app.etsprivate.res.getString
import app.etsprivate.settings.Settings
import app.etsprivate.time.localToday
import app.etsprivate.time.nowMillis
import app.etsprivate.time.parseIsoDate
import app.etsprivate.ui.Clock
import kotlinx.datetime.daysUntil

object WidgetSnapshot {
    const val FILE = "widgets.json"

    fun path() = joinPath(Storage.filesDir(), FILE)

    private fun hex(acronym: String) =
        "#" + (CourseColors.forCourse(acronym).toArgb() and 0xFFFFFF).toString(16).padStart(6, '0')

    fun build(context: PlatformContext): String {
        val root = JSONObject().put("updated", nowMillis())

        val school = WidgetData.school(context)
        val classes = WidgetData.classes(context)
        val schedule = JSONObject()
            .put("title", if (classes?.tomorrow == true) "${context.getString(R.string.ets_schedule)} · ${context.getString(R.string.ets_tomorrow)}" else context.getString(R.string.ets_schedule))
            .put("empty", context.getString(R.string.ets_no_class_today))
        val rows = JSONArray()
        classes?.activities?.forEach { a ->
            val acronym = a.courseGroup.substringBefore('-')
            rows.put(
                JSONObject()
                    .put("course", a.courseGroup)
                    .put("kind", a.activityName)
                    .put("room", a.location)
                    .put("starts", Clock.hhmm(context, a.start.takeLast(8).take(5)))
                    .put("ends", Clock.hhmm(context, a.end.takeLast(8).take(5)))
                    .put("endsAt", a.end)
                    .put("color", hex(acronym)),
            )
        }
        root.put("schedule", schedule.put("classes", rows))

        val session = school?.currentSession
        val progress = JSONObject().put("empty", context.getString(R.string.ets_no_session))
        if (session != null) {
            val start = parseIsoDate(session.startDate)
            val end = parseIsoDate(session.endDate)
            val weeks = if (start == null || end == null) 0 else ((start.daysUntil(end) + 6) / 7).coerceAtLeast(1)
            val week = if (start == null || weeks == 0) 0 else (start.daysUntil(localToday()) / 7 + 1).coerceIn(1, weeks)
            progress.put("session", session.name)
                .put("fraction", sessionProgress(session).toDouble())
                .put("week", if (weeks > 0) context.getString(R.string.home_week_of, week, weeks) else "")
        }
        root.put("progress", progress)

        val percent = Settings.gradesAsPercent(context)
        val locale = app.etsprivate.compat.Locale.getDefault()
        val marks = JSONArray()
        WidgetData.marks(context).forEach { (course, evaluation) ->
            marks.put(
                JSONObject()
                    .put("title", evaluation.title)
                    .put("course", course.acronym)
                    .put("mark", formatMark(evaluation.mark, evaluation.outOf, percent, locale))
                    .put("color", hex(course.acronym)),
            )
        }
        root.put("marks", JSONObject().put("title", context.getString(R.string.ets_notes)).put("empty", context.getString(R.string.ets_no_grades_yet)).put("rows", marks))
        return root.toString()
    }

    fun write(context: PlatformContext) {
        runCatching { Storage.write(path(), build(context)) }
        onWritten?.invoke()
    }

    var onWritten: (() -> Unit)? = null
}
