package app.etsprivate

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.zIndex
import app.etsprivate.res.stringResource
import app.etsprivate.settings.AppThemeMode
import app.etsprivate.settings.Settings as AppSettings
import app.etsprivate.time.nowMillis
import app.etsprivate.ui.AppFrame
import app.etsprivate.ui.BarButton
import app.etsprivate.ui.Immersive
import app.etsprivate.ui.OfflineBanner
import app.etsprivate.ui.platform.PlatformSettings
import app.etsprivate.ui.platform.Shell
import app.etsprivate.ui.platform.platformContext
import app.etsprivate.ui.rememberOffline
import app.etsprivate.ui.theme.LocalSemanticColors

data class NotificationTarget(
    val tab: String,
    val folder: String? = null,
    val uid: Long? = null,
    val courseAcronym: String? = null,

    val evaluationTitle: String? = null,

    val page: String? = null,
) {
    companion object {
        const val EXTRA_TAB = "open_tab"
        const val EXTRA_PAGE = "open_page"
        const val EXTRA_FOLDER = "open_folder"
        const val EXTRA_UID = "open_uid"
        const val EXTRA_COURSE = "open_course"
        const val EXTRA_EVALUATION = "open_evaluation"
        const val TAB_MAIL = "mail"
        const val TAB_ETS = "ets"
    }
}

@Composable
fun AppWindow(
    deepLink: NotificationTarget?,
    onDeepLinkConsumed: () -> Unit,
    themeMode: AppThemeMode,
    onThemeChange: (AppThemeMode) -> Unit,

    openOn: NavDestination? = null,

    keepTabs: Boolean = true,

    around: @Composable () -> Unit = {},
) {
    Surface(modifier = Modifier.fillMaxSize()) {
        val offline = rememberOffline()
        Column(modifier = Modifier.fillMaxSize()) {
            OfflineBanner(offline)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .then(if (offline) Modifier.consumeWindowInsets(WindowInsets.statusBars) else Modifier),
            ) {
                around()
                MainScaffold(deepLink, onDeepLinkConsumed, themeMode, onThemeChange, openOn, keepTabs)
            }
        }
    }
}

@Composable
private fun MainScaffold(
    deepLink: NotificationTarget?,
    onDeepLinkConsumed: () -> Unit,
    themeMode: AppThemeMode,
    onThemeChange: (AppThemeMode) -> Unit,
    openOn: NavDestination?,
    keepTabs: Boolean,
) {
    val context = platformContext()

    var destinations by remember { mutableStateOf(NavDestination.bar(NavDestination.chosen(context))) }

    var selectedId by rememberSaveable {
        val start = openOn?.id ?: AppSettings.getStartDestination(context)
        mutableStateOf(destinations.firstOrNull { it.id == start }?.id ?: destinations.first().id)
    }
    val selected = destinations.firstOrNull { it.id == selectedId } ?: destinations.first()

    remember { selected.open() }

    val resetKeys = remember { mutableStateMapOf<Tab, Int>() }

    val showingOn = remember { mutableStateMapOf<Tab, NavDestination>() }
    showingOn[selected.tab] = selected

    LaunchedEffect(deepLink) {
        val target = deepLink ?: return@LaunchedEffect

        target.page?.let { id ->
            if (!Shell.openDestination(id)) {
                NavDestination.byId(id)?.let { wanted ->
                    wanted.open()
                    destinations.firstOrNull { it.tab == wanted.tab }?.let { button ->
                        selectedId = button.id
                        showingOn[button.tab] = button
                        resetKeys[button.tab] = (resetKeys[button.tab] ?: 0) + 1
                    }
                }
            }
            onDeepLinkConsumed()
            return@LaunchedEffect
        }
        val tab = when (target.tab) {
            NotificationTarget.TAB_MAIL -> Tab.MAIL
            else -> Tab.ETS
        }

        (destinations.firstOrNull { it.tab == tab } ?: NavDestination.entries.first { it.tab == tab }).let {
            selectedId = it.id
            showingOn[it.tab] = it
        }
        when (target.tab) {
            NotificationTarget.TAB_MAIL -> if (target.uid != null) AppShell.pendingMail = target
            else -> {
                AppShell.pendingCourse = target.courseAcronym
                AppShell.pendingEvaluation = target.evaluationTitle
            }
        }
        onDeepLinkConsumed()
    }

    AppShell.theme = themeMode
    AppShell.onThemeChange = onThemeChange
    AppShell.onDestinationsChange = { destinations = it }
    Shell.openDestination = { id ->
        val target = destinations.firstOrNull { it.id == id }
        if (target == null) {
            false
        } else {
            target.open()
            selectedId = target.id
            showingOn[target.tab] = target
            resetKeys[target.tab] = (resetKeys[target.tab] ?: 0) + 1
            true
        }
    }

    var lastTap by remember { mutableStateOf("" to 0L) }

    var switchingSince by remember { mutableStateOf(0L) }
    LaunchedEffect(switchingSince) {
        if (switchingSince == 0L) return@LaunchedEffect
        withFrameNanos { }
        withFrameNanos { }
        switchingSince = 0L
    }
    fun tap(destination: NavDestination) {
        val tappedAt = nowMillis()
        if (switchingSince != 0L || tappedAt - lastTap.second < TAP_GAP_MS) return
        if (destination.id == lastTap.first && tappedAt - lastTap.second < TAP_SETTLE_MS) return
        lastTap = destination.id to tappedAt
        switchingSince = tappedAt

        val alreadyHere = selectedId == destination.id

        val sameScreen = !alreadyHere && selected.tab == destination.tab

        val remembers = AppSettings.getRememberPages(context) ||
            (destination.tab == Tab.MAIL && AppSettings.getRememberMail(context))

        val forget = !remembers && !destination.atStart()
        if (alreadyHere || sameScreen || forget) destination.reset()
        val moved = !alreadyHere && destination.open()
        if (alreadyHere || sameScreen || forget || moved) {
            resetKeys[destination.tab] = (resetKeys[destination.tab] ?: 0) + 1
        }
        selectedId = destination.id
        showingOn[destination.tab] = destination
    }
    AppFrame(
        destinations.map { destination ->
            BarButton(
                label = stringResource(destination.label),
                icon = destination.icon,
                selected = selectedId == destination.id,

                notice = destination.tab == Tab.SETTINGS && PlatformSettings.updateBadge(),
            ) { tap(destination) }
        },
    ) { padding ->
        val visited = remember { mutableStateListOf<Tab>() }
        if (selected.tab !in visited) visited.add(selected.tab)

        Surface(modifier = Modifier.fillMaxSize()) {
            val immersive = Immersive.hideBottomBar
            Box(
                modifier = Modifier.fillMaxSize().padding(
                    if (immersive) PaddingValues(top = padding.calculateTopPadding()) else padding,
                ),
            ) {
                (if (keepTabs) visited else listOf(selected.tab)).forEach { tab ->
                    val page = showingOn[tab] ?: return@forEach
                    val showing = tab == selected.tab

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(if (showing) 1f else 0f)

                            .then(if (showing) Modifier else Modifier.clipToBounds())
                            .background(MaterialTheme.colorScheme.surface),
                    ) {
                        val scheme = MaterialTheme.colorScheme
                        val semantic = LocalSemanticColors.current
                        val kept = remember(tab) { mutableStateOf(scheme to semantic) }
                        SideEffect { if (showing) kept.value = scheme to semantic }
                        val (tabScheme, tabSemantic) = if (showing) scheme to semantic else kept.value
                        MaterialTheme(colorScheme = tabScheme, typography = MaterialTheme.typography) {
                            CompositionLocalProvider(LocalSemanticColors provides tabSemantic) {
                                key(tab, resetKeys[tab] ?: 0) {
                                    page.Content(showing)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val TAP_SETTLE_MS = 600L
private const val TAP_GAP_MS = 250L
