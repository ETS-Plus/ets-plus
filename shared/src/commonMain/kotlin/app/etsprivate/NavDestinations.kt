package app.etsprivate

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Topic
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.Grade
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import app.etsprivate.cache.MemoryCache
import app.etsprivate.ets.ETS_AT_START
import app.etsprivate.ets.EtsScreen
import app.etsprivate.ets.Moodle
import app.etsprivate.mail.FOLDER_KEY
import app.etsprivate.mail.MailScreen
import app.etsprivate.mail.OPEN_UID_KEY
import app.etsprivate.platform.PlatformContext
import app.etsprivate.res.R
import app.etsprivate.res.StringKey
import app.etsprivate.settings.GENERAL_PAGE_KEY
import app.etsprivate.settings.MAIL_PAGE_KEY
import app.etsprivate.settings.NOTIFICATIONS_PAGE_KEY
import app.etsprivate.settings.PAGE_KEY
import app.etsprivate.settings.Settings as AppSettings
import app.etsprivate.settings.SettingsScreen
import app.etsprivate.settings.TRANSPORT_PAGE_KEY
import app.etsprivate.transport.TRANSPORT_PAGE
import app.etsprivate.ui.platform.PlatformScreens

enum class Tab { ETS, MAIL, TRANSIT, SETTINGS }

enum class NavDestination(
    val id: String,
    val label: StringKey,
    val icon: ImageVector,
    val tab: Tab,

    private val page: String? = null,
) {
    ETS("ets", R.string.tab_ets, Icons.Outlined.School, Tab.ETS),
    SCHEDULE("schedule", R.string.ets_schedule, Icons.Outlined.CalendarMonth, Tab.ETS, "SCHEDULE"),
    GRADES("grades", R.string.ets_notes, Icons.Outlined.Grade, Tab.ETS, "NOTES"),
    EXTERNAL("external", R.string.ets_external, Icons.Outlined.Apps, Tab.ETS, "EXTERNAL"),
    MOODLE("moodle", R.string.service_moodle, Icons.Outlined.Topic, Tab.ETS, "MOODLE"),
    MAIL("mail", R.string.tab_mail, Icons.Outlined.Mail, Tab.MAIL),
    TRANSIT("transit", R.string.tab_transit, Icons.Outlined.DirectionsBus, Tab.TRANSIT),
    SETTINGS("settings", R.string.tab_settings, Icons.Outlined.Settings, Tab.SETTINGS),
    ;

    private val pageKey: String? get() = when (tab) {
        Tab.ETS -> PAGE_ETS
        Tab.TRANSIT -> TRANSPORT_PAGE
        else -> null
    }

    fun open(): Boolean {
        val key = pageKey ?: return false
        if (page == null) return false
        val already = MemoryCache.get<String>(key) == page
        MemoryCache.put(key, page)
        return !already
    }

    fun reset() {
        when (tab) {
            Tab.ETS, Tab.TRANSIT -> {
                MemoryCache.put(pageKey!!, page)
                if (tab == Tab.ETS) MemoryCache.put(Moodle.OPEN_COURSE, null)
            }
            Tab.MAIL -> listOf(FOLDER_KEY, OPEN_UID_KEY).forEach { MemoryCache.put(it, null) }
            Tab.SETTINGS -> listOf(PAGE_KEY, MAIL_PAGE_KEY, GENERAL_PAGE_KEY, TRANSPORT_PAGE_KEY, NOTIFICATIONS_PAGE_KEY)
                .forEach { MemoryCache.put(it, null) }
        }
    }

    fun atStart(): Boolean = when (tab) {
        Tab.ETS -> page == null && MemoryCache.get<Boolean>(ETS_AT_START) == true
        Tab.TRANSIT -> MemoryCache.get<String>(TRANSPORT_PAGE).let { if (page == null) it == null || it == "HOME" else it == page }
        else -> false
    }

    @Composable
    fun Content(visible: Boolean) {
        when (tab) {
            Tab.ETS -> EtsScreen(
                rootPage = page,
                openCourseAcronym = AppShell.pendingCourse,
                openEvaluationTitle = AppShell.pendingEvaluation,
                onOpenHandled = { AppShell.pendingCourse = null; AppShell.pendingEvaluation = null },
                visible = visible,
            )
            Tab.MAIL -> MailScreen(
                openFolder = AppShell.pendingMail?.folder,
                openUid = AppShell.pendingMail?.uid,
                onOpenHandled = { AppShell.pendingMail = null },
                shared = AppShell.pendingShare,
                onSharedHandled = { AppShell.pendingShare = null },
                visible = visible,
            )
            Tab.TRANSIT -> PlatformScreens.transit(visible)
            Tab.SETTINGS -> SettingsScreen(currentTheme = AppShell.theme, onThemeChange = { AppShell.onThemeChange(it) })
        }
    }

    companion object {
        private val DEFAULT = listOf(SCHEDULE, MAIL, TRANSIT)

        const val MAX_CHOSEN = 3

        val CHOICES = entries - ETS - SETTINGS

        fun byId(id: String): NavDestination? = entries.firstOrNull { it.id == id }

        fun chosen(context: PlatformContext): List<NavDestination> =
            AppSettings.getNavDestinations(context)?.mapNotNull(::byId)?.filter { it in CHOICES }?.take(MAX_CHOSEN) ?: DEFAULT

        fun bar(chosen: List<NavDestination>) = listOf(ETS) + chosen + SETTINGS
    }
}
