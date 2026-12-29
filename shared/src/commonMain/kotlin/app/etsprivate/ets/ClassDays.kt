package app.etsprivate.ets

import app.etsprivate.platform.PlatformContext
import app.etsprivate.platform.isFrench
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

fun newestMark(context: PlatformContext, course: SignetsCourse, summary: SignetsCourseSummary?): SignetsEvaluation? =
    newestMark(summary?.evaluations.orEmpty()) { evaluationDate(context, course, it) }

internal fun newestMark(evaluations: List<SignetsEvaluation>, dateOf: (SignetsEvaluation) -> String?): SignetsEvaluation? {
    val marked = evaluations.filter { it.mark != null }
    return marked.filter { dateOf(it) != null }.maxByOrNull { dateOf(it)!! } ?: marked.lastOrNull()
}
