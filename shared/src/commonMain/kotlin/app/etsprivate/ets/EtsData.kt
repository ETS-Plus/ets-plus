package app.etsprivate.ets

import app.etsprivate.cache.MemoryCache
import app.etsprivate.cache.mapObjects
import app.etsprivate.json.JSONArray
import app.etsprivate.json.JSONObject
import app.etsprivate.platform.PlatformContext as Context

data class EtsData(
    val profile: SignetsProfile,
    val programs: List<SignetsProgram>,
    val sessions: List<SignetsSession>,
    val courses: List<SignetsCourse>,
    val currentSession: SignetsSession?,
    val replacedDays: List<SignetsReplacedDay>,
)

fun EtsData.encode(): String = JSONObject()
    .put("profile", profile.toJson())
    .put("programs", JSONArray(programs.map { it.toJson() }))
    .put("sessions", JSONArray(sessions.map { it.toJson() }))
    .put("courses", JSONArray(courses.map { it.toJson() }))
    .put("replacedDays", JSONArray(replacedDays.map { it.toJson() }))
    .toString()

fun decodeEtsData(json: String): EtsData {
    val o = JSONObject(json)
    val sessions = o.getJSONArray("sessions").mapObjects { sessionFromJson(it) }
    return EtsData(
        profile = profileFromJson(o.getJSONObject("profile")),
        programs = o.getJSONArray("programs").mapObjects { programFromJson(it) },
        sessions = sessions,
        courses = o.getJSONArray("courses").mapObjects { courseFromJson(it) },
        currentSession = currentSessionOf(sessions),
        replacedDays = o.getJSONArray("replacedDays").mapObjects { replacedDayFromJson(it) },
    )
}

fun summaryKey(course: SignetsCourse) = "${course.session}-${course.acronym}-${course.group}"

fun datedEvaluations(context: Context, session: String): List<SharedExam> {
    val data = MemoryCache.get<EtsData>("ets/home")
        ?: app.etsprivate.cache.DiskCache.read(context, "ets/home")?.let { runCatching { decodeEtsData(it) }.getOrNull() }
        ?: return emptyList()
    return data.courses.filter { it.session == session }.flatMap { course ->
        val key = summaryKey(course)
        val summary = MemoryCache.get<SignetsCourseSummary?>("ets/elementsEvaluation/$key")
            ?: app.etsprivate.cache.DiskCache.read(context, "ets/elementsEvaluation/$key")?.let { runCatching { decodeSummary(it) }.getOrNull() }
        summary?.evaluations.orEmpty().filter { !it.ignored }.mapNotNull { e ->
            val date = GradeDates.gradeDate(context, course.session, course.acronym, course.group, e.title)
                ?: FinalExams.dateOf(context, course.session, course.acronym, e.title)
                ?: e.targetDate?.take(10)?.takeIf { isIsoDate(it) } ?: return@mapNotNull null
            SharedExam(course.acronym, e.title, date)
        }
    }
}

fun encodeSummary(summary: SignetsCourseSummary?): String = summary?.toJson()?.toString() ?: "null"
fun decodeSummary(json: String): SignetsCourseSummary? =
    if (json == "null") null else courseSummaryFromJson(JSONObject(json))
