package app.etsprivate.ets

import app.etsprivate.platform.PlatformContext as Context
import app.etsprivate.platform.prefs
import app.etsprivate.platform.edit
import kotlinx.coroutines.IO

import app.etsprivate.auth.MicrosoftOAuth
import app.etsprivate.auth.OAuthException
import app.etsprivate.auth.TokenStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import app.etsprivate.json.JSONObject

interface GradesNotifier {
    fun show(context: Context, courseAcronyms: List<String>, evaluationTitle: String?)
    fun clear(context: Context)
}

object GradesSync {
    private const val PREFS = "grades_sync"
    private const val KEY_SNAPSHOT = "snapshot"
    private const val KEY_LAST_SYNC = "last_sync"
    private const val ACCOUNT = "ets"

    fun lastSync(context: Context): Long =
        context.prefs(PREFS).getLong(KEY_LAST_SYNC, 0L)

    suspend fun syncOnce(context: Context): Boolean = withContext(Dispatchers.IO) {
        val tokens = TokenStore.load(context, ACCOUNT) ?: return@withContext true

        val marks = try {
            collectMarks(tokens.accessToken)
        } catch (e: SignetsAuthException) {
            val refresh = tokens.refreshToken ?: return@withContext true
            val refreshed = try {
                MicrosoftOAuth.refresh(MicrosoftOAuth.ETS, refresh)
            } catch (refreshError: Exception) {
                return@withContext (refreshError as? OAuthException)?.requiresReauth == true
            }
            TokenStore.save(context, ACCOUNT, refreshed)
            try {
                collectMarks(refreshed.accessToken)
            } catch (retryError: Exception) {
                null
            }
        } catch (e: Exception) {
            null
        } ?: return@withContext false

        if (marks.isEmpty()) return@withContext true

        val store = context.prefs(PREFS)
        store.edit().putLong(KEY_LAST_SYNC, app.etsprivate.time.nowMillis()).apply()
        val previous = readSnapshot(store.getString(KEY_SNAPSHOT, null))
        store.edit().putString(KEY_SNAPSHOT, writeSnapshot(marks)).apply()

        if (previous == null) return@withContext true

        val fresh = marks.filter { (key, value) -> previous[key] != value }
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

    private suspend fun collectMarks(accessToken: String): Map<String, String> {
        val api = SignetsApi(accessToken)
        val sessions = api.getSessions()
        val courses = api.getCourses()
        val current = currentSessionOf(sessions) ?: return emptyMap()

        val active = courses.filter { it.session == current.shortName }

        val marks = LinkedHashMap<String, String>()
        for (course in active) {
            val summary = runCatching { api.getCourseSummary(course.session, course.acronym, course.group) }.getOrNull()
            summary?.evaluations.orEmpty()

                .filter { it.mark != null }
                .forEach { evaluation ->
                    marks["${course.acronym}|${evaluation.title}"] = "${evaluation.mark}/${evaluation.outOf}"
                }
            course.grade?.takeIf { it.isNotBlank() }?.let { marks["${course.acronym}|__final"] = it }
        }
        return marks
    }

    @kotlin.concurrent.Volatile
    var notifier: GradesNotifier? = null

    fun clearNotification(context: Context) {
        notifier?.clear(context)
    }

    private fun notifyNewGrades(context: Context, courseAcronyms: List<String>, evaluationTitle: String?) {
        notifier?.show(context, courseAcronyms, evaluationTitle)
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
