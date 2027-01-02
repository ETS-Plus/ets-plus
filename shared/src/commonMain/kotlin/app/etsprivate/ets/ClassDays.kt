package app.etsprivate.ets

import app.etsprivate.platform.PlatformContext
import app.etsprivate.platform.isFrench
import app.etsprivate.platform.plainText
import app.etsprivate.res.R
import app.etsprivate.res.getString
import app.etsprivate.time.formatDate
import app.etsprivate.time.localToday
import app.etsprivate.time.parseIsoDate
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

fun nextClassDay(classes: List<SignetsActivityOccurrence>, today: String = isoToday()): String? =
    classes.map { it.start.take(10) }.filter { it > today }.minOrNull()

fun dayAheadLabel(context: PlatformContext, iso: String): String {
    val day = parseIsoDate(iso) ?: return context.getString(R.string.ets_tomorrow)
    return dayAheadPattern(localToday(), day)?.let { pattern -> formatDate(day, pattern, isFrench()).replaceFirstChar { it.titlecase() } }
        ?: context.getString(R.string.ets_tomorrow)
}

internal fun dayAheadPattern(today: LocalDate, day: LocalDate): String? {
    val ahead = today.daysUntil(day)
    return if (ahead == 1) null else if (ahead > 6) "EEEE d MMMM" else "EEEE"
}

fun evaluationDate(context: PlatformContext, course: SignetsCourse, evaluation: SignetsEvaluation): String? =
    GradeDates.gradeDate(context, course.session, course.acronym, course.group, evaluation.title)
        ?: FinalExams.dateOf(context, course.session, course.acronym, evaluation.title)
        ?: evaluation.targetDate?.take(10)?.takeIf { isIsoDate(it) }

internal fun isSatInClass(title: String): Boolean =
    Regex("\\b(exam|examen|examens|intra|test|tests|minitest|quiz)\\b").containsMatchIn(plainText(title)) || FinalExams.isFinalExam(title)

fun evaluationHours(context: PlatformContext, course: SignetsCourse, title: String, day: String, classes: List<SignetsActivityOccurrence>): Pair<String, String>? {
    if (!isSatInClass(title)) return null
    val scheduled = if (FinalExams.isFinalExam(title)) FinalExams.sittings(context, course.session, course.acronym) else emptyList()
    val hours = scheduled.filter { it.date == day }.map { it.start to it.end }.ifEmpty {
        classes.filter { it.start.take(10) == day && it.acronym.equals(course.acronym, ignoreCase = true) }
            .map { it.start.signetsHour() to it.end.signetsHour() }
    }
    return if (hours.isEmpty()) null else hours.minOf { it.first } to hours.maxOf { it.second }
}

fun evaluationEnd(context: PlatformContext, course: SignetsCourse, title: String, day: String, classes: List<SignetsActivityOccurrence>): String? =
    evaluationHours(context, course, title, day, classes)?.second

fun scheduledFinals(context: PlatformContext, courses: List<SignetsCourse>): List<SignetsActivityOccurrence> =
    courses.flatMap { course ->
        FinalExams.sittings(context, course.session, course.acronym).map { sitting ->
            SignetsActivityOccurrence(
                courseGroup = "${course.acronym}-${course.group}",
                courseName = course.title.ifBlank { course.acronym },
                activityName = context.getString(R.string.ets_final_exam),
                location = "",
                start = "${sitting.date} ${sitting.start}:00",
                end = "${sitting.date} ${sitting.end}:00",
            )
        }
    }

fun withFinals(listed: List<SignetsActivityOccurrence>, finals: List<SignetsActivityOccurrence>): List<SignetsActivityOccurrence> =
    listed + finals.filter { exam -> listed.none { it.acronym == exam.acronym && it.start < exam.end && exam.start < it.end } }

fun newestMark(context: PlatformContext, course: SignetsCourse, summary: SignetsCourseSummary?): SignetsEvaluation? =
    newestMark(summary?.evaluations.orEmpty()) { evaluationDate(context, course, it) }

internal fun newestMark(evaluations: List<SignetsEvaluation>, dateOf: (SignetsEvaluation) -> String?): SignetsEvaluation? {
    val marked = evaluations.filter { it.mark != null }
    return marked.filter { dateOf(it) != null }.maxByOrNull { dateOf(it)!! } ?: marked.lastOrNull()
}
