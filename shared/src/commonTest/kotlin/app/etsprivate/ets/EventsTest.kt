package app.etsprivate.ets

import kotlin.test.Test
import kotlin.test.assertEquals

class EventsTest {
    private fun days(start: String, end: String) =
        onDays(CampusEvent("1", "x", start, end, "", "")).map { (day, mark) -> Triple(day, mark.time, mark.end) }

    @Test fun anEventTakesItsHours() =
        assertEquals(listOf(Triple("2027-01-22", "12:15", "12:45")), days("2027-01-22T12:15", "2027-01-22T12:45"))

    @Test fun aLongOneTakesTheDay() =
        assertEquals(listOf(Triple("2027-01-05", null, null)), days("2027-01-05T06:30", "2027-01-05T22:45"))

    @Test fun aPartyStaysOnItsEvening() =
        assertEquals(listOf(Triple("2026-11-27", "21:00", "24:00")), days("2026-11-27T21:00", "2026-11-28T02:00"))

    @Test fun aWeekendIsOnEachOfItsDays() =
        assertEquals(listOf("2027-01-22", "2027-01-23", "2027-01-24"), days("2027-01-22T17:00", "2027-01-24T17:00").map { it.first })

    @Test fun anEndBeforeTheStartIsNoEnd() =
        assertEquals(listOf(Triple("2027-02-09", "12:00", null)), days("2027-02-09T12:00", "2026-11-11T12:30"))

    @Test fun anEventWithoutAnHourIsTheDays() {
        val json = { time: String -> """{"eventsData":[{"id":1,"title":"x","startDate":"2027-01-20","startTime":$time,"endDate":"2027-01-20","endTime":$time}]}""" }
        listOf("null", "\"\"").forEach {
            assertEquals(listOf("2027-01-20" to null), onDays(schoolEvents(json(it)).single()).map { (day, mark) -> day to mark.time })
        }
    }

    @Test fun placesComeFromTheCalendarFile() {
        val ical = "BEGIN:VCALENDAR\r\nBEGIN:VEVENT\r\nDTSTART:20270122T171500Z\r\nLOCATION:ÉTS\\, Pavillon A\\, Local \r\n A-1804\r\nSUMMARY:2780159-Une étude\r\nEND:VEVENT\r\n"
        assertEquals(mapOf("2780159 2027-01-22T12:15" to "ÉTS, Pavillon A, Local A-1804"), eventPlaces(ical))
    }

    @Test fun schoolAndAssociationAnswers() {
        val school = """{"eventsData":[{"id":12,"title":"Hockey","startDate":"2027-01-09","startTime":"19:00","endDate":"2027-01-09","endTime":"21:00","url":"u"}]}"""
        assertEquals(listOf(CampusEvent("12", "Hockey", "2027-01-09T19:00", "2027-01-09T21:00", "", "u")), schoolEvents(school))
        val page = """<script type="application/json" id="wix-warmup-data">{"platform":{},"appsWarmupData":{"a":{"widget":{"events":{"events":[
            {"title":"Ski","slug":"ski","location":{"name":"Mont Sutton"},"scheduling":{"config":{"startDate":"2027-01-22T22:00:00.000Z","endDate":"2027-01-24T22:00:00.000Z"}}}]}}}}}</script>"""
        assertEquals(
            listOf(CampusEvent("", "Ski", "2027-01-22T17:00", "2027-01-24T17:00", "Mont Sutton", "https://www.aeets.com/event-details/ski")),
            associationEvents(page),
        )
    }

    @Test fun eachEventOnceWithItsTopics() {
        fun event(title: String) = CampusEvent("1", title, "2027-01-02T09:00", "2027-01-02T10:00", "", "")
        val found = mapOf(
            EventTopic.JOBS to listOf(event("Stage"), event("Visite")), EventTopic.STUDY to listOf(event("Stage")),
            EventTopic.ASSOCIATION to listOf(event("Ski")),
        )
        assertEquals(
            listOf("Stage" to setOf(EventTopic.JOBS, EventTopic.STUDY), "Kiosque" to setOf(EventTopic.OTHER), "Ski" to setOf(EventTopic.ASSOCIATION)),
            withTopics(listOf(event("Stage"), event("Stage"), event("Kiosque")), found).map { (event, topics) -> event.title to topics },
        )
    }

    @Test fun anEventOfSeveralDaysIsListedOnceFromToday() {
        val long = CampusEvent("1", "Festival", "2027-01-02T09:00", "2027-01-05T17:00", "", "")
        val gone = CampusEvent("2", "Passé", "2027-01-02T12:00", "2027-01-02T13:00", "", "")
        val byDay = listOf(long, gone).flatMap(::onDays).groupBy({ it.first }, { it.second })
        assertEquals(listOf("2027-01-03" to listOf("Festival")), comingEvents(byDay, "2027-01-03").map { (day, list) -> day to list.map { it.title } })
    }
}
