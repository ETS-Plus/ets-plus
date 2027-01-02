package app.etsprivate.ets

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ClassDaysTest {
    private fun on(day: String) = SignetsActivityOccurrence("LOG121-01", "", "Cours", "", "$day 13:30:00", "$day 17:00:00")
    private fun mark(title: String, mark: Double?, date: String?) =
        SignetsEvaluation(title, mark, 100.0, 10.0, null, null, null, null, true, false, "", date)

    @Test fun fridayEveningIsFollowedByMonday() {
        val classes = listOf(on("2026-10-05"), on("2026-10-02"), on("2026-10-06"))
        assertEquals("2026-10-05", nextClassDay(classes, "2026-10-02"))
        assertNull(nextClassDay(classes, "2026-10-06"))
    }

    @Test fun aDayPastAWeekIsCalledByItsDate() {
        val friday = LocalDate(2026, 10, 2)
        assertNull(dayAheadPattern(friday, LocalDate(2026, 10, 3)))
        assertEquals("EEEE", dayAheadPattern(friday, LocalDate(2026, 10, 8)))
        assertEquals("EEEE d MMMM", dayAheadPattern(friday, LocalDate(2026, 10, 9)))
    }

    @Test fun theNewestMarkGoesByDateThenByOrder() {
        val all = listOf(mark("Labo 1", 80.0, "2026-10-01"), mark("Intra", 70.0, "2026-10-20"), mark("Quiz", 90.0, null), mark("Final", null, "2026-12-15"))
        assertEquals("Intra", newestMark(all) { it.targetDate }?.title)
        assertEquals("Quiz", newestMark(all.map { it.copy(targetDate = null) }) { it.targetDate }?.title)
        assertNull(newestMark(emptyList()) { null })
    }

    @Test fun theDayBeforeCrossesTheYear() {
        assertEquals("2026-12-31", dayBefore("2027-01-01"))
        assertEquals("", dayBefore(""))
    }
}
