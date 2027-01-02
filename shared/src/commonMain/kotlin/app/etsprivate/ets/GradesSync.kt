package app.etsprivate.ets

import app.etsprivate.auth.MicrosoftOAuth
import app.etsprivate.auth.OAuthException
import app.etsprivate.auth.TokenStore
import app.etsprivate.json.JSONObject
import app.etsprivate.platform.PlatformContext as Context
import app.etsprivate.platform.prefs
import app.etsprivate.time.nowMillis
import kotlin.concurrent.Volatile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

interface GradesNotifier {
    fun show(context: Context, courseAcronyms: List<String>, evaluationTitle: String?)
    fun clear(context: Context)
}

object GradesSync {
    private const val PREFS = "grades_sync"
    private const val KEY_SNAPSHOT = "snapshot"
    private const val KEY_LAST_SYNC = "last_sync"
    private const val ACCOUNT = "ets"

    const val UNREAD = "__unread"

    fun lastSync(context: Context): Long =
        context.prefs(PREFS).getLong(KEY_LAST_SYNC, 0L)

    suspend fun syncOnce(context: Context): Boolean = withContext(Dispatchers.IO) {
        val tokens = TokenStore.load(context, ACCOUNT) ?: return@withContext true

        val store = context.prefs(PREFS)
        val previous = readSnapshot(store.getString(KEY_SNAPSHOT, null))
        val marks = try {
            collectMarks(context, tokens.accessToken, previous)
        } catch (e: SignetsAuthException) {
            val refresh = tokens.refreshToken ?: return@withContext true
            val refreshed = try {
                MicrosoftOAuth.refresh(MicrosoftOAuth.ETS, refresh)
            } catch (refreshError: Exception) {
                return@withContext (refreshError as? OAuthException)?.requiresReauth == true
            }
            TokenStore.save(context, ACCOUNT, refreshed)
            try {
                collectMarks(context, refreshed.accessToken, previous)
            } catch (retryError: Exception) {
                return@withContext false
            }
        } catch (e: Exception) {
            return@withContext false
        } ?: return@withContext true

        store.putLong(KEY_LAST_SYNC, nowMillis())
        store.putString(KEY_SNAPSHOT, writeSnapshot(marks))

        if (previous == null) return@withContext true

        val fresh = newMarks(previous, marks)
        if (fresh.isNotEmpty()) {
            notifyNewGrades(
                context,
                fresh.keys.map { it.substringBefore('|') }.distinct(),

                fresh.keys.mapNotNull { it.substringAfter('|', "").takeIf { title -> title != "__final" } }
                    .singleOrNull(),
            )
        }
        true
    }

    private suspend fun collectMarks(context: Context, accessToken: String, previous: Map<String, String>?): Map<String, String>? {
        val api = SignetsApi(accessToken)
        val sessions = api.getSessions()
        val courses = api.getCourses()
        val current = marksSessionOf(sessions) ?: return null

        val active = courses.filter { it.session == current.shortName }.ifEmpty { return null }

        val failed = mutableListOf<String>()
        val marks = marksSnapshot(
            previous.orEmpty(),
            active.map { course ->
                course to try {
                    api.getCourseSummary(course.session, course.acronym, course.group)?.also { keepSummary(context, course, it) }
                } catch (e: Exception) {
                    if (e is SignetsAuthException || e is CancellationException) throw e
                    failed += course.acronym
                    null
                }
            },
        )
        return markUnread(marks, active.map { it.acronym }, failed, first = previous == null)
    }

    fun markUnread(marks: Map<String, String>, asked: List<String>, failed: List<String>, first: Boolean): Map<String, String> =
        marks - (asked - failed.toSet()).map { "$it|$UNREAD" }.toSet() +
            (if (first) failed.map { "$it|$UNREAD" to "" } else emptyList())

    fun newMarks(previous: Map<String, String>, marks: Map<String, String>): Map<String, String> = marks.filter { (key, value) ->
        val unread = "${key.substringBefore('|')}|$UNREAD"

        val before = previous[key]
        val same = before == value || (before?.endsWith("/0.0") == true && before.substringBefore('/') == value.substringBefore('/'))
        !same && key != unread && (unread !in previous || unread in marks)
    }

    fun marksSnapshot(
        previous: Map<String, String>,
        answers: List<Pair<SignetsCourse, SignetsCourseSummary?>>,
    ): Map<String, String> {
        val marks = LinkedHashMap<String, String>()
        for ((course, summary) in answers) {
            if (summary == null) marks += previous.filterKeys { it.substringBefore('|') == course.acronym }
            summary?.evaluations.orEmpty()

                .filter { it.mark != null }
                .forEach { evaluation ->
                    marks["${course.acronym}|${evaluation.title}"] = "${evaluation.mark}/${evaluation.outOf}"
                }
            course.grade?.takeIf { it.isNotBlank() }?.let { marks["${course.acronym}|__final"] = it }
        }
        return marks
    }

    @Volatile
    var notifier: GradesNotifier? = null

    fun clearNotification(context: Context) {
        notifier?.clear(context)
    }

    private fun notifyNewGrades(context: Context, courseAcronyms: List<String>, evaluationTitle: String?) {
        if (Notices.on(context, NoticeKind.GRADES)) notifier?.show(context, courseAcronyms, evaluationTitle)
    }

    private fun readSnapshot(raw: String?): Map<String, String>? {
        if (raw == null) return null
        return runCatching {
            val json = JSONObject(raw)
            json.keys().asSequence().associateWith { json.optString(it) }
        }.getOrDefault(emptyMap())
    }

    private fun writeSnapshot(marks: Map<String, String>): String =
        JSONObject().apply { marks.forEach { (k, v) -> put(k, v) } }.toString()
}
