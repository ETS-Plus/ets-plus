package app.etsprivate.shared

import kotlin.test.Test
import kotlin.test.assertEquals

class MarksFormatTest {
    @Test
    fun percent_or_over_total() {
        assertEquals("85%", formatMark(17.0, 20.0, asPercent = true, '.'))
        assertEquals("17/20", formatMark(17.0, 20.0, asPercent = false, '.'))
        assertEquals("17,5/20", formatMark(17.5, 20.0, asPercent = false, ','))
        assertEquals("8.55/10", formatMark(8.55, 10.0, asPercent = false, '.'))
        assertEquals("—", formatMark(null, 20.0, asPercent = true, '.'))
    }
}
