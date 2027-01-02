@file:OptIn(ExperimentalComposeUiApi::class)

package app.etsprivate.ets

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assignment
import androidx.compose.material.icons.outlined.AssignmentTurnedIn
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Notes
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import app.etsprivate.cache.MemoryCache
import app.etsprivate.cache.TextCache
import app.etsprivate.cache.loadCached
import app.etsprivate.compat.Locale
import app.etsprivate.compat.SimpleDateFormat
import app.etsprivate.compat.time.DateTimeFormatter
import app.etsprivate.compat.time.LocalDate
import app.etsprivate.compat.toSortedMap
import app.etsprivate.mail.proto.list
import app.etsprivate.platform.PlatformContext
import app.etsprivate.platform.debugLog
import app.etsprivate.platform.formatString
import app.etsprivate.platform.prefs
import app.etsprivate.res.R
import app.etsprivate.res.getString
import app.etsprivate.res.pluralStringResource
import app.etsprivate.res.stringResource
import app.etsprivate.settings.Settings
import app.etsprivate.ui.AppBottomSheet
import app.etsprivate.ui.AppFeedback
import app.etsprivate.ui.AppMark
import app.etsprivate.ui.AppTopBarHeight
import app.etsprivate.ui.CaptureOffscreen
import app.etsprivate.ui.GroupGap
import app.etsprivate.ui.GroupMargin
import app.etsprivate.ui.PreparingOverlay
import app.etsprivate.ui.RoundBackButton
import app.etsprivate.ui.bleed
import app.etsprivate.ui.groupColor
import app.etsprivate.ui.platform.platformContext
import app.etsprivate.ui.platform.shareText
import app.etsprivate.ui.sharePicture
import app.etsprivate.ui.theme.AppShapes
import app.etsprivate.ui.theme.Spacing
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun rememberCourseSummaries(
    courses: List<SignetsCourse>,
    accessToken: String,

    refreshes: Int = 0,

    onAsked: (Set<String>) -> Unit = {},
): Map<String, SignetsCourseSummary?> {
    val context = platformContext()

    var summaries by remember {
        val seeded: Map<String, SignetsCourseSummary?> =
            courses.distinctBy(::summaryKey).mapNotNull { course ->
                val key = summaryKey(course)
                val fromDisk = MemoryCache.get<SignetsCourseSummary?>("ets/elementsEvaluation/$key")
                    ?: TextCache.read("ets/elementsEvaluation/$key")
                        ?.takeIf { it != "null" }
                        ?.let { runCatching { decodeSummary(it) }.getOrNull() }
                fromDisk?.let { key to it }
            }.toMap()
        debugLog("Grades", "seeded ${seeded.size} of ${courses.distinctBy(::summaryKey).size} courses from cache")
        mutableStateOf(seeded)
    }

    LaunchedEffect(courses, accessToken, refreshes) {
        val failed = mutableSetOf<String>()

        coroutineScope {
            courses.distinctBy(::summaryKey).forEach { course ->
                val key = summaryKey(course)
                launch {
                    try {
                        val fresh = loadCached(
                            key = "ets/elementsEvaluation/$key",
                            decode = ::decodeSummary,
                            encode = ::encodeSummary,
                            fetch = { SignetsApi(accessToken).getCourseSummary(course.session, course.acronym, course.group) },
                            render = { summaries = summaries + (key to it) },

                            keep = { it != null },
                        )
                        if (!fresh) failed.add(key)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        debugLog("Grades", "$key failed: ${e::class.simpleName}")

                        if (e !is SignetsAuthException) failed.add(key)
                    }
                }
            }
        }
        onAsked(failed.toSet())
    }
    return summaries
}

@Composable
private fun shareLabels(): ShareLabels {
    val context = platformContext()
    return ShareLabels(
        mark = stringResource(R.string.grades_grade),
        average = stringResource(R.string.grades_average),
        median = stringResource(R.string.grades_median),
        weighted = stringResource(R.string.grades_weighted),
        deviation = stringResource(R.string.grades_standard_deviation),
        percentile = stringResource(R.string.grades_percentile_rank),
        targetDate = stringResource(R.string.grades_target_date),
        current = stringResource(R.string.grades_current_rating),
        weight = stringResource(R.string.ets_weight, 0.0).replace("0", "").replace("%", "%").trim(),
        evaluations = stringResource(R.string.ets_notes),
        group = stringResource(R.string.ets_group_number),
        locale = Locale.getDefault(),

        asPercent = Settings.gradesAsPercent(context),
    )
}

@Composable
private fun rememberSharing(): (ShareContent) -> Unit {
    val context = platformContext()
    val shareFailed = stringResource(R.string.action_share_failed)
    val sharedFrom = stringResource(R.string.shared_from_app)
    var drawing by remember { mutableStateOf<ShareContent?>(null) }
    var asked by remember { mutableStateOf<ShareContent?>(null) }

    drawing?.let { content ->
        PreparingOverlay(stringResource(R.string.action_preparing_share))

        CaptureOffscreen(content = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                content.picture()
                AppMark(Modifier.padding(top = Spacing.half))
            }
        }) { bitmap ->
            val shared = bitmap?.let { sharePicture(context, it, content.name) } == true
            drawing = null
            if (!shared) AppFeedback.show(shareFailed)
        }
    }

    asked?.let { content ->
        AppBottomSheet(
            title = content.title,
            onDismissRequest = { asked = null },
            dismissLabel = stringResource(R.string.action_cancel),
        ) { close ->
            ShareChoice(stringResource(R.string.action_share_text), Icons.Outlined.Notes) {
                close { asked = null; shareText(context, content.text.trimEnd() + "\n\n" + sharedFrom, content.title) }
            }
            ShareChoice(stringResource(R.string.action_share_image), Icons.Outlined.Image) {
                close { asked = null; drawing = content }
            }
        }
    }
    return { asked = it }
}

class Upcoming(
    val course: SignetsCourse,
    val title: String,
    val iso: String,

    val start: String? = null,

    val url: String? = null,
)

fun upcoming(
    context: PlatformContext,
    courses: List<SignetsCourse>,
    summaries: Map<String, SignetsCourseSummary?>,
    days: Int,
    classes: List<SignetsActivityOccurrence> = emptyList(),
): List<Upcoming> {
    val today = LocalDate.now()
    val now = nowMinute()
    val until = today.plusDays(days.toLong())
    return courses.flatMap { course ->
        val evaluations = summaries[summaryKey(course)]?.evaluations.orEmpty()
        val unlisted = if (evaluations.any { FinalExams.isFinalExam(it.title) }) emptyList() else {
            FinalExams.sittings(context, course.session, course.acronym)
                .filter { "${it.date} ${it.end}" > now && it.date <= until.toString() }
                .take(1).map { Upcoming(course, context.getString(R.string.ets_final_exam), it.date, it.start) }
        }
        unlisted + evaluations.filter { it.mark == null && !it.ignored }.mapNotNull { e ->
            val iso = evaluationDate(context, course, e) ?: return@mapNotNull null
            val day = runCatching { LocalDate.parse(iso) }.getOrNull() ?: return@mapNotNull null
            val hours = evaluationHours(context, course, e.title, iso, classes)
            val over = day == today && hours != null && "$iso ${hours.second}" <= now
            if (day.isBefore(today) || day.isAfter(until) || over) null else Upcoming(course, e.title, iso, hours?.first)
        } + Moodle.dues().filter { due ->
            due.isOf(course) && "${due.date} ${due.time}" > now && due.date <= until.toString() &&
                evaluations.none { e -> evaluationDate(context, course, e)?.let { sameWork(due, course.acronym, e.title, it) } == true }
        }.map { Upcoming(course, it.title, it.date, it.time, it.url) }
    }.sortedBy { it.iso }
}

private fun dueLabel(iso: String, locale: Locale): String = runCatching {
    DateTimeFormatter.ofPattern("EEE d MMM", locale).format(LocalDate.parse(iso))
}.getOrDefault(iso)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NotesListContent(
    courses: List<SignetsCourse>,
    sessions: List<SignetsSession>,
    summaries: Map<String, SignetsCourseSummary?>,
    onSelectCourse: (SignetsCourse) -> Unit,
    onOpenEvaluation: (SignetsCourse, String) -> Unit = { c, _ -> onSelectCourse(c) },
    onOpenDue: (url: String) -> Unit = {},
) {
    val context = platformContext()
    val labels = shareLabels()
    val sessionNames = remember(sessions) { sessions.associate { it.shortName to it.name } }
    val bySession = remember(courses) { courses.groupBy { it.session }.toSortedMap(compareByDescending<String> { termOrder(it) }.thenBy { it }) }
    val week = remember(courses, summaries, GradeDates.revision, FinalExams.revision, Moodle.revision) { upcoming(context, courses, summaries, 7) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Column {
            if (courses.isEmpty()) {
                Text(
                    stringResource(R.string.ets_no_grades_yet),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,

                    modifier = Modifier.padding(start = GroupMargin + Spacing.oneHalf, end = GroupMargin + Spacing.oneHalf, top = Spacing.oneHalf, bottom = Spacing.oneHalf),
                )
            } else if (week.isNotEmpty()) {
                ThisWeekCard(week, onOpen = { item -> item.url?.let(onOpenDue) ?: onOpenEvaluation(item.course, item.title) })
            }
            bySession.forEach { (sessionCode, sessionCourses) ->
                if (bySession.size > 1) SectionLabel(sessionNames[sessionCode] ?: sessionCode)

                val saved = remember(sessionCode) { CourseOrder.get(context, sessionCode) }
                val ordered = remember(sessionCourses, saved) {
                    val alpha = sessionCourses.sortedBy { it.title.trim().lowercase() }
                    if (saved.isEmpty()) alpha else alpha.sortedBy { c -> saved.indexOf(c.acronym).let { if (it < 0) Int.MAX_VALUE else it } }
                }
                DragReorderColumn(
                    items = ordered,
                    key = { it.acronym },
                    onOrder = { CourseOrder.set(context, sessionCode, it) },
                    modifier = Modifier.padding(horizontal = Spacing.oneHalf, vertical = Spacing.half),
                ) { c, _ ->
                    CourseRow(c, gradeString(c, summaries[summaryKey(c)], labels), Modifier.clickable { onSelectCourse(c) })
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ThisWeekCard(items: List<Upcoming>, onOpen: (Upcoming) -> Unit) {
    val locale = Locale.getDefault()
    Column(
        modifier = Modifier.padding(start = Spacing.oneHalf, end = Spacing.oneHalf, top = Spacing.half, bottom = Spacing.quarter).fillMaxWidth()
            .clip(AppShapes.card).background(groupColor)
            .padding(vertical = Spacing.oneHalf),
    ) {
        Row(modifier = Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.Bottom) {
            Text(stringResource(R.string.grades_this_week), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            Text(
                pluralStringResource(R.plurals.grades_due_count, items.size, items.size),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(8.dp))
        items.take(4).forEach { item ->
            val colour = CourseColors.forCourse(item.course.acronym)
            Row(
                modifier = Modifier.fillMaxWidth().clickable { onOpen(item) }.padding(horizontal = 20.dp, vertical = Spacing.half),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.size(36.dp).clip(CircleShape).background(courseTint(colour)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(CourseIcons.forCourse(item.course.acronym, item.course.title), contentDescription = null, tint = colour, modifier = Modifier.size(20.dp))
                }
                Column(modifier = Modifier.weight(1f).padding(start = Spacing.oneHalf)) {
                    Text(item.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                    Text(item.course.acronym, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(dueLabel(item.iso, locale), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

object CourseOrder {
    private fun prefs(context: PlatformContext) = context.prefs("ets_ui")
    fun get(context: PlatformContext, session: String): List<String> =
        prefs(context).getString("order_$session", null)?.split(',')?.filter { it.isNotBlank() }.orEmpty()
    fun set(context: PlatformContext, session: String, order: List<String>) {
        prefs(context).putString("order_$session", order.joinToString(","))
    }
}

@Composable
private fun <T> DragReorderColumn(
    items: List<T>,
    key: (T) -> String,
    onOrder: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (T, Boolean) -> Unit,
) {
    var order by remember(items.map(key)) { mutableStateOf(items.map(key)) }
    var held by remember { mutableStateOf<String?>(null) }
    var travelled by remember { mutableFloatStateOf(0f) }
    val heights = remember { mutableMapOf<String, Int>() }
    val gap = with(LocalDensity.current) { 12.dp.toPx() }
    val byKey = items.associateBy(key)

    fun target(): Int {
        val from = order.indexOf(held ?: return -1)
        if (from < 0) return -1
        var to = from
        var left = travelled
        if (left > 0) {
            while (to < order.lastIndex) {
                val step = (heights[order[to + 1]] ?: 0) + gap
                if (left < step / 2) break
                left -= step; to++
            }
        } else {
            while (to > 0) {
                val step = (heights[order[to - 1]] ?: 0) + gap
                if (-left < step / 2) break
                left += step; to--
            }
        }
        return to
    }

    val from = held?.let { order.indexOf(it) } ?: -1
    val to = target()
    val heldStep = held?.let { (heights[it] ?: 0) + gap } ?: 0f
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Spacing.default)) {
        order.forEachIndexed { index, k ->
            val item = byKey[k] ?: return@forEachIndexed
            val lifted = held == k
            val shift = when {
                from < 0 || lifted -> 0f
                from < to && index in (from + 1)..to -> -heldStep
                from > to && index in to until from -> heldStep
                else -> 0f
            }
            val sliding by animateFloatAsState(shift, label = "card-shift")
            val lift by animateFloatAsState(if (lifted) 1f else 0f, label = "card-lift")
            Box(
                modifier = Modifier
                    .onSizeChanged { heights[k] = it.height }
                    .zIndex(if (lifted) 1f else 0f)
                    .graphicsLayer {
                        translationY = if (lifted) travelled else if (held == null) 0f else sliding
                        scaleX = 1f + 0.03f * lift; scaleY = 1f + 0.03f * lift
                        shadowElevation = 8.dp.toPx() * lift
                        shape = AppShapes.card
                    }

                    .pointerInput(k) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { held = k; travelled = 0f },
                            onDragEnd = {
                                val f = order.indexOf(k); val t = target()
                                held = null; travelled = 0f
                                if (f >= 0 && t >= 0 && t != f) {
                                    order = order.toMutableList().also { it.add(t, it.removeAt(f)) }
                                    onOrder(order)
                                }
                            },
                            onDragCancel = { held = null; travelled = 0f },
                            onDrag = { change, amount -> change.consume(); travelled += amount.y },
                        )
                    },
            ) { content(item, lifted) }
        }
    }
}

@Composable
private fun CourseRow(course: SignetsCourse, grade: String?, modifier: Modifier) {
    val colour = CourseColors.forCourse(course.acronym)
    Row(
        modifier = Modifier.fillMaxWidth().clip(AppShapes.large).background(courseTint(colour)).then(modifier)
            .padding(horizontal = Spacing.oneHalf, vertical = Spacing.default),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(CourseIcons.forCourse(course.acronym, course.title), contentDescription = null, tint = colour, modifier = Modifier.size(28.dp))
        Column(modifier = Modifier.weight(1f).padding(horizontal = Spacing.oneHalf)) {
            Text(course.title.trim(), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                "${course.acronym} · ${stringResource(R.string.ets_group_number)} ${course.group}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (grade != null) Text(grade, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
fun CourseCard(
    course: SignetsCourse,
    modifier: Modifier = Modifier,
    footer: String? = null,
    detail: String? = null,
) {
    val colour = CourseColors.forCourse(course.acronym)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(AppShapes.card)
            .background(courseTint(colour))
            .then(modifier)
            .height(IntrinsicSize.Min)
            .padding(start = 20.dp, top = 20.dp, bottom = 20.dp, end = Spacing.default),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(course.title.trim(), style = MaterialTheme.typography.headlineSmall)
            Text(
                detail ?: "${course.acronym} · ${stringResource(R.string.ets_group_number)} ${course.group}",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(top = Spacing.quarter),
            )
            if (footer != null) {
                Text(footer, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 20.dp))
            }
        }

        Icon(
            CourseIcons.forCourse(course.acronym, course.title),
            contentDescription = null,
            tint = colour.copy(alpha = 0.55f),
            modifier = Modifier.align(Alignment.Bottom).padding(start = Spacing.default, end = Spacing.half).size(56.dp),
        )
    }
}

@Composable
fun courseTint(color: Color): Color {
    val page = MaterialTheme.colorScheme.surface
    val dark = page.luminance() < 0.5f
    return color.copy(alpha = if (dark) 0.32f else 0.18f).compositeOver(page)
}

private fun gradeString(course: SignetsCourse, summary: SignetsCourseSummary?, labels: ShareLabels): String? {
    course.grade?.let { return it }
    if (summary == null) return null
    if (!labels.asPercent) return formatStanding(summary.currentMark, summary, labels).takeIf { it != NO_VALUE }
    val percent = summary.currentMarkPercent ?: return null
    return "${percent.roundToInt()}%"
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
fun CourseDetailScreen(
    course: SignetsCourse,
    summary: SignetsCourseSummary?,
    onBack: () -> Unit,

    highlight: String? = null,

    onOpenDue: (url: String) -> Unit = {},
) {
    BackHandler(onBack = onBack)
    val labels = shareLabels()
    val share = rememberSharing()
    val context = platformContext()
    var picking by remember { mutableStateOf<SignetsEvaluation?>(null) }
    var confirmingClear by remember { mutableStateOf(false) }
    fun shownDate(evaluation: SignetsEvaluation) = evaluationDate(context, course, evaluation)
    Box(modifier = Modifier.fillMaxSize()) {
    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        val scroll = rememberScrollState()

        var bannerBottom by remember { mutableIntStateOf(0) }
        val fade = with(LocalDensity.current) { 32.dp.toPx() }
        Row(
            modifier = Modifier.fillMaxWidth().height(AppTopBarHeight).padding(start = Spacing.quarter, end = Spacing.half),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundBackButton(onBack)
            Text(
                course.title.trim(),
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = Spacing.half).graphicsLayer {
                    val shown = if (bannerBottom == 0) 0f else ((scroll.value - (bannerBottom - fade)) / fade).coerceIn(0f, 1f)
                    alpha = shown
                    translationY = (1f - shown) * 8.dp.toPx()
                },
            )
            if (summary != null && summary.evaluations.any { it.mark != null }) {
                IconButton(onClick = { share(courseShare(course, summary, labels)) }) {
                    Icon(Icons.Outlined.Share, contentDescription = stringResource(R.string.action_share))
                }
            }
        }

        var pointed by remember { mutableStateOf(highlight) }
        var pointCount by remember { mutableIntStateOf(0) }
        val pointKey = pointed to pointCount

        var highlightTop by remember(pointKey) { mutableStateOf<Int?>(null) }
        var viewportTop by remember { mutableFloatStateOf(0f) }
        var viewportHeight by remember { mutableIntStateOf(0) }
        LaunchedEffect(highlightTop) {
            val top = highlightTop ?: return@LaunchedEffect

            scroll.animateScrollTo((top - viewportHeight / 4).coerceAtLeast(0))
        }

        Column(
            modifier = Modifier.fillMaxSize()
                .onGloballyPositioned { viewportTop = it.positionInRoot().y; viewportHeight = it.size.height }
                .verticalScroll(scroll),
        ) {
            Box(modifier = Modifier.padding(start = Spacing.oneHalf, end = Spacing.oneHalf, top = Spacing.half).onGloballyPositioned { bannerBottom = it.size.height }) {
                CourseCard(
                    course,
                    modifier = Modifier.combinedClickable(
                        onClick = {},
                        onLongClick = summary?.let { { share(courseShare(course, it, labels)) } },
                    ),
                    detail = "${course.acronym} · ${stringResource(R.string.ets_group_number)} ${course.group} · ${course.credits} cr.",
                )
            }

            val next = remember(course, summary, GradeDates.revision, Moodle.revision) {
                upcoming(context, listOf(course), mapOf(summaryKey(course) to summary), 365).firstOrNull()
            }
            if (next != null) {
                Row(
                    modifier = Modifier.padding(start = Spacing.oneHalf, end = Spacing.oneHalf, top = Spacing.default).fillMaxWidth()
                        .clip(AppShapes.card).background(groupColor)
                        .clickable { next.url?.let(onOpenDue) ?: run { pointed = next.title; pointCount++ } }
                        .padding(horizontal = 20.dp, vertical = Spacing.oneHalf),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Event, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column(modifier = Modifier.weight(1f).padding(start = Spacing.oneHalf)) {
                        Text(stringResource(R.string.grades_coming), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text(next.title, style = MaterialTheme.typography.bodyLarge)
                    }
                    Text(dueLabel(next.iso, labels.locale), style = MaterialTheme.typography.titleSmall)
                }
            }

            if (summary != null) {
                ClassStatsCard(
                    summary, labels,
                    Modifier.padding(start = Spacing.oneHalf, end = Spacing.oneHalf, top = Spacing.default).clip(AppShapes.card)
                        .combinedClickable(onClick = {}, onLongClick = { share(classShare(course, summary, labels)) }),
                )
                if (course.grade == null) {
                    GradeNeededCard(course, summary, Modifier.padding(start = Spacing.oneHalf, end = Spacing.oneHalf, top = Spacing.default))
                }
            }

            if (summary == null) {
                Text(
                    stringResource(R.string.ets_no_grades_yet),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,

                    modifier = Modifier.padding(start = GroupMargin + Spacing.oneHalf, end = GroupMargin + Spacing.oneHalf, top = Spacing.oneHalf, bottom = Spacing.oneHalf),
                )
                return@Column
            }

            ClassroomTopic(stringResource(R.string.ets_notes))

            val target = pointed?.let { name -> summary.evaluations.firstOrNull { it.title == name } }

            val shown = summary.evaluations

            var open by remember { mutableStateOf(emptySet<Int>()) }

            LaunchedEffect(pointKey, summary) {
                val index = target?.let { t -> shown.indexOfFirst { it === t } } ?: -1
                if (index >= 0) open = open + index
            }
            val group: @Composable (List<SignetsEvaluation>) -> Unit = { list ->
                Column(modifier = Modifier.padding(horizontal = Spacing.oneHalf, vertical = Spacing.half), verticalArrangement = Arrangement.spacedBy(GroupGap)) {
                    list.forEachIndexed { id, it ->
                        val lit = it === target
                        val date = shownDate(it)
                        EvaluationRow(
                            it,
                            accent = CourseColors.forCourse(course.acronym),
                            highlighted = lit,
                            date = date,
                            labels = labels,
                            onPickDate = { picking = it },
                            onShare = { share(evaluationShare(course, it, labels, date)) },
                            expanded = id in open,
                            onToggle = { open = if (id in open) open - id else open + id },
                            roundTop = id == 0 || (id - 1) in open,
                            roundBottom = id == list.lastIndex || (id + 1) in open,
                            modifier = if (!lit) {
                                Modifier
                            } else {
                                Modifier.onGloballyPositioned { coordinates ->
                                    if (highlightTop == null) {
                                        highlightTop = (coordinates.positionInRoot().y - viewportTop + scroll.value).toInt()
                                    }
                                }
                            },
                        )
                    }
                }
            }
            androidx.compose.runtime.key(pointKey) {
                group(shown)
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    val evaluation = picking
    if (evaluation != null) {
        val manual = GradeDates.gradeDate(context, course.session, course.acronym, course.group, evaluation.title)

        val scheduled = FinalExams.dateOf(context, course.session, course.acronym, evaluation.title)
        val signets = scheduled ?: evaluation.targetDate?.take(10)?.takeIf { isIsoDate(it) }
        val removeLabel = when {
            manual != null && scheduled != null -> stringResource(R.string.grades_restore_schedule)
            manual != null && signets != null -> stringResource(R.string.grades_restore_signets)
            manual != null -> stringResource(R.string.grades_remove_date)
            else -> null
        }

        val shortRemoveLabel = when {
            manual != null && signets != null -> stringResource(R.string.grades_restore_short)
            else -> stringResource(R.string.action_remove)
        }
        if (!confirmingClear) {
            GradeDateDialog(
                initialIso = (manual ?: signets) ?: isoToday(),
                onDismiss = {
                    picking = null
                    confirmingClear = false
                },
                onSave = { iso ->
                    GradeDates.setGradeDate(context, course.session, course.acronym, course.group, evaluation.title, iso)
                    picking = null
                },
                removeLabel = removeLabel?.let { shortRemoveLabel },
                onRemove = { confirmingClear = true },
                acronym = course.acronym,
            )
        }
        if (confirmingClear && removeLabel != null) {
            RemoveDateSheet(
                title = removeLabel,
                message = stringResource(
                    when {
                        scheduled != null -> R.string.grades_restore_schedule_message
                        signets != null -> R.string.grades_restore_signets_message
                        else -> R.string.grades_remove_date_message
                    },
                ),
                confirmLabel = shortRemoveLabel,
                onDismiss = { confirmingClear = false },
                onConfirm = {
                    GradeDates.clearGradeDate(context, course.session, course.acronym, course.group, evaluation.title)
                    confirmingClear = false
                    picking = null
                },
            )
        }
    }
    }
}

@Composable
private fun ClassStatsCard(summary: SignetsCourseSummary, labels: ShareLabels, modifier: Modifier = Modifier) {
    val stats = listOf(
        stringResource(R.string.grades_current_rating) to formatStanding(summary.currentMark, summary, labels),
        stringResource(R.string.grades_average) to formatStanding(summary.passMark, summary, labels),
        stringResource(R.string.grades_median) to formatStanding(summary.median, summary, labels),
        stringResource(R.string.grades_standard_deviation) to (summary.standardDeviation?.toString() ?: NO_VALUE),
        stringResource(R.string.grades_percentile_rank) to (summary.percentileRank?.toString() ?: NO_VALUE),
    ).filter { it.second != NO_VALUE }
    if (stats.isEmpty()) return
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(AppShapes.card)
            .background(groupColor)
            .padding(vertical = Spacing.half),
    ) {
        stats.chunked(3).forEach { GradeStatsRow(*it.toTypedArray()) }
    }
}

private const val NO_VALUE = "—"

@Composable
private fun GradeStatsRow(vararg stats: Pair<String, String>) {
    Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = 20.dp, vertical = Spacing.default)) {
        stats.forEachIndexed { index, (label, value) ->
            Column(
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (index > 0) {
                            Modifier.drawBehind {
                                drawLine(Color(0x33808080), Offset(0f, 0f), Offset(0f, size.height), 1f)
                            }
                        } else {
                            Modifier
                        },
                    )
                    .padding(start = if (index > 0) Spacing.oneHalf else 0.dp, end = Spacing.oneHalf),
            ) {
                Text(value, style = MaterialTheme.typography.headlineSmall)
                Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EvaluationRow(
    evaluation: SignetsEvaluation,
    accent: Color,
    highlighted: Boolean = false,
    date: String? = null,
    labels: ShareLabels,
    onPickDate: () -> Unit = {},
    modifier: Modifier = Modifier,
    onShare: () -> Unit = {},
    expanded: Boolean = false,
    onToggle: () -> Unit = {},
    roundTop: Boolean = true,
    roundBottom: Boolean = true,

    forPicture: Boolean = false,
) {
    var lit by remember(highlighted) { mutableStateOf(false) }
    LaunchedEffect(highlighted) {
        if (!highlighted) return@LaunchedEffect
        delay(150)
        lit = true
        delay(1_600)
        lit = false
    }
    val background by animateColorAsState(
        if (lit) lerp(groupColor, MaterialTheme.colorScheme.onSurface, 0.12f)
        else groupColor,
        animationSpec = tween(400),
        label = "evaluation-highlight",
    )

    val top by animateDpAsState(if (expanded || roundTop) 24.dp else 4.dp, label = "top")
    val bottom by animateDpAsState(if (expanded || roundBottom) 24.dp else 4.dp, label = "bottom")
    val shape = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
    Column(
        modifier = modifier
            .padding(vertical = if (expanded) 6.dp else 0.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(background)

            .combinedClickable(onClick = onToggle, onLongClick = onShare)
            .padding(horizontal = Spacing.oneHalf, vertical = Spacing.oneHalf),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(courseTint(accent)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (evaluation.mark != null) Icons.Outlined.AssignmentTurnedIn else Icons.Outlined.Assignment,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(modifier = Modifier.weight(1f).padding(start = Spacing.oneHalf)) {
                Text(evaluation.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    listOfNotNull(
                        if (evaluation.ignored) stringResource(R.string.grades_ignored)
                        else stringResource(R.string.grades_weight_short, trimNumber(evaluation.weight)),
                        date?.takeIf { it.isNotBlank() }?.let { dueLabel(it.take(10), labels.locale) },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                formatPercent(evaluation.mark, evaluation.outOf, labels),
                style = MaterialTheme.typography.titleLarge,
                color = if (evaluation.mark == null) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified,
                modifier = Modifier.padding(start = Spacing.half),
            )
        }
        val mark = evaluation.mark
        if (mark != null && evaluation.outOf > 0) {
            MarkBar(
                mark = (mark / evaluation.outOf).toFloat(),
                average = evaluation.passMark?.let { (it / evaluation.outOf).toFloat() },
                accent = accent,
                modifier = Modifier.padding(start = 56.dp, top = Spacing.default),
            )
        }
        if (expanded) {
            Column(modifier = Modifier.padding(top = Spacing.oneHalf), verticalArrangement = Arrangement.spacedBy(Spacing.half)) {
                listOf(
                    stringResource(R.string.grades_grade) to formatPercent(evaluation.mark, evaluation.outOf, labels),
                    stringResource(R.string.grades_average) to formatPercent(evaluation.passMark, evaluation.outOf, labels),
                    stringResource(R.string.grades_median) to formatPercent(evaluation.median, evaluation.outOf, labels),
                    stringResource(R.string.grades_weighted) to formatWeighted(evaluation, labels),
                    stringResource(R.string.grades_standard_deviation) to (evaluation.standardDeviation?.let { trimNumber(it) } ?: NO_VALUE),
                    stringResource(R.string.grades_percentile_rank) to (evaluation.percentileRank?.toString() ?: NO_VALUE),
                ).filterNot { it.second.startsWith(NO_VALUE) }.chunked(3).forEachIndexed { line, tiles ->
                    Row(modifier = Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Spacing.half)) {
                        tiles.forEachIndexed { i, (name, value) -> StatTile(name, value, accent.takeIf { line == 0 && i == 0 && evaluation.mark != null }, Modifier.weight(1f).fillMaxHeight()) }
                        repeat(3 - tiles.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                if (!forPicture || !date.isNullOrBlank()) DetailLine(
                    Icons.Outlined.Event,
                    if (date.isNullOrBlank()) stringResource(R.string.grades_add_date) else formatDate(date, labels.locale),
                    emphasize = date.isNullOrBlank(),
                    onClick = onPickDate,
                )
                if (evaluation.teacherMessage.isNotBlank()) {
                    DetailLine(Icons.Outlined.ChatBubbleOutline, evaluation.teacherMessage)
                }
            }
        }
    }
}

@Composable
private fun MarkBar(mark: Float, average: Float?, accent: Color, modifier: Modifier = Modifier) {
    val tick = MaterialTheme.colorScheme.onSurface
    val ground = groupColor
    Canvas(modifier = modifier.fillMaxWidth().height(8.dp)) {
        val r = CornerRadius(size.height / 2)
        val full = maxOf(1f, mark)
        drawRoundRect(accent.copy(alpha = 0.18f), cornerRadius = r)
        drawRoundRect(accent, size = size.copy(width = size.width * (mark / full).coerceIn(0f, 1f)), cornerRadius = r)
        if (mark > 1f) {
            drawLine(ground, Offset(size.width / full, 0f), Offset(size.width / full, size.height), strokeWidth = 3.dp.toPx())
        }
        if (average != null) {
            val x = size.width * (average / full).coerceIn(0f, 1f)
            drawLine(tick, Offset(x, -3f), Offset(x, size.height + 3f), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, accent: Color?, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(AppShapes.large)
            .background(if (accent != null) courseTint(accent) else MaterialTheme.colorScheme.surface)
            .padding(horizontal = Spacing.default, vertical = Spacing.default),
    ) {
        BasicText(
            value,
            style = MaterialTheme.typography.titleLarge.copy(color = LocalContentColor.current),
            maxLines = 1,
            softWrap = false,
            autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = MaterialTheme.typography.titleLarge.fontSize, stepSize = 0.5.sp),
        )
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2,
            overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun DetailLine(icon: ImageVector, text: String, emphasize: Boolean = false, onClick: (() -> Unit)? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(AppShapes.large)
            .background(MaterialTheme.colorScheme.surface)
            .then(if (onClick == null) Modifier else Modifier.clickable(onClick = onClick))
            .padding(horizontal = Spacing.default, vertical = Spacing.default),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (emphasize) MaterialTheme.colorScheme.primary else Color.Unspecified,
            modifier = Modifier.padding(start = Spacing.default),
        )
    }
}

@Composable
private fun ClassroomTopic(text: String) {
    Column(modifier = Modifier.padding(start = Spacing.oneHalf, end = Spacing.oneHalf, top = 28.dp, bottom = Spacing.quarter)) {
        Text(text, style = MaterialTheme.typography.headlineSmall)
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant,
            modifier = Modifier.padding(top = Spacing.default),
        )
    }
}

private fun formatPercent(value: Double?, outOf: Double, labels: ShareLabels): String =
    formatMark(value, outOf, labels.asPercent, labels.locale)

private fun formatStanding(value: Double?, summary: SignetsCourseSummary, labels: ShareLabels): String =
    formatPercent(value.takeIf { summary.markOutOf > 0 }, summary.markOutOf, labels)

private fun formatWeighted(evaluation: SignetsEvaluation, labels: ShareLabels): String =
    formatMark(evaluation.weightedGrade, evaluation.weight, false, labels.locale)

private fun formatDate(iso: String?, locale: Locale): String {
    if (iso.isNullOrBlank()) return "—"

    val parsed = runCatching { SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(iso.take(10)) }.getOrNull()
        ?: return "—"
    return SimpleDateFormat("d MMMM yyyy", locale).format(parsed)
}

private data class ShareContent(
    val name: String,
    val title: String,
    val text: String,

    val picture: @Composable () -> Unit,
)

@Composable
private fun ShareChoice(label: String, icon: ImageVector, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().bleed(16.dp).clickable(onClick = onClick)
            .heightIn(min = 56.dp).padding(horizontal = Spacing.oneHalf),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = Spacing.double))
    }
}

private fun rowsAsText(title: String, subtitle: String, rows: List<Pair<String, String>>): String = buildString {
    append(title).append('\n').append(subtitle).append("\n\n")
    rows.forEach { (label, value) -> append(label).append(" : ").append(value).append('\n') }
}

private fun evaluationShare(
    course: SignetsCourse,
    evaluation: SignetsEvaluation,
    labels: ShareLabels,
    date: String?,
): ShareContent {
    val title = "${course.acronym} · ${evaluation.title}"
    val subtitle = "${course.title.trim()} · ${course.session}"
    return ShareContent(
        name = "evaluation",
        title = title,
        picture = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.half)) {
                CourseCard(course)
                EvaluationRow(evaluation, accent = CourseColors.forCourse(course.acronym), date = date, labels = labels, expanded = true, forPicture = true)
            }
        },
        text = rowsAsText(title, subtitle, evaluationRows(evaluation, labels, date)) +
            evaluation.teacherMessage.takeIf { it.isNotBlank() }?.let { "\n$it\n" }.orEmpty(),
    )
}

private fun classShare(course: SignetsCourse, summary: SignetsCourseSummary, labels: ShareLabels): ShareContent {
    val title = "${course.acronym} · ${course.title.trim()}"
    return ShareContent(
        name = "class-stats",
        title = title,
        picture = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.half)) {
                CourseCard(course)
                ClassStatsCard(summary, labels)
            }
        },
        text = rowsAsText(title, "${labels.group} ${course.group} · ${course.session}", classRows(summary, labels)),
    )
}

private fun courseShare(course: SignetsCourse, summary: SignetsCourseSummary, labels: ShareLabels): ShareContent {
    val title = "${course.acronym} · ${course.title.trim()}"
    val subtitle = "${labels.group} ${course.group} · ${course.credits} cr. · ${course.session}"
    return ShareContent(
        name = "grades",
        title = title,
        picture = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.half)) {
                CourseCard(course, footer = formatStanding(summary.currentMark, summary, labels))
                ClassStatsCard(summary, labels)
                val shown = summary.evaluations
                Column(verticalArrangement = Arrangement.spacedBy(GroupGap)) {
                    shown.forEachIndexed { i, evaluation ->
                        EvaluationRow(
                            evaluation, accent = CourseColors.forCourse(course.acronym), labels = labels,
                            roundTop = i == 0, roundBottom = i == shown.lastIndex, forPicture = true,
                        )
                    }
                }
            }
        },
        text = buildString {
            append(rowsAsText(title, subtitle, classRows(summary, labels)))
            append('\n').append(labels.evaluations).append('\n')
            summary.evaluations.forEach { evaluation ->
                append(evaluation.title).append(" (").append(trimNumber(evaluation.weight)).append(" %) : ")
                append(formatPercent(evaluation.mark, evaluation.outOf, labels)).append('\n')
            }
        },
    )
}

private data class ShareLabels(
    val mark: String,
    val average: String,
    val median: String,
    val weighted: String,
    val deviation: String,
    val percentile: String,
    val targetDate: String,
    val current: String,
    val weight: String,
    val evaluations: String,
    val group: String,
    val locale: Locale,
    val asPercent: Boolean,
)

private fun evaluationRows(
    evaluation: SignetsEvaluation,
    labels: ShareLabels,
    date: String?,
): List<Pair<String, String>> = listOf(
    labels.mark to formatPercent(evaluation.mark, evaluation.outOf, labels),
    labels.average to formatPercent(evaluation.passMark, evaluation.outOf, labels),
    labels.median to formatPercent(evaluation.median, evaluation.outOf, labels),
    labels.weighted to formatWeighted(evaluation, labels),
    labels.deviation to (evaluation.standardDeviation?.toString() ?: "—"),
    labels.percentile to (evaluation.percentileRank?.toString() ?: "—"),
    labels.targetDate to formatDate(date, labels.locale),
).filterNot { (label, _) -> label == labels.targetDate && date.isNullOrBlank() }

private fun classRows(summary: SignetsCourseSummary, labels: ShareLabels): List<Pair<String, String>> = listOf(
    labels.current to formatStanding(summary.currentMark, summary, labels),
    labels.average to formatStanding(summary.passMark, summary, labels),
    labels.median to formatStanding(summary.median, summary, labels),
    labels.deviation to (summary.standardDeviation?.toString() ?: "—"),
    labels.percentile to (summary.percentileRank?.toString() ?: "—"),
)

private fun trimNumber(value: Double): String =
    if (value % 1.0 == 0.0) value.toInt().toString() else formatString("%.1f", value)
