package app.etsprivate.ets

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assignment
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.etsprivate.cache.MemoryCache
import app.etsprivate.cache.loadCached
import app.etsprivate.cache.mapObjects
import app.etsprivate.compat.Locale
import app.etsprivate.compat.time.ChronoUnit
import app.etsprivate.compat.time.DateTimeFormatter
import app.etsprivate.compat.time.LocalDate
import app.etsprivate.json.JSONArray
import app.etsprivate.platform.PlatformContext
import app.etsprivate.platform.isFrench
import app.etsprivate.platform.prefs
import app.etsprivate.res.R
import app.etsprivate.res.getString
import app.etsprivate.res.stringResource
import app.etsprivate.settings.Settings
import app.etsprivate.time.formatDate
import app.etsprivate.time.localToday
import app.etsprivate.ui.Clock
import app.etsprivate.ui.GroupMargin
import app.etsprivate.ui.RoundedGroup
import app.etsprivate.ui.TopLoadingBar
import app.etsprivate.ui.groupColor
import app.etsprivate.ui.inShape
import app.etsprivate.ui.platform.platformContext
import app.etsprivate.ui.rememberDelayedLoading
import app.etsprivate.ui.theme.AppShapes
import app.etsprivate.ui.theme.Spacing
import app.etsprivate.ui.theme.semantic
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.plus

@Composable
fun EtsHome(
    record: EtsRecord,
    data: EtsData,
    accessToken: String,

    marksTerm: String?,

    summaries: Map<String, SignetsCourseSummary?>,

    freshness: EtsRecord.Freshness,
    scroll: ScrollState,
    visible: Boolean,

    onOpenMark: (SignetsCourse, String) -> Unit,

    onOpenDue: (url: String) -> Unit,
    onOpen: (EtsSection) -> Unit,
    onOpenProfile: () -> Unit,
    onOpenService: (ExternalLink) -> Unit,
) {
    val context = platformContext()

    var sessionClasses by remember(data.currentSession) {
        mutableStateOf(data.currentSession?.let { MemoryCache.get<List<SignetsActivityOccurrence>>(sessionActivitiesKey(it)) })
    }

    LaunchedEffect(data.currentSession, accessToken, record.refreshes) {
        val session = data.currentSession ?: return@LaunchedEffect
        try {
            loadCached(
                key = sessionActivitiesKey(session),
                decode = { json -> JSONArray(json).mapObjects { activityFromJson(it) } },
                encode = { list -> JSONArray(list.map { it.toJson() }).toString() },
                fetch = { SignetsApi(accessToken).getActivitiesBetween(session.shortName, session.startDate.take(10), session.endDate.take(10)) },
                render = { all ->
                    sessionClasses = all

                    publishUpcoming(all)
                },
                keep = { it.isNotEmpty() },
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (sessionClasses == null) sessionClasses = emptyList()
        }
    }

    val classes = remember(sessionClasses, data.courses, data.currentSession, FinalExams.revision) {
        sessionClasses?.let { listed ->
            withFinals(listed, scheduledFinals(context, data.courses.filter { it.session == data.currentSession?.shortName }))
        }
    }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(scroll)) {
        HomeHead(data, onOpenProfile)
        if (freshness.stale) UpdatedLine(freshness)
        EncouragementBanner(data, summaries, classes.orEmpty())

        EtsSections.ordered(context).filter { EtsSections.shown(context, it) }.forEach { section ->
            when (section) {
                EtsSection.PROGRESS -> data.currentSession?.let { session ->
                    TermCard(
                        session = session,
                        courses = data.courses.filter { it.session == session.shortName },
                        summaries = summaries,
                        classes = classes.orEmpty(),
                        onOpenEvaluation = onOpenMark,
                        onOpenDue = onOpenDue,
                        onOpenNotes = { onOpen(EtsSection.NOTES) },
                        onOpenSchedule = { onOpen(EtsSection.SCHEDULE) },
                    )
                }
                EtsSection.SCHEDULE -> HomeSchedule(data, classes, summaries, visible, onOpenMark) { onOpen(section) }
                EtsSection.NOTES -> HomeMarks(data.courses.filter { it.session == marksTerm }, summaries, freshness.stale, onOpenMark) { onOpen(section) }
                EtsSection.EXTERNAL -> HomeServices(onOpenService) { onOpen(section) }
            }
        }
        if (!freshness.stale) UpdatedLine(freshness)

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
fun EncouragementBanner(data: EtsData, summaries: Map<String, SignetsCourseSummary?>, classes: List<SignetsActivityOccurrence>) {
    val context = platformContext()
    val session = data.currentSession ?: return
    val minute = rememberMinute()
    val examToday = remember(data.courses, summaries, classes, minute, GradeDates.revision, FinalExams.revision, Moodle.revision) {
        upcoming(context, data.courses.filter { it.session == session.shortName }, summaries, 0, classes).any { isBigExam(it.title) }
    }
    val today = localToday().toString()
    var closedOn by remember { mutableStateOf(context.prefs("ets_ui").getString("cheer_closed", null)) }
    if (!examToday || closedOn == today) return
    Row(
        modifier = Modifier.padding(start = Spacing.oneHalf, end = Spacing.oneHalf, bottom = Spacing.oneHalf).fillMaxWidth()
            .clip(AppShapes.card).background(MaterialTheme.colorScheme.tertiaryContainer)
            .padding(start = 20.dp, end = Spacing.half, top = Spacing.half, bottom = Spacing.half),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.EmojiEvents, contentDescription = null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
        Text(
            stringResource(cheer(localToday())),
            modifier = Modifier.weight(1f).padding(horizontal = Spacing.oneHalf),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
        )
        IconButton(onClick = { closedOn = today; context.prefs("ets_ui").putString("cheer_closed", today) }) {
            Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.action_close), tint = MaterialTheme.colorScheme.onTertiaryContainer)
        }
    }
}

@Composable
private fun HomeHead(data: EtsData, onOpenProfile: () -> Unit) {
    val minute = rememberMinute()
    val day = remember(minute) { formatDate(localToday(), "EEEE d MMMM", isFrench()).replaceFirstChar { it.titlecase() } }
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = GroupMargin + Spacing.oneHalf, end = Spacing.default, top = Spacing.default),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(day, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        val profile = stringResource(R.string.ets_profile)
        Box(
            modifier = Modifier.size(48.dp).clip(CircleShape).clickable(onClickLabel = profile, role = Role.Button, onClick = onOpenProfile).semantics { contentDescription = profile },
            contentAlignment = Alignment.Center,
        ) { InitialsBadge(rememberShownName(data.profile), size = 36.dp) }
    }
}

@Composable
private fun HomeServices(onOpenService: (ExternalLink) -> Unit, onOpen: () -> Unit) {
    val context = platformContext()
    SectionHeader(stringResource(R.string.ets_external), onClick = onOpen)
    val kept = remember { sortedServices(context).filter { it.label in Settings.getFavoriteLinks(context) } }
    if (kept.isEmpty()) return
    RoundedGroup(modifier = Modifier.padding(bottom = Spacing.oneHalf)) {
        Column(modifier = Modifier.fillMaxWidth().background(groupColor).padding(Spacing.half)) {
            kept.chunked(4).forEach { row ->
                Row {
                    row.forEach { link ->
                        Column(
                            modifier = Modifier.weight(1f).clip(AppShapes.small).clickable { onOpenService(link) }.padding(vertical = Spacing.half, horizontal = Spacing.quarter),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(link.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                context.nameOf(link),
                                style = MaterialTheme.typography.labelMedium,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = Spacing.quarter),
                            )
                        }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun HomeSchedule(
    data: EtsData,

    sessionClasses: List<SignetsActivityOccurrence>?,
    summaries: Map<String, SignetsCourseSummary?>,
    visible: Boolean,
    onOpenMark: (SignetsCourse, String) -> Unit,
    onOpen: () -> Unit,
) {
    val context = platformContext()
    var openedActivity by remember { mutableStateOf<SignetsActivityOccurrence?>(null) }
    var editingExtra by remember { mutableStateOf<GradeDates.Extra?>(null) }

    var openedExam by remember { mutableStateOf<String?>(null) }

    openedActivity?.takeIf { visible }?.let { activity ->
        val acronym = activity.courseGroup.substringBefore('-')
        ActivityDetailSheet(
            activity,
            onDismiss = { openedActivity = null; openedExam = null },
            exam = openedExam?.let { CalendarExam(acronym, it) },
            onOpenEvaluation = { _, title ->
                courseNamed(data.courses, acronym, data.currentSession?.shortName)
                    ?.let { course -> onOpenMark(course, title) }
                openedActivity = null
                openedExam = null
            },
        )
    }
    editingExtra?.takeIf { visible }?.let { existing -> ExtraDateSheet(existing) { editingExtra = null } }

    val minuteTick = rememberMinute()
    val todayIso = remember(minuteTick) { isoToday() }

    val tomorrowIso = remember(sessionClasses, todayIso) {
        nextClassDay(sessionClasses.orEmpty(), todayIso) ?: localToday().plus(DatePeriod(days = 1)).toString()
    }
    val todayActivities = remember(sessionClasses, todayIso) { sessionClasses?.filter { it.start.take(10) == todayIso } }
    val tomorrowActivities = remember(sessionClasses, tomorrowIso) { sessionClasses.orEmpty().filter { it.start.take(10) == tomorrowIso } }
    val nowClock = remember(minuteTick) { nowMinute().drop(11) }

    val todayAdded = homeAddedDates(context, todayIso, data.courses, summaries, todayActivities.orEmpty(), onOpenMark) { editingExtra = it }
    val todayAddedLeft = todayAdded.any { it.end == null || it.end > nowClock }

    val dayIsOver = remember(todayActivities, minuteTick, todayAddedLeft) {
        todayActivities?.none { it.end.signetsMinute() > nowMinute() } == true && !todayAddedLeft
    }
    val tomorrowAdded = homeAddedDates(context, tomorrowIso, data.courses, summaries, tomorrowActivities, onOpenMark) { editingExtra = it }
    val showingTomorrow = dayIsOver && (tomorrowActivities.isNotEmpty() || tomorrowAdded.isNotEmpty())
    SectionHeader(
        stringResource(R.string.ets_schedule),
        onClick = onOpen,
        note = if (showingTomorrow) dayAheadLabel(context, tomorrowIso) else null,
    )
    val classes = if (showingTomorrow) tomorrowActivities else todayActivities
    val added = if (showingTomorrow) tomorrowAdded else todayAdded
    val shown = shownHomeRows(withExamsOnClasses(classHomeRows(classes.orEmpty()) { openedActivity = it }, added))
    val waiting = classes == null && shown.isEmpty()
    val showLoading = rememberDelayedLoading(waiting)
    when {
        waiting -> if (showLoading) TopLoadingBar()
        shown.isEmpty() -> HomeNote(stringResource(R.string.ets_no_class_today))

        else -> Column(
            modifier = Modifier.padding(start = Spacing.oneHalf, end = Spacing.oneHalf, bottom = Spacing.oneHalf),
            verticalArrangement = Arrangement.spacedBy(Spacing.half),
        ) {
            shown.forEach { row ->
                HomeRowCard(row, data.courses.firstOrNull { it.acronym.equals(row.accentCourse, ignoreCase = true) }?.title) {
                    openedExam = row.exams.firstOrNull()?.first
                    row.onClick()
                }
            }
        }
    }
}

@Composable
fun ClassCard(activity: SignetsActivityOccurrence) = HomeRowCard(classHomeRows(listOf(activity)) {}.single(), activity.courseName, onClick = null)

@Composable
private fun HomeRowCard(row: HomeRow, title: String?, onClick: (() -> Unit)?) {
    val context = platformContext()
    val fill = row.accentCourse?.let { CourseColors.forCourse(it) } ?: MaterialTheme.colorScheme.error
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(AppShapes.large)
            .background(courseTint(fill))
            .then(if (onClick == null) Modifier else Modifier.clickable(onClick = onClick))
            .padding(horizontal = Spacing.oneHalf, vertical = Spacing.default),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        row.accentCourse?.let { acronym ->
            Icon(
                CourseIcons.forCourse(acronym, title),
                contentDescription = null,
                tint = fill,
                modifier = Modifier.padding(end = Spacing.oneHalf).size(24.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            if (row.exams.isEmpty()) {
                Text(row.title, style = MaterialTheme.typography.titleSmall)
            } else {
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    verticalArrangement = Arrangement.spacedBy(Spacing.quarter),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${row.title.substringBefore(" · ")} · ", style = MaterialTheme.typography.titleSmall)
                    row.exams.forEach { (title, open) ->
                        Row(
                            modifier = Modifier
                                .padding(end = Spacing.quarter)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.errorContainer)
                                .clickable(onClick = open)
                                .padding(start = Spacing.half, end = 10.dp, top = 2.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Outlined.Assignment,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                title,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(start = Spacing.quarter),
                            )
                        }
                    }
                }
            }
            if (!row.subtitle.isNullOrBlank()) {
                Text(row.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (row.start != null) {
            Text(
                listOfNotNull(row.start, row.end).joinToString(" – ") { Clock.hhmm(context, it) },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = Spacing.half),
            )
        }
    }
}

@Composable
private fun HomeNote(text: String) = Text(
    text,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(horizontal = GroupMargin + Spacing.oneHalf, vertical = Spacing.default),
)

@Composable
private fun HomeMarks(
    courses: List<SignetsCourse>,
    summaries: Map<String, SignetsCourseSummary?>,
    stale: Boolean,
    onOpenMark: (SignetsCourse, String) -> Unit,
    onOpen: () -> Unit,
) {
    val context = platformContext()
    val latestGrade = remember(courses) { courses.firstOrNull { it.grade != null } }

    val latestMarks = remember(courses, summaries, GradeDates.revision) {
        courses.mapNotNull { course ->
            newestMark(context, course, summaries[summaryKey(course)])?.let { course to it }
        }
    }

    SectionHeader(stringResource(R.string.ets_notes), onClick = onOpen)
    when {
        latestMarks.isNotEmpty() -> RoundedGroup(modifier = Modifier.padding(bottom = Spacing.oneHalf)) {
            latestMarks.forEach { (course, evaluation) -> HomeMark(course, evaluation) { onOpenMark(course, evaluation.title) } }
        }
        latestGrade != null -> RoundedGroup(modifier = Modifier.padding(bottom = Spacing.oneHalf)) {
            AccentRow(accentColor = CourseColors.forCourse(latestGrade.acronym)) {
                Text(latestGrade.title.trim(), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text(latestGrade.grade.orEmpty(), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
            }
        }

        summaries.isEmpty() && courses.isNotEmpty() && !stale -> TopLoadingBar()
        else -> HomeNote(stringResource(R.string.ets_no_grades_yet))
    }
}

@Composable
private fun HomeMark(course: SignetsCourse, evaluation: SignetsEvaluation, onClick: () -> Unit) {
    val context = platformContext()

    val accent = CourseColors.forCourse(course.acronym)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(groupColor)
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.oneHalf, vertical = Spacing.default),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(40.dp).clip(CircleShape).background(courseTint(accent)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(CourseIcons.forCourse(course.acronym, course.title), contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
        }
        Column(modifier = Modifier.weight(1f).padding(start = Spacing.oneHalf)) {
            Text(evaluation.title, style = MaterialTheme.typography.bodyLarge)
            Text(
                course.acronym,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            formatMark(
                evaluation.mark,
                evaluation.outOf,
                Settings.gradesAsPercent(context),
                Locale.getDefault(),
            ),
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

@Composable
private fun TermCard(
    session: SignetsSession,
    courses: List<SignetsCourse>,
    summaries: Map<String, SignetsCourseSummary?>,
    classes: List<SignetsActivityOccurrence>,
    onOpenNotes: () -> Unit,
    onOpenEvaluation: (SignetsCourse, String) -> Unit,
    onOpenDue: (url: String) -> Unit,
    onOpenSchedule: () -> Unit,
) {
    val context = platformContext()
    val locale = Locale.getDefault()
    val progress = remember(session) { sessionProgress(session) }
    val where = remember(session) { termLine(context, session) }

    val average = remember(courses, summaries) {
        courses.mapNotNull { summaries[summaryKey(it)]?.currentMarkPercent }.takeIf { it.isNotEmpty() }?.average()
    }

    val minute = rememberMinute()
    val next = remember(courses, summaries, classes, minute, GradeDates.revision, FinalExams.revision, Moodle.revision) {
        upcoming(context, courses, summaries, 60, classes).firstOrNull()
    }
    val ringColor = MaterialTheme.colorScheme.primary

    Column(
        modifier = Modifier.padding(start = Spacing.oneHalf, end = Spacing.oneHalf, bottom = Spacing.oneHalf).fillMaxWidth()
            .clip(AppShapes.dialog).background(groupColor).padding(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val grown = LocalDensity.current.fontScale.coerceIn(1f, 1.4f)
            Box(modifier = Modifier.size(96.dp * grown), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stroke = 10.dp.toPx()
                    val inset = stroke / 2
                    val arcSize = Size(size.width - stroke, size.height - stroke)
                    drawArc(ringColor.copy(alpha = 0.15f), -90f, 360f, false, Offset(inset, inset), arcSize,
                        style = Stroke(stroke, cap = StrokeCap.Round))
                    drawArc(ringColor, -90f, 360f * progress, false, Offset(inset, inset), arcSize,
                        style = Stroke(stroke, cap = StrokeCap.Round))
                }
                Text("${(progress * 100).toInt()} %", style = MaterialTheme.typography.titleLarge.inShape(grown), maxLines = 1)
            }
            Column(modifier = Modifier.weight(1f).padding(start = 20.dp)) {
                Text(session.name, style = MaterialTheme.typography.titleLarge)
                if (where != null) {
                    Text(
                        where,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (average != null) {
                    Row(
                        modifier = Modifier.padding(top = Spacing.half).clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .clickable(onClick = onOpenNotes).padding(start = Spacing.half, end = Spacing.default, top = Spacing.quarter, bottom = Spacing.quarter),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.School, contentDescription = null, tint = MaterialTheme.semantic.success, modifier = Modifier.size(18.dp))
                        Text(
                            "${stringResource(R.string.grades_average)} ${average.roundToInt()}\u00A0%",
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                }
            }
        }

        next?.let { n ->
            val d = runCatching { DateTimeFormatter.ofPattern("EEEE d MMMM", locale).format(LocalDate.parse(n.iso)) }
                .getOrDefault(n.iso).replaceFirstChar { it.titlecase() }
            HomeTile(
                stringResource(R.string.home_next_evaluation),
                n.title,
                Icons.Outlined.Assignment,
                MaterialTheme.colorScheme.error,
                Modifier.padding(top = Spacing.oneHalf).fillMaxWidth(),

                { n.url?.let(onOpenDue) ?: onOpenEvaluation(n.course, n.title) },
                detail = "${n.course.acronym} · $d",
            )
        }
    }
}

@Composable
internal fun rememberMinute(): Int {
    var minute by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            minute++
        }
    }
    return minute
}

@Composable
private fun HomeTile(
    label: String,
    value: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier,
    onClick: () -> Unit,
    detail: String? = null,
) {
    Row(
        modifier = modifier.clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = Spacing.default),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(40.dp).clip(CircleShape).background(tint.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp)) }
        Column(modifier = Modifier.weight(1f).padding(start = 14.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = tint)
            Text(value, style = MaterialTheme.typography.titleMedium)
            if (detail != null) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun MetricTile(
    label: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    value: @Composable () -> Unit,
) {
    Column(
        modifier = modifier.clip(AppShapes.card).background(groupColor).padding(Spacing.oneHalf),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = tint,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = Spacing.half),
            )
        }
        Spacer(Modifier.weight(1f).heightIn(min = 16.dp))
        value()
    }
}

class HomeRow(
    val minutes: Int,
    val added: Boolean,
    val title: String,
    val subtitle: String?,
    val start: String?,
    val end: String?,

    val accentCourse: String?,
    val onClick: () -> Unit,

    val exams: List<Pair<String, () -> Unit>> = emptyList(),
)

private fun withExamsOnClasses(classes: List<HomeRow>, added: List<HomeRow>): List<HomeRow> {
    val placed = mutableSetOf<HomeRow>()
    val merged = classes.map { row ->
        val code = row.accentCourse ?: return@map row
        val mine = added.filter { it.accentCourse != null && it.start == null && it.accentCourse.equals(code, ignoreCase = true) && it !in placed }

        placed += mine
        val exams = mine.map { it.title to it.onClick }
        if (exams.isEmpty()) row else HomeRow(row.minutes, row.added, row.title, row.subtitle, row.start, row.end, row.accentCourse, row.onClick, exams)
    }
    return merged + added.filter { it !in placed }
}

fun shownHomeRows(rows: List<HomeRow>, cap: Int = 3): List<HomeRow> {
    val ranked = rows.sortedWith(compareBy({ it.minutes >= 0 }, { it.minutes }, { it.title }))
    if (ranked.size <= cap) return ranked
    val added = ranked.filter { it.added }
    val classes = ranked.filter { !it.added }
    val room = (cap - added.size).coerceAtLeast(0)
    return (added + classes.take(room)).sortedWith(compareBy({ it.minutes >= 0 }, { it.minutes }, { it.title }))
}

private fun classHomeRows(
    activities: List<SignetsActivityOccurrence>,
    onOpen: (SignetsActivityOccurrence) -> Unit,
): List<HomeRow> = activities.map { activity ->
    val start = activity.start.takeLast(8).take(5)
    HomeRow(
        minutes = minutesOf(start) ?: 0,
        added = false,
        title = "${activity.courseGroup} · ${activity.activityName}",
        subtitle = activity.location.takeIf { it.isNotBlank() },
        start = start,
        end = activity.end.takeLast(8).take(5),
        accentCourse = activity.courseGroup.substringBefore('-'),
        onClick = { onOpen(activity) },
    )
}

private fun homeAddedDates(
    context: PlatformContext,
    day: String,
    courses: List<SignetsCourse>,
    summaries: Map<String, SignetsCourseSummary?>,
    classes: List<SignetsActivityOccurrence>,
    onOpenMark: (SignetsCourse, String) -> Unit,
    onOpenExtra: (GradeDates.Extra) -> Unit,
): List<HomeRow> {
    val grades = courses.flatMap { course ->
        summaries[summaryKey(course)]?.evaluations.orEmpty().mapNotNull { evaluation ->
            if (evaluation.ignored) return@mapNotNull null
            if (evaluationDate(context, course, evaluation) != day) return@mapNotNull null
            HomeRow(
                minutes = -1,
                added = true,
                title = evaluation.title,
                subtitle = course.acronym,
                start = null,
                end = evaluationEnd(context, course, evaluation.title, day, classes),
                accentCourse = course.acronym,
                onClick = { onOpenMark(course, evaluation.title) },
            )
        }
    }
    val extras = GradeDates.extras(context).filter { it.date == day }.map { extra ->
        val startMin = extra.time?.let { minutesOf(it) }
        val end = extra.end ?: startMin?.let { clockText((it + 60).coerceAtMost(24 * 60)) }
        HomeRow(
            minutes = startMin ?: -1,
            added = true,
            title = extra.title,
            subtitle = null,
            start = extra.time,
            end = end,
            accentCourse = null,
            onClick = { onOpenExtra(extra) },
        )
    }
    return grades + extras
}

fun termLine(
    context: PlatformContext,
    session: SignetsSession,
    today: LocalDate = LocalDate.now(),
): String? {
    val start = runCatching { LocalDate.parse(session.startDate.take(10)) }.getOrNull() ?: return null
    val end = runCatching { LocalDate.parse(session.endDate.take(10)) }.getOrNull() ?: return null
    if (today.isAfter(end)) return context.getString(R.string.home_term_over)
    if (today.isBefore(start)) {
        val day = DateTimeFormatter.ofPattern("d MMMM", Locale.getDefault()).format(start)
        return context.getString(R.string.home_term_starts, day)
    }
    val weeks = ((ChronoUnit.DAYS.between(start, end) + 6) / 7).toInt().coerceAtLeast(1)
    val week = (ChronoUnit.DAYS.between(start, today) / 7 + 1).toInt().coerceIn(1, weeks)
    return context.getString(R.string.home_week_of, week, weeks)
}
