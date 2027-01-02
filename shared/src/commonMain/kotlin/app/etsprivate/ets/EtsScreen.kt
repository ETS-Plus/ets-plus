@file:OptIn(ExperimentalComposeUiApi::class)

package app.etsprivate.ets

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.etsprivate.PAGE_ETS
import app.etsprivate.auth.MicrosoftOAuth
import app.etsprivate.auth.MicrosoftSignIn
import app.etsprivate.auth.TokenStore
import app.etsprivate.cache.MemoryCache
import app.etsprivate.compat.Date
import app.etsprivate.compat.Locale
import app.etsprivate.compat.SimpleDateFormat
import app.etsprivate.mail.MailScreen
import app.etsprivate.res.R
import app.etsprivate.res.StringKey
import app.etsprivate.res.stringResource
import app.etsprivate.ui.AppBottomSheet
import app.etsprivate.ui.AppFeedback
import app.etsprivate.ui.CenteredMessage
import app.etsprivate.ui.Clock
import app.etsprivate.ui.ExpressivePage
import app.etsprivate.ui.FullScreenLoading
import app.etsprivate.ui.GroupMargin
import app.etsprivate.ui.InAppBrowser
import app.etsprivate.ui.SectionTitleHeight
import app.etsprivate.ui.bleed
import app.etsprivate.ui.groupColor
import app.etsprivate.ui.platform.Shell
import app.etsprivate.ui.platform.platformContext
import app.etsprivate.ui.rememberDelayedLoading
import app.etsprivate.ui.rememberTimesResumed
import app.etsprivate.ui.theme.AppShapes
import app.etsprivate.ui.theme.Spacing

private enum class EtsPage(val titleRes: StringKey) {
    HOME(R.string.ets_profile),
    SCHEDULE(R.string.ets_schedule),
    NOTES(R.string.ets_notes),
    PROFILE(R.string.ets_profile),
    EXTERNAL(R.string.ets_external),
    REFUNDS(R.string.ets_refunds),
    MOODLE(R.string.service_moodle),
    COMPARE(R.string.compare_title),
}

@Composable
fun EtsScreen(
    rootPage: String? = null,
    openCourseAcronym: String? = null,

    openEvaluationTitle: String? = null,
    onOpenHandled: () -> Unit = {},

    visible: Boolean = true,
) {
    val context = platformContext()
    val record = remember { EtsRecord(context) }
    LaunchedEffect(TokenStore.revision) { record.readSignIn() }
    val resumed = rememberTimesResumed()
    LaunchedEffect(visible, resumed) { if (visible) record.refreshOlderThan() }

    var page by remember {
        mutableStateOf(
            MemoryCache.get<String>(PAGE_ETS)
                ?.let { runCatching { EtsPage.valueOf(it) }.getOrNull() }
                ?: EtsPage.HOME,
        )
    }
    LaunchedEffect(page) { MemoryCache.put(PAGE_ETS, page.name) }

    var opened by remember { mutableStateOf<OpenedCourse?>(null) }

    val visit = remember { intArrayOf(0) }
    val lastPage = remember { arrayOfNulls<EtsPage>(1) }
    if (lastPage[0] != page) {
        if (page == EtsPage.EXTERNAL) visit[0]++
        lastPage[0] = page
    }

    val titlePx = with(LocalDensity.current) { SectionTitleHeight.roundToPx() }
    val externalScroll = remember(visit[0]) { ScrollState(titlePx) }

    LaunchedEffect(page) { if (page == EtsPage.COMPARE) page = EtsPage.SCHEDULE }
    var reopenClass by remember { mutableStateOf<SignetsActivityOccurrence?>(null) }
    var destination by remember { mutableStateOf<ExternalDestination?>(null) }
    var serviceFrom by remember { mutableStateOf(EtsPage.EXTERNAL) }

    var due by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(record.tokens == null) {
        if (record.tokens != null) return@LaunchedEffect
        opened = null
        destination = null
        due = null
        reopenClass = null
    }

    var pendingOpen by remember { mutableStateOf<Pair<String, String?>?>(null) }

    val homeScroll = rememberScrollState()
    val homeAtTop by remember { derivedStateOf { homeScroll.value == 0 } }
    val atStart = page == EtsPage.HOME && homeAtTop && due == null && opened == null && destination == null && reopenClass == null
    LaunchedEffect(atStart) { MemoryCache.put(ETS_AT_START, atStart) }
    LaunchedEffect(openCourseAcronym) {
        val acronym = openCourseAcronym ?: return@LaunchedEffect
        pendingOpen = acronym to openEvaluationTitle

        record.refreshOlderThan(0)
        onOpenHandled()
    }
    LaunchedEffect(pendingOpen, record.data) {
        val (acronym, evaluationTitle) = pendingOpen ?: return@LaunchedEffect
        val known = record.data ?: return@LaunchedEffect

        val course = courseNamed(known.courses, acronym, marksSessionOf(known.sessions)?.shortName)
            ?: return@LaunchedEffect
        val onMoodle = Moodle.dues().firstOrNull { it.isOf(course) && it.title == evaluationTitle }
        if (onMoodle != null) {
            due = onMoodle.url
            pendingOpen = null
            return@LaunchedEffect
        }
        page = EtsPage.NOTES

        opened = OpenedCourse(course, evaluationTitle, if (evaluationTitle == null) EtsPage.NOTES else EtsPage.HOME)
        pendingOpen = null
    }

    fun openPage(target: EtsPage) {
        val inTheBar = when (target) {
            EtsPage.SCHEDULE -> "schedule"
            EtsPage.NOTES -> "grades"
            EtsPage.EXTERNAL -> "external"
            EtsPage.MOODLE -> "moodle"
            else -> null
        }
        if (inTheBar != null && Shell.openDestination(inTheBar)) return
        opened = null
        destination = null
        page = target
    }

    fun openService(link: ExternalLink) {
        serviceFrom = page
        when (link.destination) {
            ExternalDestination.Refunds -> openPage(EtsPage.REFUNDS)
            ExternalDestination.Moodle -> openPage(EtsPage.MOODLE)
            else -> destination = link.destination
        }
    }

    val tokens = record.tokens
    if (tokens == null) {
        MicrosoftSignIn(
            account = ETS_ACCOUNT,
            config = MicrosoftOAuth.ETS,
            message = stringResource(R.string.not_signed_in_ets),
            failedMessage = stringResource(R.string.error_sign_in_failed),
            status = record.status,
            onStatus = { record.status = it },
            onSignedIn = record::signIn,
        )
        return
    }
    LaunchedEffect(tokens, record.refreshes) { record.load() }

    val data = record.data
    if (data == null) {
        NothingYet(record)
        return
    }

    val marksTerm = remember(data.sessions, resumed) { marksSessionOf(data.sessions)?.shortName }
    var term by remember(marksTerm) { mutableStateOf(marksTerm) }
    var pickingTerm by remember { mutableStateOf(false) }

    LaunchedEffect(page) {
        if (page == EtsPage.NOTES) GradesSync.clearNotification(context)
    }

    val summaries = rememberCourseSummaries(data.courses, tokens.accessToken, record.refreshes, record::marksAnswered)
    val onSchedule = page == EtsPage.SCHEDULE
    val freshness = record.freshness(data.courses.filter { term == null || it.session == term || it.session == marksTerm }, onSchedule)
    val answered = record.pulled && record.allAsked(onSchedule)
    LaunchedEffect(answered) {
        if (!answered) return@LaunchedEffect
        record.pullDone()
        if (freshness.stale) AppFeedback.show(R.string.ets_refresh_failed.text)
    }

    due?.let {
        InAppBrowser(it, onBack = { due = null }, visible = visible)
        return
    }

    val service = destination
    if (service != null && (page == EtsPage.HOME || page == EtsPage.EXTERNAL || page == EtsPage.REFUNDS)) {
        ExternalPage(service, visible, onBack = { destination = null }, onOpen = { destination = it })
        return
    }

    if (page == EtsPage.HOME) {
        Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
            PullToRefreshBox(isRefreshing = record.pulled, onRefresh = record::pull, modifier = Modifier.fillMaxSize()) {
                EtsHome(
                    record = record,
                    data = data,
                    accessToken = tokens.accessToken,
                    marksTerm = marksTerm,
                    summaries = summaries,
                    freshness = freshness,
                    scroll = homeScroll,
                    visible = visible,

                    onOpenMark = { course, title ->
                        opened = OpenedCourse(course, title, EtsPage.HOME)
                        page = EtsPage.NOTES
                    },
                    onOpenDue = { due = it },
                    onOpen = { section ->
                        when (section) {
                            EtsSection.PROGRESS, EtsSection.NOTES -> openPage(EtsPage.NOTES)
                            EtsSection.SCHEDULE -> openPage(EtsPage.SCHEDULE)
                            EtsSection.EXTERNAL -> openPage(EtsPage.EXTERNAL)
                        }
                    },
                    onOpenProfile = { openPage(EtsPage.PROFILE) },
                    onOpenService = ::openService,
                )
            }
        }
        return
    }

    if (pickingTerm) TermPicker(data.sessions, term, onPick = { term = it }, onClose = { pickingTerm = false })

    val reading = opened
    if (page == EtsPage.NOTES && reading != null) {
        key(summaryKey(reading.course), reading.evaluation) {
            PullToRefreshBox(isRefreshing = record.pulled, onRefresh = record::pull, modifier = Modifier.fillMaxSize()) {
                CourseDetailScreen(
                    reading.course,
                    summaries[summaryKey(reading.course)],
                    onBack = {
                        opened = null
                        reopenClass = reading.fromClass
                        page = reading.backTo
                    },
                    highlight = reading.evaluation,
                    onOpenDue = { due = it },
                )
            }
        }
        return
    }

    val isRoot = page.name == rootPage

    val backTo = when (page) {
        EtsPage.COMPARE -> EtsPage.SCHEDULE
        EtsPage.REFUNDS, EtsPage.MOODLE -> serviceFrom
        else -> EtsPage.HOME
    }
    val atRoot = isRoot && page != EtsPage.COMPARE && page != EtsPage.REFUNDS
    if (page == EtsPage.MOODLE) {
        MoodleScreen(onBack = if (atRoot) null else ({ page = backTo }), visible = visible)
        return
    }
    if (!atRoot) BackHandler(enabled = visible) { page = backTo }

    if (page != EtsPage.SCHEDULE && page != EtsPage.COMPARE) {
        val pullable = page == EtsPage.NOTES || page == EtsPage.PROFILE
        val section: @Composable () -> Unit = {
            ExpressivePage(
                title = stringResource(page.titleRes),
                onBack = if (atRoot) null else ({ page = backTo }),
                actions = {
                    if (page == EtsPage.NOTES && data.sessions.isNotEmpty()) {
                        TextButton(onClick = { pickingTerm = true }) {
                            Text(
                                data.sessions.firstOrNull { it.shortName == term }?.name ?: stringResource(R.string.ets_all_terms),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Icon(Icons.Outlined.ArrowDropDown, contentDescription = null)
                        }
                    }
                },
                scroll = if (page == EtsPage.EXTERNAL) externalScroll else null,
            ) {
                if (pullable && freshness.stale) UpdatedLine(freshness)
                when (page) {
                    EtsPage.NOTES -> NotesListContent(
                        data.courses.filter { term == null || it.session == term },
                        data.sessions,
                        summaries,
                        onSelectCourse = { opened = OpenedCourse(it) },
                        onOpenEvaluation = { course, title -> opened = OpenedCourse(course, title) },
                        onOpenDue = { due = it },
                    )
                    EtsPage.PROFILE -> ProfileSection(data.profile, data.programs)
                    EtsPage.EXTERNAL -> ExternalListContent(onSelect = ::openService)
                    EtsPage.REFUNDS -> RefundsList(onOpen = { destination = ExternalDestination.Browser(it) })
                    else -> Unit
                }
                if (pullable && !freshness.stale) UpdatedLine(freshness)
            }
        }
        key(page) {
            if (pullable) {
                PullToRefreshBox(isRefreshing = record.pulled, onRefresh = record::pull, modifier = Modifier.fillMaxSize()) { section() }
            } else {
                section()
            }
        }
        return
    }
    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        val session = data.currentSession
        if (session == null) {
            CenteredMessage(stringResource(R.string.ets_no_class_today))
        } else {
            if (freshness.stale) UpdatedLine(freshness)
            EtsCalendar(
                refreshes = record.refreshes,
                refreshing = record.pulled,
                onRefresh = record::pull,
                onMonthAsked = record::monthAnswered,
                accessToken = tokens.accessToken,
                sessionShortName = session.shortName,
                replacedDays = data.replacedDays,
                courses = data.courses,
                onOpenEvaluation = { acronym, title, from ->
                    courseNamed(data.courses, acronym, session.shortName)
                        ?.let { course ->
                            opened = OpenedCourse(course, title, EtsPage.SCHEDULE, from)
                            page = EtsPage.NOTES
                        }
                },
                onOpenDue = { due = it },
                onOpenEvents = { destination = ExternalDestination.Events },
                reopen = reopenClass,
                onReopened = { reopenClass = null },
                onBack = if (atRoot) null else ({ page = backTo }),
                sessionStart = session.startDate,
                sessionEnd = session.endDate,
            )
        }
    }
}

private class OpenedCourse(
    val course: SignetsCourse,
    val evaluation: String? = null,
    val backTo: EtsPage = EtsPage.NOTES,

    val fromClass: SignetsActivityOccurrence? = null,
)

@Composable
fun UpdatedLine(freshness: EtsRecord.Freshness) {
    val at = freshness.readAt
    val failed = freshness.stale
    if (at == 0L && !failed) return
    val context = platformContext()
    val date = Date(at)
    val sameDay = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(date) == isoToday()
    val time = Clock.format(context, at)
    val shown = if (sameDay) time else "${SimpleDateFormat("d MMM", Locale.getDefault()).format(date)}, $time"
    Text(
        when {
            at == 0L -> stringResource(R.string.ets_refresh_failed)
            failed -> stringResource(R.string.ets_not_updated_since, shown)
            else -> stringResource(R.string.ets_updated_at, shown)
        },
        style = MaterialTheme.typography.bodySmall,
        color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = GroupMargin + Spacing.oneHalf, vertical = Spacing.default),
    )
}

@Composable
fun SectionHeader(title: String, onClick: () -> Unit, note: String? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = GroupMargin + Spacing.oneHalf, end = GroupMargin + Spacing.half, top = Spacing.oneHalf, bottom = Spacing.default),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
        )

        note?.let {
            Text(
                " · $it",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Spacer(Modifier.weight(1f))
        Icon(
            Icons.AutoMirrored.Outlined.ArrowForward,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun NothingYet(record: EtsRecord) {
    if (rememberDelayedLoading(record.loading)) FullScreenLoading()
    record.status?.let {
        Column(
            modifier = Modifier.fillMaxSize().padding(Spacing.double),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(it, color = MaterialTheme.colorScheme.error)
            Button(onClick = record::refresh, modifier = Modifier.padding(top = Spacing.oneHalf)) {
                Text(stringResource(R.string.action_retry))
            }
        }
    }
}

@Composable
private fun TermPicker(sessions: List<SignetsSession>, term: String?, onPick: (String?) -> Unit, onClose: () -> Unit) {
    AppBottomSheet(title = stringResource(R.string.ets_term), onDismissRequest = onClose, dismissLabel = stringResource(R.string.action_cancel)) { close ->
        fun pick(picked: String?) = close {
            onPick(picked)
            onClose()
        }
        sessions.sortedByDescending { termOrder(it.shortName) }.forEach { session ->
            TermRow(session.name, session.shortName == term) { pick(session.shortName) }
        }
        TermRow(stringResource(R.string.ets_all_terms), term == null) { pick(null) }
    }
}

@Composable
private fun TermRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().bleed(Spacing.half).clip(AppShapes.small)
            .clickable(onClick = onClick).padding(horizontal = Spacing.half, vertical = Spacing.default),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        if (selected) {
            Icon(Icons.Outlined.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
fun AccentRow(
    accentColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(groupColor)
            .heightIn(min = 56.dp)
            .padding(start = Spacing.oneHalf, end = Spacing.oneHalf, top = Spacing.oneHalf, bottom = Spacing.oneHalf),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .padding(end = Spacing.oneHalf)
                .size(width = 4.dp, height = 28.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(accentColor),
        )
        content()
    }
}

@Composable
fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = GroupMargin + Spacing.oneHalf, top = Spacing.oneHalf, bottom = Spacing.default),
    )
}

const val ETS_AT_START = "ets/atStart"
