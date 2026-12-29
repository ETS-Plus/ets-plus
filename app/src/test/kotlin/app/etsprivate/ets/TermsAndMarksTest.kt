package app.etsprivate.ets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TermsAndMarksTest {
    private val autumn = SignetsSession("A2026", "Automne 2026", "2026-09-01 00:00:00", "2026-12-20 00:00:00")
    private val winter = SignetsSession("H2027", "Hiver 2027", "2027-01-05 00:00:00", "2027-04-27 00:00:00")

    private fun course(acronym: String, session: String = "A2026") = SignetsCourse(acronym, acronym, "01", session, "4", null)
    private fun evaluation(title: String, mark: Double?, ignored: Boolean = false) =
        SignetsEvaluation(title, mark, 20.0, 10.0, null, null, null, null, true, ignored, "", null)
    private fun summary(vararg evaluations: SignetsEvaluation) =
        SignetsCourseSummary(null, null, 100.0, null, null, null, null, evaluations.toList())

    @Test fun aFinishedTermKeepsItsMarksUntilTheNextBegins() {
        val sessions = listOf(winter, autumn)
        assertEquals("A2026", marksSessionOf(sessions, "2026-12-01")?.shortName)
        assertEquals("A2026", marksSessionOf(sessions, "2026-12-27")?.shortName)
        assertEquals("H2027", marksSessionOf(sessions, "2027-01-05")?.shortName)
    }

    @Test fun termsFollowEachOtherInTime() {
        assertEquals(listOf("A2025", "H2026", "É2026", "A2026", "H2027"), listOf("H2027", "A2026", "A2025", "É2026", "H2026").sortedBy { termOrder(it) })
    }

    @Test fun aRetakenCourseOpensTheOneBeingTaken() {
        val taken = listOf(course("MAT145", "A2025"), course("MAT145", "H2026"))
        assertEquals("H2026", courseNamed(taken, "mat145", "A2026")?.session)
        assertEquals("A2025", courseNamed(taken, "MAT145", "A2025")?.session)
    }

    @Test fun aClassStillToEndIsNotOver() {
        assertTrue("2026-10-05 17:00:00".signetsMinute() > "2026-10-05T13:30:00".signetsMinute())
        assertEquals("13:30", "2026-10-05 13:30:00".signetsHour())
        assertEquals("13:30", "2026-10-05T13:30:00".signetsHour())
    }

    @Test fun aCourseThatDoesNotAnswerKeepsItsMarks() {
        val before = GradesSync.marksSnapshot(emptyMap(), listOf(course("LOG121") to summary(evaluation("Intra", 15.0)), course("MAT350") to null))
        assertEquals(mapOf("LOG121|Intra" to "15.0/20.0"), before)
        val after = GradesSync.marksSnapshot(before, listOf(course("LOG121") to null, course("MAT350") to summary(evaluation("Quiz", 9.0, ignored = true), evaluation("Final", null))))
        assertEquals(before + ("MAT350|Quiz" to "9.0/20.0"), after)
    }

    @Test fun aCourseReadForTheFirstTimeAnnouncesNothing() {
        val first = mapOf("LOG121|Intra" to "15.0/20.0", "MAT350|${GradesSync.UNREAD}" to "")
        val stillUnread = first + ("LOG121|Quiz" to "8.0/10.0")
        assertEquals(setOf("LOG121|Quiz"), GradesSync.newMarks(first, stillUnread).keys)
        val read = mapOf("LOG121|Intra" to "16.0/20.0", "MAT350|Quiz" to "9.0/20.0")
        assertEquals(setOf("LOG121|Intra"), GradesSync.newMarks(first, read).keys)
        assertEquals(setOf("MAT350|Final"), GradesSync.newMarks(read, read + ("MAT350|Final" to "70.0/100.0")).keys)
    }

    @Test fun aTotalWithBonusPointsIsReadWithoutThem() {
        assertEquals(90.0, "90.0+10".signetsTotal(), 0.0)
        assertEquals(6.3, "6,3+2".signetsTotal(), 0.0)
        assertEquals(20.0, "20.0".signetsTotal(), 0.0)
        assertEquals(0.0, "".signetsTotal(), 0.0)
        val before = mapOf("LOG121|Quiz02" to "8.0/0.0")
        assertEquals(emptySet<String>(), GradesSync.newMarks(before, mapOf("LOG121|Quiz02" to "8.0/6.3")).keys)
        assertEquals(setOf("LOG121|Quiz02"), GradesSync.newMarks(before, mapOf("LOG121|Quiz02" to "7.0/6.3")).keys)
    }

    @Test fun anEmptyAnswerEndsTheFirstRead() {
        val unread = "MAT350|${GradesSync.UNREAD}"
        val asked = listOf("LOG121", "MAT350")
        val first = GradesSync.markUnread(emptyMap(), asked, listOf("MAT350"), first = true)
        assertEquals(setOf(unread), first.keys)
        assertEquals(setOf(unread), GradesSync.markUnread(first, asked, listOf("MAT350"), first = false).keys)
        val answered = GradesSync.markUnread(first, asked, emptyList(), first = false)
        assertEquals(emptySet<String>(), answered.keys)
        assertEquals(setOf("MAT350|Quiz"), GradesSync.newMarks(answered, mapOf("MAT350|Quiz" to "9.0/20.0")).keys)
    }
}
