package app.etsprivate.mail

import kotlin.test.Test
import kotlin.test.assertEquals

class MailSearchTest {
    private val day = 86_400_000L
    private val now = 100 * day

    private fun mail(uid: Long, subject: String, from: String, daysAgo: Int, address: String = "$from@x.ca", read: Boolean = true) =
        MailMessage(uid, subject, from, now - daysAgo * day, read, hasAttachment = false, fromAddress = address)

    private val loaded = listOf(
        mail(1, "Exam room", "Alice", 1, read = false),
        mail(2, "Lunch", "Exam office", 2),
        mail(3, "Notes", "Bob", 20),
    )

    private fun MailSearch.uids() = shown(loaded, now).map { it.uid }

    @Test
    fun wordsLookInSubjectAndSenderAndAddWhatTheServerFound() {
        val search = MailSearch()
        search.type("exam ")
        search.results = listOf(mail(9, "Old thing", "Zoe", 90), loaded[0])
        assertEquals(listOf(1L, 2L, 9L), search.uids())
        search.results = listOf(mail(9, "Final exam", "Zoe", 90))
        search.relevant = true
        assertEquals(listOf(1L, 9L, 2L), search.uids())
    }

    @Test
    fun filtersAddUpAndLeaveWithTheSearch() {
        val search = MailSearch()
        search.type("")
        search.days = 7
        assertEquals(listOf(1L, 2L), search.uids())
        search.unread = true
        assertEquals(listOf(1L), search.uids())
        search.from = "" to "ALICE@x.ca"
        assertEquals(listOf(1L), search.uids())
        search.from = "Bob" to ""
        assertEquals(emptyList(), search.uids())
        search.type(null)
        assertEquals(listOf(1L, 2L, 3L), search.uids())
    }
}
