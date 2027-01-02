package app.etsprivate.ets

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails

class CampusTest {
    @Test fun clubContactIsReadOffItsPage() {
        val box = { title: String, text: String -> """<div class="o-boxed-info__item"> <div class="o-boxed-info__title"> $title </div> <div class="o-boxed-info__text"> $text </div> </div>""" }
        val html = """<div class="o-boxed-info">""" + box("Local", "D-2020") +
            box("Courriel", """<a href="mailto:applets@etsmtl.ca"> applets@etsmtl.ca </a>""") +
            box("Site Web", """<a href="https://clubapplets.ca/" target="_blank"> clubapplets.ca<span class="sr-only"> – Site Web</span></a>""") +
            box("Réseaux sociaux", """<a href="https://www.instagram.com/clubapplets/"> <use xlink:href="/assets/sprite.svg#instagram"></use></a>""") +
            """</div><div class="o-text"><a href="https://elsewhere.ca/">x</a></div>"""
        assertEquals(ClubContact("D-2020", "applets@etsmtl.ca", listOf("https://clubapplets.ca/", "https://www.instagram.com/clubapplets/")), clubContact(html))
        assertEquals(ClubContact("", "", emptyList()), clubContact("<html></html>"))
        assertEquals("Instagram", linkName("https://www.instagram.com/clubapplets/"))
        assertEquals("clubapplets.ca", linkName("https://clubapplets.ca/"))
    }

    @Test fun anAnswerWithoutClubsIsNoAnswer() { assertFails { clubsFromJson("""{"results":[]}""") } }

    @Test fun libraryHours() {
        val day = { date: String, times: String -> """{"date":"$date","times":$times}""" }
        val json = """{"locations":[{"weeks":[{"Sunday":${day("2027-01-03", """{"status":"closed"}""")},
            "Tuesday":${day("2027-01-05", """{"status":"open","hours":[{"from":"8:30am","to":"10pm"}]}""")}}]}]}"""
        assertEquals(listOf(LibraryDay("2027-01-03", null), LibraryDay("2027-01-05", 510 to 1320)), libraryDays(json))
        assertEquals(listOf(0, 720), listOf("12am", "12:00pm").map { clockMinutes(it) })
    }

    @Test fun roomsRunTheirFreeQuartersTogether() {
        val page = "title: \"Salle\\u0020A\\u002D0218\\u0020\\u002802\\u0029 (max 6)\",\n    url: \"/space/12264\","
        fun slot(from: String, to: String, taken: Boolean = false) =
            """{"start":"2027-01-07 $from:00","end":"2027-01-07 $to:00","itemId":12264${if (taken) ""","className":"s-lc-eq-r-unavailable"""" else ""}}"""
        val grid = """{"slots":[${slot("08:30", "08:45")},${slot("08:45", "09:00")},${slot("09:00", "09:15", true)},${slot("09:15", "09:30")}]}"""
        assertEquals(listOf(StudyRoom("A-0218", listOf(510 to 540, 555 to 570))), studyRooms(page, grid))
    }
}
