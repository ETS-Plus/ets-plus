package app.etsprivate.mail.proto

import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ImapMailboxTest {
    private val hangUp = "hang up"

    private fun serve(script: (String) -> String?): Pair<Int, MutableList<String>> {
        val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        val seen = mutableListOf<String>()
        thread(isDaemon = true) {
            while (true) server.accept().use { s ->
                val input = s.getInputStream().bufferedReader(Charsets.ISO_8859_1)
                val out = s.getOutputStream()
                out.write("* OK ready\r\n".toByteArray())
                while (true) {
                    val line = input.readLine() ?: break
                    seen += line
                    val tag = line.substringBefore(' ')
                    val answer = script(line.substringAfter(' ')) ?: ""
                    if (answer == hangUp) break
                    out.write(answer.replace("TAG", tag).toByteArray(Charsets.ISO_8859_1))
                    out.flush()
                    if (line.contains("LOGOUT")) break
                }
            }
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

    private val structure = "((\"text\" \"plain\" (\"charset\" \"iso-8859-1\") NIL NIL \"quoted-printable\" 9 1 NIL NIL NIL)" +
        "((\"text\" \"html\" (\"charset\" \"utf-8\") NIL NIL \"base64\" 24 1 NIL NIL NIL)" +
        "(\"image\" \"png\" (\"name\" \"logo.png\") \"<logo@x>\" NIL \"base64\" 4 NIL (\"inline\" NIL) NIL) \"related\" (\"boundary\" \"r\") NIL NIL)" +
        "(\"APPLICATION\" \"PDF\" (\"name\" \"r.pdf\") NIL NIL \"base64\" 78 NIL (\"attachment\" (\"filename*\" \"UTF-8''r%C3%A9sum%C3%A9.pdf\")) NIL)" +
        " \"mixed\" (\"boundary\" \"m\") NIL NIL)"
    private val headers = "From: =?UTF-8?Q?Andr=C3=A9?= <andre@x.ca>\r\nTo: me@x.ca,\r\n \"Doe, Jo\" <jo@x.ca>\r\nMessage-ID: <1@x>\r\n\r\n"

    private fun described(cmd: String): String? = when {
        cmd.startsWith("AUTHENTICATE") || cmd.startsWith("LOGOUT") -> "TAG OK done\r\n"
        cmd.startsWith("EXAMINE") -> "* 1 EXISTS\r\nTAG OK done\r\n"
        cmd == "UID FETCH 7 (UID BODYSTRUCTURE BODY.PEEK[HEADER])" ->
            "* 1 FETCH (UID 7 BODYSTRUCTURE $structure BODY[HEADER] {${headers.length}}\r\n$headers)\r\nTAG OK done\r\n"
        else -> null
    }

    @Test
    fun a_message_opens_without_downloading_its_files() {
        val (port, seen) = serve { cmd ->
            described(cmd) ?: if (cmd == "UID FETCH 7 (UID BODY.PEEK[1] BODY.PEEK[2.1] BODY.PEEK[2.2])") {
                "* 1 FETCH (UID 7 BODY[1] {9}\r\ncaf=E9 ok BODY[2.1] {24}\r\nPHA+Y2Fmw6kgb2s8L3A+\r\n\r\n BODY[2.2] \"AQID\")\r\nTAG OK done\r\n"
            } else {
                "TAG BAD unexpected\r\n"
            }
        }
        val body = ImapMailbox("127.0.0.1", port, tls = false).fetchBody("me@x", "tok", "INBOX", 7)!!
        assertEquals("café ok", body.text)
        assertEquals("<p>café ok</p>", body.html)
        assertEquals("André", body.from?.name)
        assertEquals(listOf("me@x.ca", "jo@x.ca"), body.to.map { it.address })
        assertEquals("<1@x>", body.messageId)
        assertEquals("AQID", body.inlineImages.getValue("logo@x").base64)
        val file = body.attachments.single()
        assertEquals("résumé.pdf", file.filename)
        assertEquals("application/pdf", file.mimeType)
        assertEquals("2", file.path)
        assertEquals(57L, file.sizeBytes)
        assertTrue(seen.none { it.contains("PEEK[3]") }, seen.toString())
    }

    @Test
    fun one_file_the_server_refuses_leaves_the_others() {
        val (port, _) = serve { cmd ->
            described(cmd) ?: when (cmd) {
                "UID FETCH 7 (UID BODY.PEEK[3])" -> "* 1 FETCH (UID 7 BODY[3] {6}\r\nAQID\r\n)\r\nTAG OK done\r\n"
                else -> "TAG NO can't\r\n"
            }
        }
        val got = ImapMailbox("127.0.0.1", port, tls = false).downloadAttachments("me@x", "tok", "INBOX", 7, listOf("1.1", "2"))!!
        assertEquals(setOf("2"), got.keys)
        assertEquals("résumé.pdf", got.getValue("2").first)
        assertEquals(listOf<Byte>(1, 2, 3), got.getValue("2").second.toList())
    }

    @Test
    fun an_accented_search_is_asked_in_ascii_when_the_server_wants_that() {
        val (port, seen) = serve { cmd ->
            when {
                cmd.startsWith("UID SEARCH CHARSET UTF-8") -> "TAG NO [BADCHARSET (US-ASCII)] no\r\n"
                cmd.startsWith("UID SEARCH") -> "* SEARCH\r\nTAG OK done\r\n"
                else -> described(cmd)
            }
        }
        val box = ImapMailbox("127.0.0.1", port, tls = false)
        assertEquals(emptyList(), box.search("me@x", "tok", "INBOX", "évaluation", 10, inText = false))
        assertTrue(seen.any { it.endsWith("UID SEARCH OR SUBJECT \"valuation\" FROM \"valuation\"") }, seen.toString())
    }

    @Test
    fun a_connection_dropped_while_kept_is_opened_again_but_not_one_lost_halfway() {
        var drop = ""
        val (port, seen) = serve { cmd ->
            when {
                drop.isNotEmpty() && cmd.startsWith(drop) -> { drop = ""; hangUp }
                cmd.startsWith("UID STORE") || cmd.startsWith("SELECT") -> "TAG OK done\r\n"
                else -> described(cmd)
            }
        }
        val box = ImapMailbox("127.0.0.1", port, tls = false)
        box.setStarred("me@x", "tok", "INBOX", listOf(1), true)
        drop = "SELECT"
        box.setStarred("me@x", "tok", "INBOX", listOf(2), true)
        assertEquals(2, seen.count { it.contains("AUTHENTICATE") })
        assertEquals(2, seen.count { it.contains("UID STORE") })
        drop = "UID STORE"
        assertFailsWith<MailIoException> { box.setStarred("me@x", "tok", "INBOX", listOf(3), true) }
        assertEquals(3, seen.count { it.contains("UID STORE") })
    }

    @Test
    fun a_refused_sign_in_is_told_apart() {
        val (port, _) = serve { cmd -> if (cmd.startsWith("AUTHENTICATE")) "TAG NO AUTHENTICATE failed.\r\n" else described(cmd) }
        val refused = assertFailsWith<ImapException> { ImapMailbox("127.0.0.1", port, tls = false).listFolders("me@x", "old") }
        assertTrue(refused.auth)
    }
}
