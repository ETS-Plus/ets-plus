package app.etsprivate.demo

import kotlin.test.Test
import kotlin.test.assertTrue

class DemoAnswersTest {
    @Test
    fun every_answer_reads() {
        val d = DemoAnswersData
        val session = d.sessions().single()
        assertTrue(d.courses().isNotEmpty())
        d.profile(); d.programs(); d.schedule()
        val activities = d.activities(session.startDate, session.endDate)
        assertTrue(activities.isNotEmpty())
        d.courses().forEach { d.summary(it.acronym) }
        d.horaire("LOG")
        d.folders().forEach { f -> d.messages(f.fullName).forEach { d.body(it.uid) } }
        assertTrue(d.classmates().startsWith("["))
    }
}
