package app.etsprivate.mail.proto

import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ImapMailboxTest {
    private fun serve(script: (String) -> String?): Pair<Int, MutableList<String>> {
        val server = ServerSocket(0, 50, java.net.InetAddress.getByName("127.0.0.1"))
        val seen = mutableListOf<String>()
        thread(isDaemon = true) {
            server.accept().use { s ->
                val input = s.getInputStream().bufferedReader(Charsets.ISO_8859_1)
                val out = s.getOutputStream()
                out.write("* OK ready\r\n".toByteArray())
                while (true) {
                    val line = input.readLine() ?: break
                    seen += line
                    val tag = line.substringBefore(' ')
                    val answer = script(line.substringAfter(' ')) ?: ""
                    out.write(answer.replace("TAG", tag).toByteArray(Charsets.ISO_8859_1))
                    out.flush()
                    if (line.contains("LOGOUT")) break
                }
            }
            server.close()
        }
        return server.localPort to seen
    }

    @Test
    fun fetch_folder_reads_headers_flags_and_previews() {
        val header = "From: =?UTF-8?Q?Andr=C3=A9?= <andre@etsmtl.ca>\r\nSubject: Note publi=?UTF-8?Q?=C3=A9e?=\r\nDate: Mon, 5 Oct 2026 13:30:07 -0400\r\n\r\n"
        val preview = "Bonjour,\r\nvotre note est en ligne.\r\n"
        val (port, seen) = serve { cmd ->
            when {
                cmd.startsWith("AUTHENTICATE") -> "TAG OK done\r\n"
                cmd.startsWith("EXAMINE") -> "* 2 EXISTS\r\nTAG OK [READ-ONLY] done\r\n"
                cmd.startsWith("FETCH 1:2") ->
                    "* 2 FETCH (UID 77 FLAGS (\\Seen) INTERNALDATE \"05-Oct-2026 13:30:07 -0400\" BODYSTRUCTURE (\"text\" \"plain\" (\"charset\" \"utf-8\") NIL NIL \"7bit\" 40 2 NIL NIL NIL) BODY[HEADER.FIELDS (FROM SUBJECT DATE)] {${header.length}}\r\n$header)\r\nTAG OK done\r\n"
                cmd.startsWith("UID FETCH 77 (UID BODY.PEEK[TEXT]<0.3000>)") ->
                    "* 2 FETCH (UID 77 BODY[TEXT]<0> {${preview.length}}\r\n$preview)\r\nTAG OK done\r\n"
                cmd.startsWith("LOGOUT") -> "* BYE\r\nTAG OK bye\r\n"
                else -> "TAG BAD unexpected\r\n"
            }
        }
        val list = ImapMailbox("127.0.0.1", port, tls = false).fetchFolder("me@x", "tok", "INBOX", 25, true)
        val m = list.single()
        assertEquals(77L, m.uid)
        assertEquals("André", m.from)
        assertEquals("andre@etsmtl.ca", m.fromAddress)
        assertEquals("Note publiée", m.subject)
        assertTrue(m.isRead)
        assertEquals("Bonjour, votre note est en ligne.", m.preview)
        assertEquals(1791221407000, m.date)
        assertTrue(seen.any { it.contains("EXAMINE \"INBOX\"") })
    }

    @Test
    fun delete_moves_to_trash_and_answers_the_new_uids() {
        val (port, seen) = serve { cmd ->
            when {
                cmd.startsWith("AUTHENTICATE") -> "TAG OK done\r\n"
                cmd.startsWith("LIST") ->
                    "* LIST (\\HasNoChildren) \"/\" \"INBOX\"\r\n* LIST (\\HasNoChildren \\Trash) \"/\" \"&AMk-l&AOk-ments supprim&AOk-s\"\r\nTAG OK done\r\n"
                cmd.startsWith("SELECT") -> "* 5 EXISTS\r\nTAG OK [READ-WRITE] done\r\n"
                cmd.startsWith("UID SEARCH UID 10,11") -> "* SEARCH 10 11\r\nTAG OK done\r\n"
                cmd.startsWith("UID STORE") -> "TAG OK done\r\n"
                cmd.startsWith("UID FETCH 10,11 (UID BODY.PEEK[HEADER.FIELDS (MESSAGE-ID)])") -> "TAG OK done\r\n"
                cmd.startsWith("UID COPY 10,11") -> "TAG OK [COPYUID 9 10:11 300:301] done\r\n"
                cmd.startsWith("CLOSE") -> "TAG OK done\r\n"
                cmd.startsWith("LOGOUT") -> "* BYE\r\nTAG OK bye\r\n"
                else -> "TAG BAD unexpected\r\n"
            }
        }
        val moved = ImapMailbox("127.0.0.1", port, tls = false).deleteMessages("me@x", "tok", "INBOX", listOf(10, 11))
        assertEquals(mapOf(10L to 300L, 11L to 301L), moved)
        assertTrue(seen.any { it.endsWith("UID COPY 10,11 \"&AMk-l&AOk-ments supprim&AOk-s\"") }, seen.toString())
        assertTrue(seen.any { it.contains("+FLAGS.SILENT (\\Seen)") })
        assertTrue(seen.any { it.contains("+FLAGS.SILENT (\\Deleted)") })
    }
}
