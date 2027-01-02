package app.etsprivate.mail

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.io.path.createTempDirectory

class UnsentDraftsTest {
    private val directory = createTempDirectory("drafts").toString()
    private val file = OutgoingAttachment("plan.pdf", "application/pdf", byteArrayOf(1, 2, 3))
    private fun draft(id: String, body: String, files: List<OutgoingAttachment> = listOf(file)) = UnsentDraft(
        id = id, email = "a@b.c", to = listOf("x@y.z"), cc = emptyList(), bcc = emptyList(),
        subject = "Été", body = body, html = null, files = files, replacesFolder = "Drafts", replacesUid = 7,
    )

    @Test
    fun `a message comes back as last written, files and all`() {
        UnsentDrafts.write(directory, draft("one", "first"))
        UnsentDrafts.write(directory, draft("one", "second"))
        val back = UnsentDrafts.read(directory, "one")!!
        assertEquals("second", back.body)
        assertEquals("Été", back.subject)
        assertNull(back.html)
        assertEquals(7L, back.replacesUid)
        assertEquals("plan.pdf", back.files.single().filename)
        assertArrayEquals(file.bytes, back.files.single().bytes)

        assertEquals(draft("one", "second").messageId(), back.messageId())
        assertNotEquals(draft("one", "first").messageId(), back.messageId())
    }

    @Test
    fun `a settled message is not brought back by a late write`() {
        UnsentDrafts.write(directory, draft("two", "sent"))
        UnsentDrafts.finish(directory, "two")
        UnsentDrafts.write(directory, draft("two", "sent"))
        assertNull(UnsentDrafts.read(directory, "two"))
    }
}
