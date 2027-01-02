package app.etsprivate.ets

import app.etsprivate.time.localDateTimeOf
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MoodleTest {
    @Test fun theTokenIsTheMiddleOfTheAnswer() {
        assertEquals("abc", Moodle.tokenIn(Base64.encode("sig:::abc:::private".encodeToByteArray())))
        assertEquals("abc", Moodle.tokenIn(Base64.encode("sig:::abc".encodeToByteArray()).trimEnd('=')))
        assertNull(Moodle.tokenIn("not base 64 !"))
        assertNull(Moodle.tokenIn(Base64.encode("nothing".encodeToByteArray())))
    }

    @Test fun acronyms() {
        assertEquals("LOG121", moodleAcronym("S20263-LOG121-06"))
        assertEquals(listOf("A2026", "E2027", ""), listOf("S20263-LOG121-06", "S20272-LOG121-06", "Aide").map(::moodleSession))
        assertEquals("Centre d'aide", moodleAcronym("Centre d'aide"))
    }

    @Test fun dues() {
        val at = 1_800_000_000L
        val due = moodleDues("""{"events":[{"id":1,"name":"Devoir 1 est attendu","activityname":"Devoir 1 &amp; rapport","timesort":$at,"url":"u","course":{"id":9,"shortname":"S20271-LOG121-01"}}]}""").single()
        assertEquals("Devoir 1 & rapport", due.title)
        assertEquals("LOG121", due.acronym)
        fun course(session: String) = SignetsCourse("LOG121", "x", "01", session, "4", null)

        assertTrue(due.isOf(course("H2027")))
        assertFalse(due.isOf(course("H2026")))
        assertEquals(localDateTimeOf(at * 1000).toString().take(16), "${due.date}T${due.time}")
        assertTrue(sameWork(due, "log121", "Devoir 1", due.date))
        assertFalse(sameWork(due, "LOG121", "Devoir 2", due.date))
        assertFalse(sameWork(due, "LOG121", "Devoir 1", "2027-01-01"))
    }

    @Test fun coursesOfTheTermComeFirst() {
        val day = 24 * 3600L
        val now = 1_800_000_000L
        fun course(id: Int, name: String, start: Long, end: Long) = """{"id":$id,"shortname":"$name","fullname":"$name","startdate":$start,"enddate":$end}"""
        val list = moodleCourses("[${course(1, "S1-AAA111-01", now - 300 * day, now - 200 * day)},${course(2, "S2-ZZZ999-01", now - 10 * day, now + 90 * day)},${course(3, "Aide", 0, 0)}]", now)
        assertEquals(listOf(3L to true, 2L to true, 1L to false), list.sortedBy { it.acronym != "Aide" }.map { it.id to it.current })
        assertEquals(1L, list.last().id)
    }

    @Test fun sectionsKeepWhatCanBeOpened() {
        val json = """[{"id":1,"name":"Semaine 1","summary":"<p>Intro</p>","modules":[
            {"id":5,"name":"Notes","modname":"resource","url":"u","uservisible":true,"contents":[{"type":"file","filename":"n.pdf","fileurl":"f","filesize":10,"mimetype":"application/pdf"}]},
            {"id":6,"name":"Hidden","modname":"assign","uservisible":false},
            {"id":7,"name":"Sub","modname":"subsection"}]},
            {"id":2,"name":"Empty","summary":"","modules":[]}]"""
        assertEquals(listOf(MoodleSection("Semaine 1", "Intro", listOf(MoodleItem("Notes", "resource", "u", listOf(MoodleFile("n.pdf", "f", "application/pdf", 10)))))), moodleSections(json))
    }

    @Test fun news() {
        val post = moodleNews("""{"discussions":[{"id":3,"discussion":4,"subject":"Salle","message":"<p>Bonjour</p><p>A-1600</p>","userfullname":"Prof","created":5,"timemodified":6}]}""").single()
        assertEquals(MoodleNews(4, "Salle", "Prof", 6000, "Bonjour\nA-1600"), post)
    }
}
