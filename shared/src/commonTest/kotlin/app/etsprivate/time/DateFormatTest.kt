package app.etsprivate.time

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DateFormatTest {
    private val t = LocalDateTime(2026, 10, 5, 13, 30, 7)

    @Test
    fun french_like_java() {
        assertEquals("lundi 5 octobre", formatDate(t, "EEEE d MMMM", true))
        assertEquals("lundi, 5 octobre", formatDate(t, "EEEE, d MMMM", true))
        assertEquals("lun. 5 oct.", formatDate(t, "EEE d MMM", true))
        assertEquals("octobre 2026", formatDate(t, "MMMM yyyy", true))
        assertEquals("L", formatDate(t, "EEEEE", true))
        assertEquals("5 octobre 2026", formatDate(t, "d MMMM yyyy", true))
    }

    @Test
    fun english_like_java() {
        assertEquals("Monday 5 October", formatDate(t, "EEEE d MMMM", false))
        assertEquals("Mon 5 Oct", formatDate(t, "EEE d MMM", false))
        assertEquals("Mon", formatDate(t, "EEE", false))
    }

    @Test
    fun numeric_and_quoted() {
        assertEquals("2026-10-05", formatDate(t, "yyyy-MM-dd", true))
        assertEquals("2026-10-05T13:30:07", formatDate(t, "yyyy-MM-dd'T'HH:mm:ss", true))
        assertEquals("13:30", formatDate(t, "HH:mm", true))
        assertEquals("2026-10-05 13:30", formatDate(t, "yyyy-MM-dd HH:mm", true))
    }

    @Test
    fun parsing() {
        assertEquals(LocalDate(2026, 10, 5), parseIsoDate("2026-10-05"))
        assertEquals(t, parseIsoDateTime("2026-10-05T13:30:07"))
        assertEquals(LocalDateTime(2026, 10, 5, 13, 30), parseIsoDateTime("2026-10-05 13:30"))
        assertNull(parseIsoDate("nope"))
    }
}
