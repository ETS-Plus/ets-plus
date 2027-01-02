package app.etsprivate

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.etsprivate.settings.Settings
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NavDestinationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private fun bar() = NavDestination.bar(NavDestination.chosen(context)).map { it.id }

    @Test fun aBarSavedByAnOlderVersionKeepsEtsFirstAndSettingsLast() {
        assertEquals(listOf("ets", "schedule", "mail", "transit", "settings"), bar())
        Settings.setNavDestinations(context, listOf("settings", "profile", "grades", "map", "ets", "mail", "moodle", "external"))
        assertEquals(listOf("ets", "grades", "mail", "moodle", "settings"), bar())
        Settings.setNavDestinations(context, emptyList())
        assertEquals(listOf("ets", "settings"), bar())
    }
}
