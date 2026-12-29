package app.etsprivate.mail

import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.TreeMap
import kotlin.concurrent.thread

class FakeMailServer {
    class Kept(val id: String, val from: String, val subject: String, val text: String, val day: Int, val flags: MutableSet<String> = mutableSetOf())
    class Box(val attributes: String) {
        val messages = TreeMap<Long, Kept>()
        private var last = 0L
        fun add(message: Kept): Long = (++last).also { messages[it] = message }
    }

    val inbox = Box("")
    val trash = Box("\\Trash")
    val archive = Box("\\Archive")
    val courses = Box("")
    private val folders = linkedMapOf("INBOX" to inbox, "Deleted Items" to trash, "Archive" to archive, "LOG100" to courses)

    private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    val port get() = socket.localPort

    init {
        thread(isDaemon = true) {
            while (true) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                thread(isDaemon = true) { client.use { runCatching { serve(it) } } }
            }
        }
    }

    fun close() = socket.close()

    private fun serve(client: Socket) {
        val input = client.getInputStream().bufferedReader(Charsets.ISO_8859_1)
        val out = client.getOutputStream()
        fun say(text: String) {
            out.write((text + "\r\n").toByteArray())
            out.flush()
        }
        var open = Box("")
        say("* OK ready")
        while (true) {
            val line = input.readLine() ?: break
            val (tag, command) = line.split(' ', limit = 2)
            val quoted = Regex("\"([^\"]*)\"").findAll(command).map { it.groupValues[1] }.toList()
            val done = synchronized(this) {
                when {
                    command.startsWith("LIST") -> folders.forEach { (name, box) -> say("* LIST (${box.attributes}) \"/\" \"$name\"") }
                    command.startsWith("SELECT") || command.startsWith("EXAMINE") -> {
                        open = folders.getValue(quoted.first())
                        say("* ${open.messages.size} EXISTS")
                    }
                    command.startsWith("STATUS") ->
                        say("* STATUS \"${quoted.first()}\" (UNSEEN ${folders.getValue(quoted.first()).messages.values.count { "\\Seen" !in it.flags }})")
                    command.startsWith("UID SEARCH") -> say("* SEARCH " + search(open, command, quoted).joinToString(" "))
                    command.startsWith("UID STORE") -> {
                        val flag = command.substringAfterLast('(').removeSuffix(")")
                        uids(open, command.split(' ')[2]).forEach { uid ->
                            open.messages.getValue(uid).flags.let { if ("+FLAGS" in command) it += flag else it -= flag }
                        }
                    }
                    command.startsWith("STORE 1:*") -> open.messages.values.forEach { it.flags += "\\Deleted" }
                    command.startsWith("UID COPY") -> {
                        val from = uids(open, command.split(' ')[2])
                        val to = from.map { uid -> folders.getValue(quoted.first()).add(open.messages.getValue(uid).run { Kept(id, this.from, subject, text, day, flags.toMutableSet()) }) }
                        return@synchronized "OK [COPYUID 1 ${from.joinToString(",")} ${to.joinToString(",")}] done"
                    }
                    command.startsWith("CLOSE") -> open.messages.values.removeAll { "\\Deleted" in it.flags }
                    command.startsWith("FETCH") -> {
                        val (first, last) = command.split(' ')[1].split(':').map { it.toInt() }
                        open.messages.entries.toList().subList(first - 1, last).forEach { (uid, m) -> say(fetched(uid, m, command)) }
                    }
                    command.startsWith("UID FETCH") ->
                        uids(open, command.split(' ')[2]).forEach { uid -> say(fetched(uid, open.messages.getValue(uid), command)) }
                }
                "OK done"
            }
            say("$tag $done")
            if (command == "LOGOUT") break
        }
    }

    private fun uids(box: Box, set: String): List<Long> = set.split(',').flatMap { piece ->
        val ends = piece.split(':').map { it.toLong() }
        (ends.first()..ends.last()).filter { it in box.messages }
    }

    private fun search(box: Box, command: String, quoted: List<String>): List<Long> {
        if (command.startsWith("UID SEARCH UID ")) return uids(box, command.substringAfterLast(' '))
        val q = quoted.first()
        return box.messages.filterValues { m ->
            m.subject.contains(q, true) || m.from.contains(q, true) || ("BODY" in command && m.text.contains(q, true))
        }.keys.toList()
    }

    private fun fetched(uid: Long, m: Kept, command: String): String {
        fun literal(text: String) = "{${text.toByteArray().size}}\r\n$text"
        val asked = command.substringAfter('(').let { "($it" }
        val said = mutableListOf("UID $uid")
        if ("FLAGS" in asked) said += "FLAGS (${m.flags.joinToString(" ")})"
        if ("BODYSTRUCTURE" in asked) said += "BODYSTRUCTURE (\"text\" \"plain\" (\"charset\" \"utf-8\") NIL NIL \"8bit\" ${m.text.length} 1 NIL NIL NIL)"
        if ("HEADER" in asked) {
            val headers = "From: ${m.from}\r\nSubject: ${m.subject}\r\nDate: ${m.day} Oct 2026 12:00:00 +0000\r\nMessage-ID: ${m.id}\r\n\r\n"
            said += "BODY[HEADER] " + literal(headers)
        }
        if ("BODY.PEEK[TEXT]" in asked) said += "BODY[TEXT] " + literal(m.text)
        return "* 1 FETCH (${said.joinToString(" ")})"
    }
}
