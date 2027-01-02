package app.etsprivate.ets

import app.etsprivate.cache.TextCache
import app.etsprivate.platform.PlatformContext
import app.etsprivate.platform.isFrench
import app.etsprivate.platform.plainText
import app.etsprivate.res.R
import app.etsprivate.res.StringKey
import app.etsprivate.res.getString
import app.etsprivate.settings.Settings
import app.etsprivate.time.formatDate
import app.etsprivate.time.localDateTimeOf
import app.etsprivate.time.localToday
import app.etsprivate.time.nowMillis
import app.etsprivate.time.parseIsoDate
import app.etsprivate.ui.Clock
import app.etsprivate.widget.WidgetData
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant

enum class NoticeKind(val id: String, val label: StringKey, val onAtFirst: Boolean, val timing: StringKey? = null) {
    MAIL("mail", R.string.mail_notification_channel, true),
    GRADES("grades", R.string.ets_notification_channel, true),
    EXAMS("exams", R.string.notice_exams, true, R.string.notice_week_and_day),
    EXAM_SCHEDULE("exam_schedule", R.string.notice_exam_schedule, true),
    CLASS_CHANGES("class_changes", R.string.notice_class_changes, true),
    DUE("due", R.string.notice_due, false, R.string.notice_day_before),
    NEXT_CLASS("next_class", R.string.notice_next_class, false, R.string.notice_half_hour),
    REFUNDS("refunds", R.string.notice_refunds, false, R.string.notice_week_and_day),
    COURSE_REVIEWS("course_reviews", R.string.notice_course_reviews, false),
    ENCOURAGEMENT("encouragement", R.string.notice_encouragement, false, R.string.notice_two_hours),
}

data class Notice(
    val kind: NoticeKind,

    val id: String,
    val title: String,
    val text: String,
    val at: Long = 0,
    val until: Long = Long.MAX_VALUE,

    val course: String? = null,
    val evaluation: String? = null,
)

interface Notifier {
    fun show(context: PlatformContext, notice: Notice)

    fun schedule(context: PlatformContext, notices: List<Notice>)

    fun clear(context: PlatformContext)
}

object Notices {
    var notifier: Notifier? = null

    fun on(context: PlatformContext, kind: NoticeKind): Boolean = Settings.getNotice(context, kind.id, kind.onAtFirst)

    fun setOn(context: PlatformContext, kind: NoticeKind, on: Boolean) = Settings.setNotice(context, kind.id, on)

    fun show(context: PlatformContext, notice: Notice) {
        if (on(context, notice.kind)) notifier?.show(context, notice)
    }

    suspend fun refresh(context: PlatformContext) = withContext(Dispatchers.IO) {
        notifier?.schedule(context, plan(context))
    }

    fun plan(context: PlatformContext, now: Long = nowMillis()): List<Notice> = reminders(context).filter { it.at > now }

    fun reminders(context: PlatformContext, now: Long = nowMillis()): List<Notice> {
        val wanted = NoticeKind.entries.filter { on(context, it) }.toSet()
        val data = WidgetData.school(context) ?: return emptyList()
        val session = data.currentSession ?: return emptyList()
        val courses = data.courses.filter { it.session == session.shortName }
        val classes = WidgetData.termClasses(context, data).orEmpty()
        val out = mutableListOf<Notice>()

        if (wanted.any { it == NoticeKind.EXAMS || it == NoticeKind.DUE || it == NoticeKind.ENCOURAGEMENT }) {
            upcoming(context, courses, courses.associate { summaryKey(it) to cachedSummary(it) }, 120, classes).forEach { item ->
                val day = parseIsoDate(item.iso) ?: return@forEach
                val sat = isSatInClass(item.title)
                val kind = if (sat) NoticeKind.EXAMS else NoticeKind.DUE
                val id = "${item.course.acronym}|${item.title}"

                fun tell(kind: NoticeKind, id: String, title: String, text: String, at: Long) {
                    out += Notice(kind, id, title, text, at, millis(day, item.start ?: "23:59"), item.course.acronym, item.title)
                }
                val name = "${item.course.acronym} · ${item.title}"
                val hour = item.start?.let { " · " + Clock.hhmm(context, it) }.orEmpty()
                if (kind in wanted) {
                    tell(kind, "$id|1", name, context.getString(R.string.ets_tomorrow) + hour, millis(day.minus(DatePeriod(days = 1)), EVENING))
                    if (sat) tell(kind, "$id|7", name, longDay(day) + hour, millis(day.minus(DatePeriod(days = 7)), EVENING))
                }
                if (NoticeKind.ENCOURAGEMENT in wanted && isBigExam(item.title)) {
                    val start = minutesOf(item.start.orEmpty()) ?: (10 * 60)
                    tell(NoticeKind.ENCOURAGEMENT, "$id|0", context.getString(cheer(day)), name + hour, millis(day, clockText((start - 120).coerceAtLeast(7 * 60))))
                }
            }
        }
        if (NoticeKind.NEXT_CLASS in wanted) {
            val until = localToday().plus(DatePeriod(days = 7)).toString()
            classes.filter { it.start.signetsMinute() > nowMinute() && it.start.take(10) <= until }.forEach { c ->
                val day = parseIsoDate(c.start) ?: return@forEach
                val start = millis(day, c.start.signetsHour())
                out += Notice(
                    NoticeKind.NEXT_CLASS, "class|${c.start}|${c.courseGroup}", "${c.courseGroup} · ${c.activityName}",
                    listOf(Clock.hhmm(context, c.start.signetsHour()), c.location).filter { it.isNotBlank() }.joinToString(" · "),
                    at = start - HALF_HOUR, until = start,
                )
            }
        }
        if (NoticeKind.REFUNDS in wanted) {
            keptRefunds().filter { it.second.canCancel }
                .mapNotNull { (item, status) -> status.window?.let { lastDayIn(it, localToday()) }?.let { it to item } }
                .groupBy({ it.first }, { it.second })
                .forEach { (last, fees) ->
                    val day = parseIsoDate(last) ?: return@forEach
                    val names = fees.joinToString(", ") { context.getString(it.label) }
                    listOf(7, 1).forEach { ahead ->
                        out += Notice(
                            NoticeKind.REFUNDS, "refunds|$last|$ahead", context.getString(R.string.notice_refunds_until, longDay(day)), names,
                            at = millis(day.minus(DatePeriod(days = ahead)), EVENING), until = millis(day, "23:59"),
                        )
                    }
                }
        }
        if (NoticeKind.COURSE_REVIEWS in wanted) {
            CourseReviews.kept(session.shortName).filter { !it.done }.groupBy { it.start to it.end }.forEach { (days, reviews) ->
                val first = parseIsoDate(days.first) ?: return@forEach
                val last = parseIsoDate(days.second) ?: return@forEach
                val names = reviews.map { it.acronym }.distinct().joinToString(", ")
                val title = context.getString(R.string.notice_course_reviews_until, longDay(last))
                listOf(first to NOON, last.minus(DatePeriod(days = 1)) to EVENING).forEachIndexed { i, (day, hour) ->
                    out += Notice(NoticeKind.COURSE_REVIEWS, "reviews|${days.first}|$i", title, names, millis(day, hour), millis(last, "23:59"))
                }
            }
        }
        return out.filter { it.until > now }.sortedBy { it.at }
    }

    private fun longDay(day: LocalDate) =
        formatDate(day, "EEEE d MMMM", isFrench()).let { if (isFrench()) it else it.replaceFirstChar { c -> c.titlecase() } }

    private fun millis(day: LocalDate, clock: String): Long {
        val minutes = (minutesOf(clock) ?: 0).coerceAtMost(24 * 60 - 1)
        return LocalDateTime(day, LocalTime(minutes / 60, minutes % 60)).toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()
    }

    private const val EVENING = "17:00"
    private const val NOON = "12:00"
    private const val HALF_HOUR = 30 * 60 * 1000L
}

internal fun cachedSummary(course: SignetsCourse): SignetsCourseSummary? =
    TextCache.read("ets/elementsEvaluation/${summaryKey(course)}")?.let { runCatching { decodeSummary(it) }.getOrNull() }

internal fun isBigExam(title: String): Boolean =
    FinalExams.isFinalExam(title) || Regex("\\b(exam|examen|intra|midterm)\\b").containsMatchIn(plainText(title))

private val CHEERS = listOf(
    R.string.cheer_1, R.string.cheer_2, R.string.cheer_3, R.string.cheer_4, R.string.cheer_5,
    R.string.cheer_6, R.string.cheer_7, R.string.cheer_8, R.string.cheer_9, R.string.cheer_10,
    R.string.cheer_11, R.string.cheer_12, R.string.cheer_13, R.string.cheer_14, R.string.cheer_15,
    R.string.cheer_16, R.string.cheer_17, R.string.cheer_18, R.string.cheer_19, R.string.cheer_20,
)

fun cheer(day: LocalDate): StringKey = CHEERS.random(Random(day.toEpochDays().toInt()))

private val MONTHS = listOf(
    "janvier|january", "fevrier|february", "mars|march", "avril|april", "mai|may", "juin|june", "juillet|july",
    "aout|august", "septembre|september", "octobre|october", "novembre|november", "decembre|december",
)

fun lastDayIn(text: String, from: LocalDate): String? {
    Regex("\\d{4}-\\d{2}-\\d{2}").findAll(text).lastOrNull()?.let { return it.value }
    val names = MONTHS.joinToString("|")
    val (d, m, y) = Regex("(\\d{1,2})(?:er)?\\s+($names)(?:\\s+(\\d{4}))?").findAll(plainText(text)).lastOrNull()?.destructured ?: return null
    val month = MONTHS.indexOfFirst { m in it.split("|") } + 1
    fun on(year: Int) = runCatching { LocalDate(year, month, d.toInt()) }.getOrNull()
    val day = y.toIntOrNull()?.let { on(it) } ?: on(from.year)?.let { if (it < from) on(from.year + 1) else it }
    return day?.toString()
}
