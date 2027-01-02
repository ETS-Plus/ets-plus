package app.etsprivate.ets

import android.content.Context
import androidx.compose.foundation.layout.Column
import app.etsprivate.cache.MemoryCache
import app.etsprivate.settings.AppThemeMode
import app.etsprivate.settings.NOTIFICATIONS_PAGE_KEY
import app.etsprivate.settings.PAGE_KEY
import app.etsprivate.settings.SettingsCategory
import app.etsprivate.settings.SettingsScreen
import app.etsprivate.shots.ShotTest
import app.etsprivate.ui.platform.BackgroundChecks
import app.etsprivate.ui.platform.PlatformSettings
import java.time.LocalDate
import org.junit.Test
import org.robolectric.annotation.Config

class NoticeShots : ShotTest() {
    private fun settings(name: String, dark: Boolean) {
        PlatformSettings.background = object : BackgroundChecks {
            override fun allowed(context: Context) = true
            override fun requestAllowed(context: Context) = Unit
            override fun scheduleMail(context: Context) = Unit
            override fun scheduleEts(context: Context) = Unit
            override fun lastMail(context: Context) = 0L
            override fun lastEts(context: Context) = 0L
        }
        MemoryCache.put(PAGE_KEY, SettingsCategory.NOTIFICATIONS)
        MemoryCache.put(NOTIFICATIONS_PAGE_KEY, null)
        shot(name, dark) { SettingsScreen(AppThemeMode.LIGHT, {}) }
    }

    @Test fun notifications() = settings("notifications", false)

    @Config(qualifiers = "+fr-night")
    @Test fun notificationsFrenchDark() = settings("notifications_fr_dark", true)

    @Config(qualifiers = "+fr")
    @Test fun encouragement() {
        val today = LocalDate.now()
        val session = SignetsSession("H2027", "Hiver 2027", today.minusDays(40).toString(), today.plusDays(60).toString())
        val course = SignetsCourse("LOG121", "Conception orientée objet", "01", "H2027", "4", null)
        val exam = SignetsEvaluation("Examen intra", null, 100.0, 30.0, null, null, null, null, false, false, "", today.toString())
        val second = SignetsEvaluation("Examen intra 2", null, 100.0, 30.0, null, null, null, null, false, false, "", today.toString())
        val tomorrow = SignetsEvaluation("Examen de demain", null, 100.0, 30.0, null, null, null, null, false, false, "", today.plusDays(1).toString())
        val data = EtsData(SignetsProfile("", "", "", "", ""), emptyList(), listOf(session), listOf(course), session, emptyList())
        shot("encouragement") {
            Column { EncouragementBanner(data, mapOf(summaryKey(course) to SignetsCourseSummary(null, null, 100.0, null, null, null, null, listOf(exam, second, tomorrow))), emptyList()) }
        }
    }
}
