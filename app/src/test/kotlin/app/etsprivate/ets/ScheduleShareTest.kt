package app.etsprivate.ets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScheduleShareTest {
    private fun c(acronym: String, day: Int, start: String, end: String, group: String = "01", kind: String = "Cours") =

        SharedClass(acronym, group, kind, "2026-10-%02d".format(4 + day), start, end)

    @Test fun aScheduleSurvivesTheTrip() {
        val schedule = SharedSchedule("Camille", "camille@ens.etsmtl.ca", "A2026", 1_000L, listOf(c("LOG121", 1, "13:30", "17:00")))
        assertEquals(schedule, sharedScheduleFromJson(schedule.toJson()))
    }

    @Test fun anythingElseIsNotASchedule() {
        assertNull(sharedScheduleFromJson("{\"format\":1,\"classes\":[]}"))
        assertNull(sharedScheduleFromJson("not json"))
    }
}

class TermShareTest {
    @Test fun signetsSessionsBecomeDatedClasses() {
        val occurrences = listOf(
            SignetsActivityOccurrence("LOG121-03", "Conception", "Cours", "A-1234", "2026-10-05T13:30:00", "2026-10-05T17:00:00"),
            SignetsActivityOccurrence("LOG121-03", "Conception", "Laboratoire", "A-1234", "2026-10-07T08:30:00", "2026-10-07T10:30:00"),
        )
        val classes = sharedClassesOf(occurrences)
        assertEquals(SharedClass("LOG121", "03", "Cours", "2026-10-05", "13:30", "17:00", "A-1234", "Conception"), classes.first())
        assertEquals(1, classes.first().weekday)
        assertEquals(listOf(1, 3), typicalWeek(classes).keys.toList())
    }

    @Test fun theSameWeekdayOnDifferentWeeksIsOneLineOfTheTypicalWeek() {
        val term = listOf(
            SharedClass("LOG121", "03", "Cours", "2026-10-05", "13:30", "17:00"),
            SharedClass("LOG121", "03", "Cours", "2026-10-12", "13:30", "17:00"),
        )
        assertEquals(1, typicalWeek(term).getValue(1).size)
    }
}
