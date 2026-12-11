package app.etsprivate.mail.proto

import app.etsprivate.mail.MailAttachment
import app.etsprivate.mail.MailBody
import app.etsprivate.mail.MailFolderInfo
import app.etsprivate.mail.MailFolderRole
import app.etsprivate.mail.MailInlineImage
import app.etsprivate.mail.MailMessage
import app.etsprivate.mail.fileType
import app.etsprivate.platform.decodeCharset
import app.etsprivate.xml.decodeEntities
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

class ImapMailbox(
    private val host: String = "outlook.office365.com",
    private val port: Int = 993,
    private val tls: Boolean = true,
) {
    class Found(val from: String, val uid: Long, val text: String)

    private val roleAttributes = mapOf(
        "\\inbox" to MailFolderRole.INBOX, "\\sent" to MailFolderRole.SENT, "\\drafts" to MailFolderRole.DRAFTS,
        "\\trash" to MailFolderRole.TRASH, "\\junk" to MailFolderRole.JUNK, "\\archive" to MailFolderRole.ARCHIVE,
    )
    private val roleNames = mapOf(
        "inbox" to MailFolderRole.INBOX, "sent items" to MailFolderRole.SENT, "sent" to MailFolderRole.SENT,
        "drafts" to MailFolderRole.DRAFTS, "deleted items" to MailFolderRole.TRASH, "trash" to MailFolderRole.TRASH,
        "junk email" to MailFolderRole.JUNK, "junk" to MailFolderRole.JUNK, "spam" to MailFolderRole.JUNK,
        "archive" to MailFolderRole.ARCHIVE,
    )

    private class Folder(val name: String, val wire: String, val attributes: List<String>, val delimiter: String?)

    private class Held(val key: String, val connection: ImapConnection, val since: Long)

    @OptIn(kotlin.concurrent.atomics.ExperimentalAtomicApi::class)
    private val idle = kotlin.concurrent.atomics.AtomicReference<Held?>(null)

    private fun open(email: String, accessToken: String): ImapConnection {
        val connection = try {
            ImapConnection(host, port, tls)
        } catch (e: MailIoException) {
            app.etsprivate.platform.debugLog("Imap", "connect failed, retrying: ${e.message}")
            ImapConnection(host, port, tls)
        }
        try {
            connection.authenticate(email, accessToken)
        } catch (e: Exception) {
            connection.close()
            throw e
        }
        return connection
    }

    @OptIn(kotlin.concurrent.atomics.ExperimentalAtomicApi::class)
    private fun <T> session(email: String, accessToken: String, block: (ImapConnection) -> T): T {
        val key = "$email\n$accessToken"
        val now = app.etsprivate.time.nowMillis()
        val held = idle.exchange(null)
        val reused = held?.takeIf { it.key == key && now - it.since < 60_000 }
        if (held != null && reused == null) held.connection.close()
        var connection = reused?.connection ?: open(email, accessToken)
        val result = try {
            block(connection)
        } catch (e: MailIoException) {
            connection.close()
            if (reused == null) throw e
            connection = open(email, accessToken)
            try {
                block(connection)
            } catch (again: Exception) {
                connection.close()
                throw again
            }
        } catch (e: Exception) {
            connection.close()
            throw e
        }
        val previous = idle.exchange(Held(key, connection, app.etsprivate.time.nowMillis()))
        previous?.connection?.close()
        return result
    }

    private fun folders(c: ImapConnection): List<Folder> = c.ok("LIST \"\" \"*\"").mapNotNull { line ->
        val v = line.values()
        if (v.size < 5 || !v[1].str.equals("LIST", ignoreCase = true)) return@mapNotNull null
        val wire = v[4].str ?: return@mapNotNull null
        Folder(FolderNames.decode(wire), wire, v[2].list.mapNotNull { it.str?.lowercase() }, v[3].str)
    }

    private fun role(folder: Folder): MailFolderRole {
        roleAttributes.entries.firstOrNull { it.key in folder.attributes }?.let { return it.value }
        val leaf = folder.delimiter?.let { folder.name.substringAfterLast(it) } ?: folder.name
        return roleNames[leaf.lowercase()] ?: MailFolderRole.OTHER
    }

    private fun byRole(c: ImapConnection, role: MailFolderRole) = folders(c).firstOrNull { role(it) == role }

    private fun wire(name: String) = imapString(FolderNames.encode(name))

    private fun open(c: ImapConnection, folder: String, write: Boolean): Int {
        val lines = c.ok(Raw(if (write) "SELECT " else "EXAMINE "), wire(folder))
        return lines.firstNotNullOfOrNull { line ->
            val v = line.values()
            if (v.size >= 3 && v[2].str.equals("EXISTS", ignoreCase = true)) v[1].str?.toIntOrNull() else null
        } ?: 0
    }

    fun folderNameForRole(email: String, accessToken: String, role: MailFolderRole): String? =
        session(email, accessToken) { byRole(it, role)?.name }

    fun listFolders(email: String, accessToken: String): List<MailFolderInfo> = session(email, accessToken) { c ->
        folders(c).filter { "\\noselect" !in it.attributes && "\\nonexistent" !in it.attributes }
            .map { MailFolderInfo(it.name, role(it)) }
    }

    private val listItems = "(UID FLAGS INTERNALDATE BODYSTRUCTURE BODY.PEEK[HEADER.FIELDS (FROM SUBJECT DATE)])"

    private fun toMessage(item: FetchItem, preview: String): MailMessage? = runCatching {
        val uid = item.uid?.takeIf { it > 0 } ?: return null
        val headers = Headers.parse(app.etsprivate.platform.latin1(item.body("BODY[HEADER") ?: ByteArray(0)).let { utf8Lenient(it) })
        val from = parseAddresses(headers["From"]).firstOrNull()
        val structure = StructurePart.parse(item.items["BODYSTRUCTURE"])
        MailMessage(
            uid = uid,
            subject = headers["Subject"]?.let { decodeWords(it) } ?: "(no subject)",
            from = from?.display ?: headers["From"].orEmpty(),
            date = parseMailDate(headers["Date"]) ?: parseMailDate(item.items["INTERNALDATE"].str) ?: 0L,
            isRead = item.flags.any { it.equals("\\Seen", ignoreCase = true) },
            hasAttachment = structure?.type == "multipart/mixed",
            fromAddress = from?.address.orEmpty(),
            isStarred = item.flags.any { it.equals("\\Flagged", ignoreCase = true) },
            preview = preview,
        )
    }.getOrNull()

    private fun utf8Lenient(latin: String): String {
        val bytes = latin1Bytes(latin)
        val text = bytes.decodeToString()
        return if ('�' in text) latin else text
    }

    private class TextPlan(val section: String, val encoding: String?, val charset: String, val html: Boolean)

    private fun textPlan(structure: StructurePart?): TextPlan? {
        structure ?: return null
        fun of(p: StructurePart) = TextPlan(p.section, p.encoding, p.params["charset"] ?: "utf-8", p.type == "text/html")
        if (!structure.isMultipart) return if (structure.type == "text/plain" || structure.type == "text/html") of(structure) else null
        var html: TextPlan? = null
        fun walk(p: StructurePart): TextPlan? {
            for (child in p.children) {
                if (child.disposition == "attachment") continue
                when {
                    child.isMultipart -> walk(child)?.let { return it }
                    child.type == "text/plain" -> return of(child)
                    child.type == "text/html" && html == null -> html = of(child)
                }
            }
            return null
        }
        return walk(structure) ?: html
    }

    private fun previews(c: ImapConnection, items: List<FetchItem>): Map<Long, String> {
        val plans = items.mapNotNull { item ->
            val uid = item.uid ?: return@mapNotNull null
            textPlan(StructurePart.parse(item.items["BODYSTRUCTURE"]))?.let { uid to it }
        }
        val out = HashMap<Long, String>()
        plans.groupBy { it.second.section }.forEach { (section, group) ->
            runCatching {
                val byUid = group.toMap()
                val answers = fetchItems(c.ok("UID FETCH ${group.joinToString(",") { it.first.toString() }} (UID BODY.PEEK[$section]<0.3000>)"))
                answers.forEach { a ->
                    val uid = a.uid ?: return@forEach
                    val plan = byUid[uid] ?: return@forEach
                    val bytes = a.body("BODY[$section]") ?: return@forEach
                    out[uid] = previewText(bytes, plan.encoding, plan.charset, plan.html)
                }
            }
        }
        return out
    }

    fun fetchFolder(email: String, accessToken: String, folderName: String, limit: Int, withPreviews: Boolean): List<MailMessage> =
        session(email, accessToken) { c ->
            val total = open(c, folderName, write = false)
            if (total == 0) return@session emptyList()
            val items = fetchItems(c.ok("FETCH ${maxOf(1, total - limit + 1)}:$total $listItems"))
            val opening = if (withPreviews) previews(c, items) else emptyMap()
            items.mapNotNull { toMessage(it, opening[it.uid].orEmpty()) }.sortedByDescending { it.date }
        }

    fun search(email: String, accessToken: String, folderName: String, query: String, limit: Int, inText: Boolean): List<MailMessage> =
        session(email, accessToken) { c ->
            open(c, folderName, write = false)
            val q = imapString(query)
            val parts = mutableListOf<ImapArg>(Raw("UID SEARCH CHARSET UTF-8 "))
            if (inText) parts += Raw("OR ")
            parts += listOf(Raw("OR SUBJECT "), q, Raw(" FROM "), q)
            if (inText) parts += listOf(Raw(" BODY "), q)
            val uids = searchUids(c.ok(*parts.toTypedArray())).takeLast(limit)
            if (uids.isEmpty()) return@session emptyList()
            val items = fetchItems(c.ok("UID FETCH ${uids.joinToString(",")} $listItems"))
            val opening = previews(c, items)
            items.mapNotNull { toMessage(it, opening[it.uid].orEmpty()) }.sortedByDescending { it.date }
        }

    private fun searchUids(lines: List<ImapLine>): List<Long> = lines.flatMap { line ->
        val v = line.values()
        if (v.size >= 2 && v[1].str.equals("SEARCH", ignoreCase = true)) v.drop(2).mapNotNull { it.str?.toLongOrNull() } else emptyList()
    }.sorted()

    fun fetchOlder(email: String, accessToken: String, folderName: String, beforeUid: Long, limit: Int): List<MailMessage> {
        if (beforeUid <= 1) return emptyList()
        return session(email, accessToken) { c ->
            open(c, folderName, write = false)
            val uids = searchUids(c.ok("UID SEARCH UID 1:${beforeUid - 1}")).filter { it < beforeUid }.takeLast(limit)
            if (uids.isEmpty()) return@session emptyList()
            fetchItems(c.ok("UID FETCH ${uids.joinToString(",")} $listItems"))
                .mapNotNull { toMessage(it, "") }.sortedByDescending { it.date }
        }
    }

    fun previewsFor(email: String, accessToken: String, folderName: String, uids: List<Long>): Map<Long, String> {
        if (uids.isEmpty()) return emptyMap()
        return session(email, accessToken) { c ->
            open(c, folderName, write = false)
            val items = fetchItems(c.ok("UID FETCH ${uids.joinToString(",")} (UID BODYSTRUCTURE)"))
            val opening = previews(c, items)
            items.mapNotNull { it.uid }.associateWith { opening[it].orEmpty() }
        }
    }

    fun emptyFolder(email: String, accessToken: String, folderName: String) = session(email, accessToken) { c ->
        if (open(c, folderName, write = true) > 0) c.ok("STORE 1:* +FLAGS.SILENT (\\Deleted)")
        c.ok("CLOSE")
        Unit
    }

    fun unreadCounts(email: String, accessToken: String, folderNames: List<String>): Map<String, Int> =
        session(email, accessToken) { c ->
            folderNames.associateWith { name ->
                runCatching {
                    c.ok(Raw("STATUS "), wire(name), Raw(" (UNSEEN)")).firstNotNullOfOrNull { line ->
                        val v = line.values()
                        val items = v.getOrNull(3).list
                        items.indices.firstOrNull { items[it].str.equals("UNSEEN", true) }?.let { items.getOrNull(it + 1).str?.toIntOrNull() }
                    } ?: 0
                }.getOrDefault(0)
            }
        }

    private fun setFlag(email: String, accessToken: String, folderName: String, uids: List<Long>, flag: String, on: Boolean) {
        if (uids.isEmpty()) return
        session(email, accessToken) { c ->
            open(c, folderName, write = true)
            c.ok("UID STORE ${uids.joinToString(",")} ${if (on) "+" else "-"}FLAGS.SILENT ($flag)")
        }
    }

    fun setStarred(email: String, accessToken: String, folderName: String, uids: List<Long>, starred: Boolean) =
        setFlag(email, accessToken, folderName, uids, "\\Flagged", starred)

    fun setReadMessages(email: String, accessToken: String, folderName: String, uids: List<Long>, read: Boolean) =
        setFlag(email, accessToken, folderName, uids, "\\Seen", read)

    private fun moveOut(c: ImapConnection, uids: List<Long>, dest: Folder?, markRead: Boolean): Map<Long, Long> {
        val present = searchUids(c.ok("UID SEARCH UID ${uids.joinToString(",")}")).filter { it in uids }
        if (present.isEmpty()) return emptyMap()
        val set = present.joinToString(",")
        val landed = HashMap<Long, Long>()
        if (dest != null) {
            if (markRead) runCatching { c.ok("UID STORE $set +FLAGS.SILENT (\\Seen)") }
            val ids = fetchItems(c.ok("UID FETCH $set (UID BODY.PEEK[HEADER.FIELDS (MESSAGE-ID)])")).mapNotNull { item ->
                val id = Headers.parse(app.etsprivate.platform.latin1(item.body("BODY[HEADER") ?: return@mapNotNull null))["Message-ID"]
                item.uid?.let { uid -> id?.let { uid to it } }
            }.toMap()
            val (_, result) = c.command(Raw("UID COPY $set "), imapString(dest.wire))
            if (!result.ok) throw ImapException(result.text)
            result.code("COPYUID")?.let { code ->
                val from = expandSet(code.getOrNull(1).orEmpty())
                val to = expandSet(code.getOrNull(2).orEmpty())
                from.zip(to).forEach { (a, b) -> landed[a] = b }
            }
            c.ok("UID STORE $set +FLAGS.SILENT (\\Deleted)")
            c.ok("CLOSE")

            val missing = present.filter { it !in landed && ids[it] != null }
            if (missing.isNotEmpty()) runCatching {
                c.ok(Raw("EXAMINE "), imapString(dest.wire))
                missing.forEach { old ->
                    val (lines, result) = c.command(Raw("UID SEARCH HEADER Message-ID "), imapString(ids.getValue(old)))
                    if (result.ok) searchUids(lines).maxOrNull()?.let { landed[old] = it }
                }
            }
            return landed
        }
        c.ok("UID STORE $set +FLAGS.SILENT (\\Deleted)")
        c.ok("CLOSE")
        return landed
    }

    fun deleteMessages(email: String, accessToken: String, folderName: String, uids: List<Long>): Map<Long, Long> =
        session(email, accessToken) { c ->
            val trash = byRole(c, MailFolderRole.TRASH)
            open(c, folderName, write = true)
            moveOut(c, uids, trash?.takeIf { it.name != folderName }, markRead = true)
        }

    fun archiveMessages(email: String, accessToken: String, folderName: String, uids: List<Long>): Map<Long, Long> =
        session(email, accessToken) { c ->
            val archive = byRole(c, MailFolderRole.ARCHIVE) ?: return@session emptyMap()
            open(c, folderName, write = true)
            moveOut(c, uids, archive, markRead = false)
        }

    fun moveMessages(email: String, accessToken: String, folderName: String, uids: List<Long>, targetFolderName: String): Map<Long, Long> =
        session(email, accessToken) { c ->
            val target = folders(c).firstOrNull { it.name == targetFolderName }
                ?: Folder(targetFolderName, FolderNames.encode(targetFolderName), emptyList(), null)
            open(c, folderName, write = true)
            moveOut(c, uids, target, markRead = false)
        }

    fun appendDraft(email: String, accessToken: String, message: ByteArray): Pair<String, Long>? = session(email, accessToken) { c ->
        val drafts = byRole(c, MailFolderRole.DRAFTS) ?: return@session null
        val (_, result) = c.command(Raw("APPEND "), imapString(drafts.wire), Raw(" (\\Draft \\Seen) "), Literal(message))
        if (!result.ok) throw ImapException(result.text)
        result.code("APPENDUID")?.getOrNull(1)?.toLongOrNull()?.let { drafts.name to it }
    }

    private fun fetchRaw(c: ImapConnection, uid: Long): ByteArray? =
        fetchItems(c.ok("UID FETCH $uid (UID BODY.PEEK[])")).firstOrNull { it.uid == uid }?.body("BODY[]")

    @OptIn(ExperimentalEncodingApi::class)
    fun fetchBody(email: String, accessToken: String, folderName: String, uid: Long): MailBody? = session(email, accessToken) { c ->
        open(c, folderName, write = false)
        val raw = fetchRaw(c, uid) ?: return@session null
        val root = MimePart.parse(raw)
        var text: String? = null
        var html: String? = null
        val attachments = mutableListOf<MailAttachment>()
        val images = mutableMapOf<String, MailInlineImage>()
        fun walk(p: MimePart) {
            runCatching {
                if (p.children.isNotEmpty()) { p.children.forEach { walk(it) }; return@runCatching }
                val cid = p.contentId
                if (cid != null && p.contentType.isA("image/*")) {
                    images[cid] = MailInlineImage(p.contentType.type, Base64.Default.encode(p.decoded()))
                    return@runCatching
                }
                val name = p.filename
                val isText = p.contentType.isA("text/plain") || p.contentType.isA("text/html")
                if (name != null && (p.disposition == "attachment" || !isText)) {
                    attachments += MailAttachment(sanitize(name), fileType(name, p.contentType.type), p.decoded().size.toLong(), p.path)
                    return@runCatching
                }
                if (html == null && p.contentType.isA("text/html")) html = p.text()
                else if (text == null && p.contentType.isA("text/plain")) text = p.text()
            }
        }
        walk(root)
        MailBody(
            text = text ?: html.orEmpty(),
            html = html,
            from = parseAddresses(root.headers["From"]).firstOrNull(),
            to = parseAddresses(root.headers["To"]),
            cc = parseAddresses(root.headers["Cc"]),
            bcc = parseAddresses(root.headers["Bcc"]),
            attachments = attachments,
            inlineImages = images,
            messageId = root.headers["Message-ID"],
        )
    }

    fun downloadAttachments(email: String, accessToken: String, folderName: String, uid: Long, paths: List<String>): Map<String, Pair<String, ByteArray>>? =
        session(email, accessToken) { c ->
            open(c, folderName, write = false)
            val root = MimePart.parse(fetchRaw(c, uid) ?: return@session null)
            paths.mapNotNull { path ->
                runCatching {
                    val part = root.resolve(path) ?: return@mapNotNull null
                    path to (sanitize(part.filename ?: "attachment") to part.decoded())
                }.getOrNull()
            }.toMap()
        }

    fun findFiles(email: String, accessToken: String, filename: String, afterUid: Long, firstLook: Int): Pair<Long, List<Found>> =
        session(email, accessToken) { c ->
            val total = open(c, "INBOX", write = false)
            if (total == 0) return@session afterUid to emptyList()
            val items = "(UID BODYSTRUCTURE BODY.PEEK[HEADER.FIELDS (FROM)])"
            val answers = fetchItems(
                if (afterUid > 0) c.ok("UID FETCH ${afterUid + 1}:* $items")
                else c.ok("FETCH ${maxOf(1, total - firstLook + 1)}:$total $items"),
            )
            var highest = afterUid
            val found = mutableListOf<Found>()
            for (a in answers) {
                val uid = a.uid ?: continue
                if (uid <= afterUid) continue
                highest = maxOf(highest, uid)
                val part = findNamed(StructurePart.parse(a.items["BODYSTRUCTURE"]), filename) ?: continue
                val from = parseAddresses(Headers.parse(app.etsprivate.platform.latin1(a.body("BODY[HEADER") ?: continue))["From"])
                    .firstOrNull()?.address?.lowercase() ?: continue
                val bytes = runCatching {
                    fetchItems(c.ok("UID FETCH $uid (UID BODY.PEEK[${part.section}])")).firstOrNull()?.body("BODY[${part.section}]")
                }.getOrNull() ?: continue
                found += Found(from, uid, decodeTransfer(bytes, part.encoding).decodeToString())
            }
            highest to found
        }

    private fun findNamed(p: StructurePart?, filename: String): StructurePart? {
        p ?: return null
        if (p.isMultipart) return p.children.firstNotNullOfOrNull { findNamed(it, filename) }
        return p.takeIf { it.filename == filename }
    }

    private fun sanitize(raw: String) =
        decodeWords(raw).replace(Regex("[\\\\/:*?\"<>|\\r\\n]"), "_").trim().ifBlank { "attachment" }
}

fun expandSet(set: String): List<Long> = set.split(',').flatMap { piece ->
    val a = piece.substringBefore(':').toLongOrNull() ?: return@flatMap emptyList()
    val b = piece.substringAfter(':', piece).toLongOrNull() ?: a
    (minOf(a, b)..maxOf(a, b)).toList()
}

fun previewText(raw: ByteArray, encoding: String?, charset: String, html: Boolean): String {
    val usable = if (encoding.equals("quoted-printable", true)) raw.copyOf((raw.size - 3).coerceAtLeast(0)) else raw
    var text = decodeCharset(decodeTransfer(usable, encoding), charset)
    if (html) text = htmlToText(text)
    return text.lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith(">") }
        .joinToString(" ")
        .replace(Regex("<?https?://\\S+>?"), " ")
        .replace(Regex("\\*\\*|__|->|\\[|\\]|\\(\\s*\\)"), " ")
        .replace(Regex("\\s+"), " ")
        .replace("￼", "")
        .trim()
        .take(200)
}

fun htmlToText(html: String): String {
    var t = html.replace(Regex("(?is)<(style|script|head|title)[^>]*>.*?(</\\1>|$)"), " ")
    t = t.replace(Regex("(?i)<br\\s*/?>|</(p|div|tr|li|h[1-6])>"), "\n")
    t = t.replace(Regex("(?s)<[^>]*>"), " ")
    t = t.replace("&nbsp;", " ").replace("&#160;", " ")
    return decodeEntities(t)
}
