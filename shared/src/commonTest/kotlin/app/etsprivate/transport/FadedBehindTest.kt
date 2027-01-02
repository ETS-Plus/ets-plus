package app.etsprivate.transport

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals

class FadedBehindTest {
    private val ride = Milestone("", true, null, null, null, null, null, null, null, null, 0, 0, 0.0, 0.0, null, null, null, null, null)
    private val line = listOf(LatLng(45.0, -73.0), LatLng(45.01, -73.0), LatLng(45.02, -73.0))
    private val legs = List(3) { MapLeg(ride, line, Color.Red) }

    @Test
    fun whatIsBehindIsFadedAndTheRestIsNot() {
        assertEquals(legs, fadedBehind(legs, null))
        val drawn = fadedBehind(legs, 1 to 500.0)
        assertEquals(listOf(true, true, false, false), drawn.map { it.color.alpha < 1f })
        assertEquals(drawn[1].points.last(), drawn[2].points.first())
    }
}
