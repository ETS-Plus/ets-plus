package app.etsprivate.mail.proto

import app.etsprivate.mail.OutgoingAttachment
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class MimeTest {
    @Test
    fun encoded_words_join_across_a_split_character() {
        assertEquals("Profil provisoire créé", decodeWords("Profil provisoire =?UTF-8?Q?cr=C3?= =?UTF-8?Q?=A9=C3=A9?="))
        assertEquals("Été", decodeWords("=?iso-8859-1?B?yXTp?="))
        assertEquals("plain", decodeWords("plain"))
    }

    @Test
    fun addresses() {
        val a = parseAddresses("\"Doe, Jane\" <jane@x.ca>, bob@y.ca, =?UTF-8?Q?Andr=C3=A9?= <a@z.ca>")
        assertEquals(listOf("jane@x.ca", "bob@y.ca", "a@z.ca"), a.map { it.address })
        assertEquals("Doe, Jane", a[0].name)
        assertEquals("André", a[2].name)
    }

    @Test
    fun dates() {
        assertEquals(1791221407000, parseMailDate("Mon, 5 Oct 2026 13:30:07 -0400 (EDT)"))
        assertEquals(parseMailDate("Mon, 5 Oct 2026 17:30:07 +0000"), parseMailDate("5 Oct 2026 13:30:07 EDT"))
    }

    @Test
    fun folder_names_in_modified_utf7() {
        assertEquals("&AMk-l&AOk-ments envoy&AOk-s", FolderNames.encode("Éléments envoyés"))
        assertEquals("Éléments envoyés", FolderNames.decode("&AMk-l&AOk-ments envoy&AOk-s"))
        assertEquals("A&-B", FolderNames.encode("A&B"))
        assertEquals("A&B", FolderNames.decode("A&-B"))
    }

    @Test
    fun compose_then_read_back() {
        val raw = composeMessage(
            "me@ens.etsmtl.ca", "Élève", listOf("a@x.ca"), listOf("b@x.ca"), listOf("c@x.ca"),
            "Résumé du cours", "Bonjour\n.ligne", "<p>Bonjour</p>",
            listOf(OutgoingAttachment("notes é.pdf", "application/pdf", byteArrayOf(1, 2, 3))),
            "<x@y>", "<x@y>", keepBcc = true, dateHeader = "Mon, 5 Oct 2026 17:30:07 +0000", messageId = "<id1@etsplus>",
        )
        val root = MimePart.parse(raw)
        assertEquals("Résumé du cours", decodeWords(root.headers["Subject"]!!))
        assertEquals("Élève", parseAddresses(root.headers["From"]).single().name)
        assertEquals("c@x.ca", parseAddresses(root.headers["Bcc"]).single().address)
        assertTrue(root.contentType.isA("multipart/mixed"))
        val alt = root.resolve("0")!!
        assertEquals("Bonjour\n.ligne", alt.resolve("0")!!.text())
        assertEquals("<p>Bonjour</p>", alt.resolve("1")!!.text())
        val file = root.resolve("1")!!
        assertEquals("notes é.pdf", file.filename)
        assertEquals(listOf<Byte>(1, 2, 3), file.decoded().toList())
    }

    @Test
    fun quoted_printable_body_and_rfc2231_filename() {
        val raw = ("Content-Type: multipart/mixed; boundary=\"b\"\r\n\r\n" +
            "--b\r\nContent-Type: text/plain; charset=iso-8859-1\r\nContent-Transfer-Encoding: quoted-printable\r\n\r\n" +
            "caf=E9 soft=\r\nbreak\r\n" +
            "--b\r\nContent-Type: application/octet-stream\r\nContent-Disposition: attachment; filename*=UTF-8''r%C3%A9sum%C3%A9.txt\r\n\r\nx\r\n" +
            "--b--\r\n").encodeToByteArray()
        val root = MimePart.parse(raw)
        assertEquals("café softbreak", root.resolve("0")!!.text())
        assertEquals("résumé.txt", root.resolve("1")!!.filename)
    }

    @Test
    fun dot_stuffing() {
        assertEquals(".\r\n", "x".let { dotStuff(".".encodeToByteArray()).decodeToString().takeLast(3) })
        assertEquals("a\r\n..b\r\n", dotStuff("a\n.b\n".encodeToByteArray()).decodeToString())
    }

    @Test
    fun imap_tokens_with_literal_and_section_atoms() {
        val line = ImapLine(
            "* 3 FETCH (UID 42 FLAGS (\\Seen \\Flagged) BODY[HEADER.FIELDS (FROM SUBJECT)] \u00000\u0001 BODYSTRUCTURE ((\"text\" \"plain\" (\"charset\" \"utf-8\") NIL NIL \"quoted-printable\" 10 1 NIL NIL NIL)(\"application\" \"pdf\" (\"name\" \"a.pdf\") NIL NIL \"base64\" 100 NIL (\"attachment\" (\"filename\" \"a.pdf\")) NIL) \"mixed\" (\"boundary\" \"x\") NIL NIL))",
            listOf("Subject: hi\r\n\r\n".encodeToByteArray()),
        )
        val item = fetchItems(listOf(line)).single()
        assertEquals(3, item.number)
        assertEquals(42L, item.uid)
        assertEquals(listOf("\\Seen", "\\Flagged"), item.flags)
        assertEquals("Subject: hi\r\n\r\n", item.body("BODY[HEADER")!!.decodeToString())
        val s = assertNotNull(StructurePart.parse(item.items["BODYSTRUCTURE"]))
        assertEquals("multipart/mixed", s.type)
        assertEquals("1", s.children[0].section)
        assertEquals("quoted-printable", s.children[0].encoding)
        assertEquals("a.pdf", s.children[1].filename)
        assertEquals("attachment", s.children[1].disposition)
        assertEquals(listOf(5L, 6L, 7L, 9L), expandSet("5:7,9"))
    }

    @Test
    fun long_headers_are_folded_and_come_back_whole() {
        val subject = "Évaluation de mi-session reportée à la semaine prochaine 📚 à cause de la tempête de neige".repeat(3)
        val people = List(60) { "student.number$it@ens.etsmtl.ca" }
        val raw = composeMessage(
            "me@x.ca", null, people, emptyList(), listOf("hidden@x.ca"), subject, "a", null,
            emptyList(), "<a@x>\r\nBcc: thief@x.ca", null, keepBcc = false, dateHeader = "x", messageId = "<id@x>",
        )
        val head = raw.decodeToString().substringBefore("\r\n\r\n")
        assertTrue(head.lines().all { it.length < 90 })
        val root = MimePart.parse(raw)
        assertEquals(subject, decodeWords(root.headers["Subject"]!!))
        assertEquals(people, parseAddresses(root.headers["To"]).map { it.address })
        assertEquals(null, root.headers["Bcc"])
    }

    @Test
    fun previews_read_french_html() {
        val html = "<style>p{}</style><p>D&eacute;partement&nbsp;: l&rsquo;&Eacute;TS &#233;&amp;</p><p>Suite</p>"
        assertEquals("Département : l’ÉTS é& Suite", previewText(html.encodeToByteArray(), null, "utf-8", html = true))
    }
}
