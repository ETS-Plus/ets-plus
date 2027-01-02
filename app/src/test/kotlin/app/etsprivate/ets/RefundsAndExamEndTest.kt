package app.etsprivate.ets

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.etsprivate.cache.MemoryCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-w411dp-h891dp")
class RefundsAndExamEndTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun show(vararg open: Boolean) {
        val fees = REFUND_ITEMS.filterNot { it.external }
        MemoryCache.put("ets/refunds", fees.mapIndexed { i, item -> item.url to RefundStatus(open[i], !open[i], "10 $", null, null) }.toMap())
        rule.setContent { RefundsList(onOpen = { throw AssertionError("opened $it") }) }
    }

    @Test fun `cancel all lists what is left and a fee already cancelled opens nothing`() {
        show(true, false, true, true)
        rule.onNodeWithText("Sustainable development fund", useUnmergedTree = true).assertHasNoClickAction()
        rule.onNodeWithText("Cancel all").performClick()
        rule.onNodeWithText("Development fund · 10 $").assertExists()
        rule.onNodeWithText("Science clubs · 10 $").assertExists()
        rule.onNodeWithText("Sustainable development fund · 10 $").assertDoesNotExist()
    }

    @Test fun `no cancel all with a single fee left`() {
        show(false, false, true, false)
        rule.onNodeWithText("Cancel all").assertDoesNotExist()
    }

    @Test fun `an exam ends with its class and an assignment does not`() {
        val course = SignetsCourse("LOG121", "", "01", "H2027", "4", null)
        fun on(code: String, start: String, end: String) = SignetsActivityOccurrence("$code-01", "", "Cours", "", "2027-02-16 $start:00", "2027-02-16 $end:00")
        val classes = listOf(on("LOG121", "09:00", "12:00"), on("MAT145", "13:30", "17:00"))
        fun end(title: String, day: String = "2027-02-16") = evaluationEnd(rule.activity, course, title, day, classes)
        assertEquals("12:00", end("Examen intra"))
        assertEquals("12:00", end("Mini-test 2"))
        assertNull(end("Devoir 1"))
        assertNull(end("Intra", "2027-02-17"))
    }
}
