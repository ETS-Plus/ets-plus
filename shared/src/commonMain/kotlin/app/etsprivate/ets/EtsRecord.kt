package app.etsprivate.ets

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.etsprivate.auth.MicrosoftOAuth
import app.etsprivate.auth.OAuthException
import app.etsprivate.auth.TokenSet
import app.etsprivate.auth.TokenStore
import app.etsprivate.cache.MemoryCache
import app.etsprivate.cache.TextCache
import app.etsprivate.cache.loadCached
import app.etsprivate.platform.PlatformContext
import app.etsprivate.res.R
import app.etsprivate.settings.StudentName
import app.etsprivate.time.nowMillis
import kotlinx.coroutines.CancellationException

private const val HOME_KEY = "ets/home"

private const val REFRESH_AFTER_MS = 60_000L

class EtsRecord(private val context: PlatformContext) {
    var tokens by mutableStateOf(TokenStore.load(context, ETS_ACCOUNT))
        private set

    var status by mutableStateOf<String?>(null)
    var loading by mutableStateOf(false)
        private set

    var data by mutableStateOf(if (tokens == null) null else kept())
        private set

    private fun kept() = MemoryCache.get<EtsData>(HOME_KEY)
        ?: TextCache.read(HOME_KEY)
            ?.let { runCatching { decodeEtsData(it) }.getOrNull() }
            ?.also { MemoryCache.put(HOME_KEY, it) }

    var refreshes by mutableIntStateOf(0)
        private set

    private var askedAt = 0L

    var pulled by mutableStateOf(false)
        private set
    private var homeAsked by mutableStateOf(false)
    private var marksAsked by mutableStateOf(false)
    private var monthAsked by mutableStateOf(false)

    private var homeFailed by mutableStateOf(false)
    private var failedMarks by mutableStateOf(emptySet<String>())

    private var monthFailedAt by mutableStateOf<Long?>(null)

    fun signIn(new: TokenSet?) {
        tokens = new

        if (new == null) data = null
    }

    fun readSignIn() {
        val now = TokenStore.load(context, ETS_ACCOUNT)
        if (now?.accessToken != tokens?.accessToken) signIn(now)
    }

    fun refresh() {
        homeAsked = false
        marksAsked = false
        monthAsked = false
        refreshes++
    }

    fun pull() {
        pulled = true
        refresh()
    }

    fun refreshOlderThan(age: Long = REFRESH_AFTER_MS) {
        if (askedAt != 0L && nowMillis() - askedAt > age) refresh()
    }

    fun marksAnswered(failed: Set<String>) {
        failedMarks = failed
        marksAsked = true
    }

    fun monthAnswered(failedAt: Long?) {
        monthFailedAt = failedAt
        monthAsked = true
    }

    suspend fun load() {
        val signedIn = tokens ?: return
        loading = true
        status = null
        askedAt = nowMillis()
        val api = SignetsApi(signedIn.accessToken)
        try {
            val fresh = loadCached(
                key = HOME_KEY,
                decode = ::decodeEtsData,
                encode = EtsData::encode,
                fetch = {
                    val profile = api.getProfile()
                    val programs = api.getPrograms()
                    val sessions = api.getSessions()
                    val courses = api.getCourses()
                    val current = currentSessionOf(sessions)
                    EtsData(profile, programs, sessions, courses, current, current?.let { api.getReplacedDays(it.shortName) }.orEmpty())
                },
                render = {
                    data = it
                    loading = false
                    StudentName.rememberReal(context, it.profile.firstName, it.profile.lastName)
                },

                keep = { it.courses.isNotEmpty() },
            )
            homeFailed = !fresh
            homeAsked = true
        } catch (e: CancellationException) {
            throw e
        } catch (e: SignetsAuthException) {
            if (!renewSignIn(signedIn)) failed()
        } catch (e: Exception) {
            status = R.string.ets_error_load_failed.text
            failed()
        } finally {
            loading = false
        }
    }

    private fun failed() {
        homeFailed = true
        homeAsked = true

        monthAsked = true
    }

    private suspend fun renewSignIn(old: TokenSet): Boolean {
        val dead = try {
            val renewed = old.refreshToken?.let { MicrosoftOAuth.refresh(MicrosoftOAuth.ETS, it) }
            if (renewed != null) {
                TokenStore.save(context, ETS_ACCOUNT, renewed)
                marksAsked = false
                tokens = renewed
                return true
            }

            true
        } catch (e: Exception) {
            e is OAuthException && e.requiresReauth
        }
        if (dead) {
            TokenStore.clear(context, ETS_ACCOUNT)
            signIn(null)
        }
        status = (if (dead) R.string.error_session_expired else R.string.ets_error_load_failed).text
        return false
    }

    class Freshness(val readAt: Long, val stale: Boolean)

    fun freshness(courses: List<SignetsCourse>, onSchedule: Boolean): Freshness {
        val behind = if (onSchedule) emptyList() else courses.map(::summaryKey).filter { it in failedMarks }
        val month = monthFailedAt.takeIf { onSchedule }

        val readAt = when {
            homeFailed -> TextCache.writtenAt(HOME_KEY)
            month != null -> month
            behind.isNotEmpty() -> behind.minOf { TextCache.writtenAt("ets/elementsEvaluation/$it") }
            else -> TextCache.writtenAt(HOME_KEY)
        }
        return Freshness(readAt, stale = homeFailed || behind.isNotEmpty() || month != null)
    }

    fun allAsked(onSchedule: Boolean) = homeAsked && marksAsked && (monthAsked || !onSchedule)

    fun pullDone() {
        pulled = false
    }
}
