package app.etsprivate.ets

import androidx.compose.runtime.mutableIntStateOf
import app.etsprivate.json.JSONArray
import app.etsprivate.json.JSONObject
import app.etsprivate.platform.PlatformContext as Context
import app.etsprivate.platform.httpClient
import app.etsprivate.platform.plainText
import app.etsprivate.platform.platformName
import app.etsprivate.platform.prefs
import app.etsprivate.res.R
import app.etsprivate.res.getString
import app.etsprivate.widget.WidgetData
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.readRawBytes
import kotlin.concurrent.Volatile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

object FinalExams {
    private const val PAGE = "https://www.etsmtl.ca/etudier-a-lets/horaire-des-examens-finaux"
    private const val PREFS = "final_exams"
    private const val KEY = "json"
    private const val KEY_ASKED = "asked"

    private val revisionState = mutableIntStateOf(0)

    val revision: Int get() = revisionState.intValue

    suspend fun refresh(context: Context): Boolean = withContext(Dispatchers.IO) {
        val page = get(PAGE)?.decodeToString() ?: return@withContext false
        val href = Regex("href=\"([^\"]*horaire-?examen[^\"]*\\.pdf[^\"]*)\"", RegexOption.IGNORE_CASE).find(page)
            ?.groupValues?.get(1)?.replace("&amp;", "&")

            ?: return@withContext true.also { context.prefs(PREFS).putBoolean(KEY_ASKED, true) }
        val url = if (href.startsWith("http")) href else "https://www.etsmtl.ca" + (if (href.startsWith("/")) "" else "/") + href
        val stored = load(context)
        if (stored?.url == url) return@withContext true
        val pdf = get(url) ?: return@withContext false

        val schedule = ExamSchedulePdf.parse(pdf) ?: return@withContext true
        val before = mine(context, stored?.schedule)

        val news = stored != null || context.prefs(PREFS).getBoolean(KEY_ASKED, false)
        save(context, Stored(url, schedule))
        revisionState.intValue++
        val after = mine(context, schedule)
        if (news && after.isNotEmpty() && after != before) {
            val again = stored?.schedule?.session == schedule.session && before.isNotEmpty()
            Notices.show(
                context,
                Notice(
                    NoticeKind.EXAM_SCHEDULE, "exam-schedule",
                    context.getString(if (again) R.string.notice_exams_changed else R.string.notice_exams_posted),
                    (if (again) after - before.toSet() + (before - after.toSet()) else after).map { it.acronym }.distinct().joinToString(", "),
                ),
            )
        }
        true
    }

    private fun mine(context: Context, schedule: ExamSchedulePdf.Schedule?): List<ExamSchedulePdf.Exam> {
        val courses = WidgetData.school(context)?.courses.orEmpty().filter { it.session == schedule?.session }.map { it.acronym.uppercase() }
        return schedule?.exams.orEmpty().filter { it.acronym.uppercase() in courses }
    }

    fun sittings(context: Context, session: String, acronym: String): List<ExamSchedulePdf.Exam> {
        revisionState.intValue
        val schedule = load(context)?.schedule?.takeIf { it.session == session } ?: return emptyList()
        return schedule.exams.filter { it.acronym.equals(acronym, ignoreCase = true) }
            .sortedWith(compareBy({ it.date }, { it.start }))
    }

    fun dateOf(context: Context, session: String, acronym: String, title: String): String? =
        if (isFinalExam(title)) sittings(context, session, acronym).firstOrNull()?.date else null

    fun isFinalExam(title: String): Boolean {
        val plain = plainText(title).trim()
        return "final" in plain && ("exam" in plain || plain == "final")
    }

    private suspend fun get(url: String): ByteArray? = runCatching {
        val response = httpClient.get(url) { header("User-Agent", "ETS+ (${platformName})") }
        if (response.status.value in 200..299) response.readRawBytes() else null
    }.getOrNull()

    private class Stored(val url: String, val schedule: ExamSchedulePdf.Schedule)

    @Volatile private var cached: Stored? = null

    private fun load(context: Context): Stored? {
        cached?.let { return it }
        val raw = context.prefs(PREFS).getString(KEY, null) ?: return null
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        val exams = root.optJSONArray("exams") ?: return null
        val list = (0 until exams.length()).mapNotNull { exams.optJSONObject(it) }.map {
            ExamSchedulePdf.Exam(it.optString("acronym"), it.optString("date"), it.optString("start"), it.optString("end"))
        }
        return Stored(
            root.optString("url"),
            ExamSchedulePdf.Schedule(root.optString("session"), root.optBoolean("final"), list),
        ).also { cached = it }
    }

    private fun save(context: Context, stored: Stored) {
        val exams = JSONArray()
        stored.schedule.exams.forEach {
            exams.put(JSONObject().put("acronym", it.acronym).put("date", it.date).put("start", it.start).put("end", it.end))
        }
        val root = JSONObject()
            .put("url", stored.url)
            .put("session", stored.schedule.session)
            .put("final", stored.schedule.final)
            .put("exams", exams)
        context.prefs(PREFS).putString(KEY, root.toString())
        cached = stored
    }
}
