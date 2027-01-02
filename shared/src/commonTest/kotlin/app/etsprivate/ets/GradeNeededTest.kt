package app.etsprivate.ets

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GradeNeededTest {
    private fun eval(mark: Double?, weight: Double, ignored: Boolean = false) =
        SignetsEvaluation("x", mark, 50.0, weight, null, null, null, null, mark != null, ignored, "", null)

    private fun standing(vararg e: SignetsEvaluation) =
        gradeStanding(SignetsCourseSummary(null, null, 100.0, null, null, null, null, e.toList()))

    @Test fun countsWhatIsMarkedAndLeavesTheRest() {
        val s = standing(eval(40.0, 30.0), eval(null, 30.0), eval(10.0, 20.0, ignored = true))!!
        assertEquals(24.0, s.earned, 1e-9)
        assertEquals(70.0, s.left, 1e-9)
        assertEquals(80.0, s.needed(80), 1e-9)
        assertEquals(94.0, s.best, 1e-9)
    }

    @Test fun saysNothingBeforeTheFirstMarkOrAfterTheLast() {
        assertNull(standing(eval(null, 50.0)))
        assertNull(standing(eval(40.0, 60.0), eval(30.0, 40.0)))
    }
}
