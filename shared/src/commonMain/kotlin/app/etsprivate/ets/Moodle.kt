package app.etsprivate.ets

import androidx.compose.runtime.mutableIntStateOf
import app.etsprivate.auth.TokenSet
import app.etsprivate.auth.TokenStore
import app.etsprivate.cache.MemoryCache
import app.etsprivate.cache.TextCache
import app.etsprivate.cache.mapObjects
import app.etsprivate.demo.DemoState
import app.etsprivate.json.JSONArray
import app.etsprivate.json.JSONObject
import app.etsprivate.mail.proto.htmlToText
import app.etsprivate.platform.PlatformContext
import app.etsprivate.platform.httpClient
import app.etsprivate.platform.httpText
import app.etsprivate.platform.plainText
import app.etsprivate.time.localDateTimeOf
import app.etsprivate.time.nowMillis
import io.ktor.client.request.forms.submitForm
import io.ktor.client.statement.readRawBytes
import io.ktor.http.isSuccess
import io.ktor.http.parameters
import kotlin.io.encoding.Base64
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

data class MoodleDue(
    val acronym: String, val title: String, val date: String, val time: String, val url: String,

    val session: String = "",
) {
    fun isOf(course: SignetsCourse) = acronym.equals(course.acronym, ignoreCase = true) && (session.isBlank() || session == course.session)
}

data class MoodleCourse(val id: Long, val acronym: String, val name: String, val current: Boolean)

data class MoodleFile(val name: String, val url: String, val type: String, val size: Long)

data class MoodleItem(val name: String, val kind: String, val url: String, val files: List<MoodleFile>)

data class MoodleSection(val name: String, val text: String, val items: List<MoodleItem>)

data class MoodleNews(val id: Long, val title: String, val author: String, val at: Long, val text: String)

class MoodleException(val code: String, message: String) : Exception(message)

object Moodle {
    const val SITE = "https://ena.etsmtl.ca"
    const val ACCOUNT = "moodle"
    const val REDIRECT = "moodlemobile://token="
    private const val DUE = "ets/moodle/due"

    private val revisionState = mutableIntStateOf(0)

    val revision: Int get() = revisionState.intValue

    fun token(context: PlatformContext): String? = TokenStore.load(context, ACCOUNT)?.accessToken

    fun signInUrl() = "$SITE/admin/tool/mobile/launch.php?service=moodle_mobile_app&passport=${Random.nextInt(1, Int.MAX_VALUE)}&urlscheme=${REDIRECT.substringBefore(':')}"

    internal fun tokenIn(answer: String): String? = runCatching {
        Base64.withPadding(Base64.PaddingOption.PRESENT_OPTIONAL).decode(answer.trimEnd('/', '#')).decodeToString().split(":::")[1]
    }.getOrNull()?.takeIf { it.isNotBlank() }

    fun signIn(context: PlatformContext, answer: String): Boolean {
        val token = tokenIn(answer) ?: return false
        TokenStore.save(context, ACCOUNT, TokenSet(token, null, null, null))
        return true
    }

    private suspend fun call(context: PlatformContext, function: String, arguments: Map<String, String> = emptyMap()): String = withContext(Dispatchers.IO) {
        DemoState.answers?.let { return@withContext it.moodle(function, arguments) }
        val token = token(context) ?: throw MoodleException("invalidtoken", "signed out")
        val text = httpText(
            "$SITE/webservice/rest/server.php",
            mapOf("wstoken" to token, "wsfunction" to function, "moodlewsrestformat" to "json") + arguments,
        )
        if (text.startsWith("{\"exception\"")) {
            val error = JSONObject(text)

            if (error.optString("errorcode") == "invalidtoken" && token(context) == token) {
                TokenStore.clear(context, ACCOUNT)

                keepDues("")
            }
            throw MoodleException(error.optString("errorcode"), error.optString("message"))
        }
        text
    }

    suspend fun courses(context: PlatformContext): String {
        val user = JSONObject(call(context, "core_webservice_get_site_info")).getLong("userid")
        return call(context, "core_enrol_get_users_courses", mapOf("userid" to user.toString()))
    }

    suspend fun contents(context: PlatformContext, course: Long): String =
        call(context, "core_course_get_contents", mapOf("courseid" to course.toString()))

    suspend fun news(context: PlatformContext, course: Long): String {
        val forums = JSONArray(call(context, "mod_forum_get_forums_by_courses", mapOf("courseids[0]" to course.toString())))
        val forum = forums.mapObjects { it }.firstOrNull { it.optString("type") == "news" } ?: return """{"discussions":[]}"""
        return call(context, "mod_forum_get_forum_discussions", mapOf("forumid" to forum.getLong("id").toString(), "perpage" to "20"))
    }

    suspend fun refreshDue(context: PlatformContext) {
        if (token(context) == null) return
        val from = nowMillis() / 1000 - 14 * 24 * 3600
        val text = call(context, "core_calendar_get_action_events_by_timesort", mapOf("timesortfrom" to from.toString(), "limitnum" to "50"))
        moodleDues(text)
        if (MemoryCache.get<String>(DUE) == text) return
        withContext(Dispatchers.IO) { keepDues(text) }
    }

    private fun keepDues(text: String) {
        MemoryCache.put(DUE, text)
        TextCache.write(DUE, text)
        revisionState.intValue++
    }

    const val OPEN_COURSE = "ets/moodle/open"

    fun dues(): List<MoodleDue> {
        val text = MemoryCache.get<String>(DUE) ?: TextCache.read(DUE)?.also { MemoryCache.put(DUE, it) } ?: return emptyList()
        return runCatching { moodleDues(text) }.getOrDefault(emptyList())
    }

    suspend fun file(context: PlatformContext, file: MoodleFile): ByteArray = withContext(Dispatchers.IO) {
        if (DemoState.answers != null) return@withContext "${file.name}\n".encodeToByteArray()
        val token = token(context) ?: throw MoodleException("invalidtoken", "signed out")

        check(file.url.startsWith("$SITE/"))
        val response = httpClient.submitForm(file.url, parameters { append("token", token) })
        val bytes = response.readRawBytes()

        check(response.status.isSuccess() && !bytes.decodeStart().startsWith("{\"error\"")) { "HTTP ${response.status.value}" }
        bytes
    }

    private fun ByteArray.decodeStart() = copyOf(minOf(size, 16)).decodeToString()
}

internal fun moodleAcronym(shortName: String): String = Regex("\\b[A-Z]{3}\\d{3}[A-Z]?\\b").find(shortName.uppercase())?.value ?: shortName

internal fun moodleSession(shortName: String): String {
    val (year, term) = Regex("\\bS(\\d{4})([123])\\b").find(shortName)?.destructured ?: return ""
    return "HEA"[term.toInt() - 1] + year
}

internal fun moodleDues(json: String): List<MoodleDue> = JSONObject(json).getJSONArray("events").mapObjects { event ->
    val at = localDateTimeOf(event.getLong("timesort") * 1000).toString()
    val course = event.optJSONObject("course")?.optString("shortname").orEmpty()
    MoodleDue(
        acronym = moodleAcronym(course),

        title = htmlToText(event.optString("activityname").ifBlank { event.getString("name") }).trim(),
        date = at.take(10),
        time = at.substring(11, 16),
        url = event.optString("url"),
        session = moodleSession(course),
    )
}.sortedBy { it.date + it.time }

internal fun moodleCourses(json: String, now: Long = nowMillis() / 1000): List<MoodleCourse> = JSONArray(json).mapObjects { course ->
    val end = course.optLong("enddate")
    val month = 31 * 24 * 3600
    MoodleCourse(
        id = course.getLong("id"),
        acronym = moodleAcronym(course.optString("shortname")),
        name = htmlToText(course.optString("displayname").ifBlank { course.optString("fullname") }).trim(),

        current = (end == 0L || end + month > now) && course.optLong("startdate") - month < now,
    )
}.sortedWith(compareByDescending<MoodleCourse> { it.current }.thenBy { it.acronym })

internal fun moodleSections(json: String): List<MoodleSection> = JSONArray(json).mapObjects { section ->
    val items = section.optJSONArray("modules")?.mapObjects { it }.orEmpty().filter { it.optBoolean("uservisible", true) }.map { module ->
        val files = module.optJSONArray("contents")?.mapObjects { it }.orEmpty()
        MoodleItem(
            name = htmlToText(module.getString("name")).trim(),
            kind = module.optString("modname"),
            url = module.optString("url"),
            files = files.filter { it.optString("fileurl").isNotBlank() && it.optString("type") in setOf("file", "url") }.map {
                MoodleFile(it.optString("filename"), it.getString("fileurl"), it.optString("mimetype"), it.optLong("filesize", -1))
            },
        )
    }.filter { it.name.isNotBlank() && it.kind != "subsection" }
    MoodleSection(htmlToText(section.optString("name")).trim(), htmlToText(section.optString("summary")).trim(), items)
}.filter { it.items.isNotEmpty() || it.text.isNotBlank() }

internal fun moodleNews(json: String): List<MoodleNews> = JSONObject(json).getJSONArray("discussions").mapObjects { post ->
    MoodleNews(
        id = post.getLong("discussion"),
        title = htmlToText(post.optString("subject").ifBlank { post.optString("name") }).trim(),
        author = post.optString("userfullname"),
        at = (post.optLong("timemodified").takeIf { it > 0 } ?: post.optLong("created")) * 1000,
        text = htmlToText(post.optString("message")).lines().joinToString("\n") { it.trim() }.replace(Regex("\n{3,}"), "\n\n").trim(),
    )
}

internal fun sameWork(due: MoodleDue, acronym: String, title: String, date: String): Boolean {
    if (!due.acronym.equals(acronym, ignoreCase = true) || due.date != date) return false
    val (one, other) = plainText(due.title).trim() to plainText(title).trim()
    return one in other || other in one
}
