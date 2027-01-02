@file:OptIn(ExperimentalComposeUiApi::class)

package app.etsprivate.ets

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assignment
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.outlined.Web
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import app.etsprivate.auth.OAuthWebView
import app.etsprivate.auth.TokenStore
import app.etsprivate.cache.MemoryCache
import app.etsprivate.cache.rememberCached
import app.etsprivate.mail.AttachmentPreviewScreen
import app.etsprivate.mail.fileType
import app.etsprivate.mail.formatAttachmentSize
import app.etsprivate.mail.showFile
import app.etsprivate.platform.isFrench
import app.etsprivate.res.R
import app.etsprivate.res.stringResource
import app.etsprivate.time.formatDate
import app.etsprivate.time.localDateTimeOf
import app.etsprivate.time.localToday
import app.etsprivate.ui.AppBottomSheet
import app.etsprivate.ui.AppFeedback
import app.etsprivate.ui.AppTopBar
import app.etsprivate.ui.Clock
import app.etsprivate.ui.ExpressivePage
import app.etsprivate.ui.GroupMargin
import app.etsprivate.ui.InAppBrowser
import app.etsprivate.ui.LoadedPage
import app.etsprivate.ui.PreparingOverlay
import app.etsprivate.ui.SectionTitleHeight
import app.etsprivate.ui.SettingsGroup
import app.etsprivate.ui.SettingsItem
import app.etsprivate.ui.SignInPrompt
import app.etsprivate.ui.Trailing
import app.etsprivate.ui.dayLabel
import app.etsprivate.ui.pageColor
import app.etsprivate.ui.platform.openUrl
import app.etsprivate.ui.platform.platformContext
import app.etsprivate.ui.rememberSectionScroll
import app.etsprivate.ui.theme.Spacing
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

private const val TOO_BIG = 60L * 1024 * 1024

@Composable
fun MoodleScreen(onBack: (() -> Unit)?, visible: Boolean) {
    val context = platformContext()
    val signedIn = remember(TokenStore.revision) { Moodle.token(context) != null }
    if (!signedIn) {
        MoodleSignIn(onBack, visible)
        return
    }
    var course by remember { mutableStateOf(MemoryCache.get<MoodleCourse>(Moodle.OPEN_COURSE)) }
    LaunchedEffect(course) { MemoryCache.put(Moodle.OPEN_COURSE, course) }
    var site by remember { mutableStateOf<String?>(null) }
    val scroll = rememberSectionScroll()

    val titlePx = with(LocalDensity.current) { SectionTitleHeight.roundToPx() }
    val courseScroll = remember(course?.id) { ScrollState(titlePx) }
    var opened by remember(course?.id) { mutableStateOf(setOf<Int>()) }
    site?.let {
        InAppBrowser(it, onBack = { site = null }, visible = visible)
        return
    }
    val reading = course
    if (reading != null) {
        BackHandler(enabled = visible) { course = null }
        MoodleCoursePage(reading, courseScroll, opened, { opened = it }, onBack = { course = null }, onSite = { site = it })
        return
    }
    if (onBack != null) BackHandler(enabled = visible, onBack = onBack)
    var again by remember { mutableIntStateOf(0) }
    val courses = rememberCached("ets/moodle/courses", ::moodleCourses, again) { Moodle.courses(context) }
    LaunchedEffect(again) { quietly { Moodle.refreshDue(context) } }
    var older by remember { mutableStateOf(false) }
    var allDue by remember { mutableStateOf(false) }
    PullToRefreshBox(isRefreshing = again > 0 && courses.loading, onRefresh = { again++ }, modifier = Modifier.fillMaxSize()) {
        ExpressivePage(title = "Moodle", onBack = onBack, actions = { SiteButton { site = "${Moodle.SITE}/my/" } }, scroll = scroll) {
            LoadedPage(courses) { all ->
                val today = localToday().toString()
                val dues = remember(Moodle.revision) { Moodle.dues() }.filter { it.date >= today }
                SettingsGroup(header = stringResource(R.string.moodle_due)) {
                    if (dues.isEmpty()) row { SettingsItem(it, title = stringResource(R.string.moodle_nothing_due)) }
                    dues.take(if (allDue) dues.size else 6).forEach { due ->
                        row { shape ->
                            SettingsItem(
                                shape,
                                title = due.title,
                                summary = "${due.acronym} · ${dayLabel(LocalDate.parse(due.date), "EEEE d MMMM").replaceFirstChar { it.titlecase() }}, ${Clock.hhmm(context, due.time)}",
                                icon = Icons.Outlined.Assignment,
                                iconColor = CourseColors.forCourse(due.acronym),
                                onClick = { site = due.url },
                            )
                        }
                    }
                    if (dues.size > 6 && !allDue) row { shape -> SettingsItem(shape, title = stringResource(R.string.moodle_all_due), onClick = { allDue = true }) }
                }
                val (current, past) = all.partition { it.current }
                @Composable
                fun group(header: String?, list: List<MoodleCourse>) = SettingsGroup(header = header) {
                    list.forEach { item ->
                        row { shape ->
                            SettingsItem(
                                shape,
                                title = item.name,
                                summary = item.acronym.takeIf { it !in item.name },
                                icon = CourseIcons.forCourse(item.acronym, item.name),
                                iconColor = CourseColors.forCourse(item.acronym),
                                trailing = Trailing.Chevron,
                                onClick = { course = item },
                            )
                        }
                    }
                }
                if (current.isNotEmpty()) group(stringResource(R.string.moodle_courses), current)
                if (past.isNotEmpty()) {
                    SettingsGroup {
                        row { shape ->
                            SettingsItem(
                                shape, title = stringResource(R.string.moodle_older), trailing = expandIcon(older), onClick = { older = !older },
                            )
                        }
                    }
                    if (older) group(null, past)
                }
            }
        }
    }
}

@Composable
private fun MoodleCoursePage(
    course: MoodleCourse,
    scroll: ScrollState,
    opened: Set<Int>,
    onOpened: (Set<Int>) -> Unit,
    onBack: () -> Unit,
    onSite: (String) -> Unit,
) {
    val context = platformContext()
    val scope = rememberCoroutineScope()
    val sections = rememberCached("ets/moodle/contents/${course.id}", ::moodleSections) { Moodle.contents(context, course.id) }
    val news = rememberCached("ets/moodle/news/${course.id}", ::moodleNews) { Moodle.news(context, course.id) }
    var post by remember { mutableStateOf<MoodleNews?>(null) }
    var allNews by remember { mutableStateOf(false) }
    var fetching by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<Triple<String, String, ByteArray>?>(null) }
    preview?.let { (name, type, bytes) ->
        AttachmentPreviewScreen(name, type, bytes) { preview = null }
        return
    }
    fun open(file: MoodleFile, page: String) {
        if (fetching) return
        if (file.size > TOO_BIG) return onSite(page)
        fetching = true
        scope.launch {
            try {
                val bytes = Moodle.file(context, file)
                showFile(context, file.name, fileType(file.name, file.type), bytes) { name, type, data -> preview = Triple(name, type, data) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                AppFeedback.show(R.string.moodle_file_failed.text)
            } finally {
                fetching = false
            }
        }
    }
    fun open(item: MoodleItem) {
        val only = item.files.singleOrNull()
        when {
            item.kind == "url" && only?.url?.startsWith("http") == true -> openUrl(context, only.url)
            item.kind == "resource" && only != null -> open(only, item.url)
            item.url.isNotBlank() -> onSite(item.url)
        }
    }
    ExpressivePage(
        title = course.acronym, onBack = onBack, scroll = scroll,
        actions = { SiteButton { onSite("${Moodle.SITE}/course/view.php?id=${course.id}") } },
    ) {
        news.value?.takeIf { it.isNotEmpty() }?.let { posts ->
            SettingsGroup(header = stringResource(R.string.moodle_news)) {
                posts.take(if (allNews) posts.size else 2).forEach { item ->
                    row { shape ->
                        SettingsItem(shape, title = item.title, summary = "${item.author} · ${newsDay(item)}", icon = Icons.Outlined.Campaign, onClick = { post = item })
                    }
                }
                if (posts.size > 2 && !allNews) row { shape -> SettingsItem(shape, title = stringResource(R.string.moodle_all_news), onClick = { allNews = true }) }
            }
        }
        LoadedPage(sections) { list ->
            if (list.isEmpty()) {
                Text(stringResource(R.string.moodle_empty), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = GroupMargin + Spacing.oneHalf, vertical = Spacing.default))
            }
            list.forEachIndexed { index, section ->
                val open = index in opened || list.size == 1
                SettingsGroup {
                    row { shape ->
                        SettingsItem(
                            shape, title = section.name, trailing = expandIcon(open),
                            onClick = { onOpened(if (open) opened - index else opened + index) },
                        )
                    }
                    if (!open) return@SettingsGroup
                    if (section.text.isNotBlank()) row { shape -> SettingsItem(shape, title = section.text) }
                    section.items.forEach { item ->
                        row { shape ->
                            SettingsItem(
                                shape,
                                title = item.name,
                                summary = item.files.singleOrNull()?.takeIf { item.kind == "resource" && it.size > 0 }?.let { formatAttachmentSize(it.size) },
                                icon = if (item.kind == "label") null else moodleIcon(item.kind),
                                onClick = if (item.kind == "label" || (item.url.isBlank() && item.files.isEmpty())) null else ({ open(item) }),
                            )
                        }
                        if (item.kind == "folder") item.files.forEach { file ->
                            row { shape ->
                                SettingsItem(
                                    shape, title = file.name, summary = "${item.name} · ${formatAttachmentSize(file.size)}", icon = Icons.Outlined.Description,
                                    onClick = { open(file, item.url) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    if (fetching) PreparingOverlay(stringResource(R.string.moodle_opening))
    post?.let { item ->
        AppBottomSheet(title = item.title, onDismissRequest = { post = null }) { close ->
            Text("${item.author} · ${newsDay(item)}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(item.text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = Spacing.default))

            DetailRow(Icons.Outlined.OpenInBrowser, onClick = { close { post = null; onSite("${Moodle.SITE}/mod/forum/discuss.php?d=${item.id}") } }) {
                Text(stringResource(R.string.moodle_see_on_site), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

private fun newsDay(news: MoodleNews): String = formatDate(localDateTimeOf(news.at).date, "d MMMM", isFrench())

private fun expandIcon(open: Boolean) = Trailing.Custom {
    Icon(if (open) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

private fun moodleIcon(kind: String): ImageVector = when (kind) {
    "assign" -> Icons.Outlined.Assignment
    "quiz" -> Icons.Outlined.Quiz
    "folder" -> Icons.Outlined.Folder
    "forum" -> Icons.Outlined.Forum
    "url" -> Icons.Outlined.Link
    "resource" -> Icons.Outlined.Description
    else -> Icons.Outlined.Web
}

@Composable
private fun SiteButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) { Icon(Icons.Outlined.OpenInBrowser, contentDescription = stringResource(R.string.moodle_see_on_site)) }
}

@Composable
private fun MoodleSignIn(onBack: (() -> Unit)?, visible: Boolean) {
    val context = platformContext()
    val scope = rememberCoroutineScope()
    var signingIn by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    val failed = stringResource(R.string.error_sign_in_failed)
    if (signingIn) {
        OAuthWebView(
            authorizeUrl = remember { Moodle.signInUrl() },
            redirectPrefix = Moodle.REDIRECT,
            onCode = { answer ->
                signingIn = false
                if (Moodle.signIn(context, answer)) scope.launch { quietly { Moodle.refreshDue(context) } } else status = failed
            },
            onError = { signingIn = false; status = it },
            onCancel = { signingIn = false },
        )
        return
    }

    var site by remember { mutableStateOf(false) }
    if (site) {
        InAppBrowser(Moodle.SITE, onBack = { site = false }, visible = visible)
        return
    }
    if (onBack != null) BackHandler(enabled = visible, onBack = onBack)
    Column(modifier = Modifier.fillMaxSize().background(pageColor)) {
        AppTopBar(title = "Moodle", onBack = onBack, actions = { SiteButton { site = true } })
        SignInPrompt(
            message = stringResource(R.string.moodle_sign_in),
            buttonLabel = stringResource(R.string.sign_in),
            onSignIn = { status = null; signingIn = true },
            status = status,
        )
    }
}

private suspend fun quietly(block: suspend () -> Unit) {
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
    }
}
