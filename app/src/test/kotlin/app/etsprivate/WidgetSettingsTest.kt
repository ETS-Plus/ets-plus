package app.etsprivate

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import app.etsprivate.settings.Settings
import app.etsprivate.widget.ModuleWidgetReceiver
import app.etsprivate.widget.WidgetSettingsActivity
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en")
class WidgetSettingsTest {
    @get:Rule val rule = createEmptyComposeRule()

    @Test fun `it opens and keeps a change`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val shadow = shadowOf(AppWidgetManager.getInstance(context))
        val id = shadow.createWidget(ModuleWidgetReceiver::class.java, R.layout.widget_reload_spinner)
        val intent = Intent(context, WidgetSettingsActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        ActivityScenario.launch<WidgetSettingsActivity>(intent).use {
            val before = Settings.isWidgetClear(context, id)
            rule.onNodeWithText(context.getString(R.string.settings_widget_clear)).performClick()
            rule.waitForIdle()
            assertTrue(Settings.isWidgetClear(context, id) != before)
        }
    }
}
