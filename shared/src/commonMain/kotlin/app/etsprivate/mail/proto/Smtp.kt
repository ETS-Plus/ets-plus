package app.etsprivate.mail.proto

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

class SmtpClient(private val host: String = "smtp.office365.com", private val port: Int = 587) {
    class SmtpException(val code: Int, message: String) : Exception(message) {
        val auth get() = code == 535 || code == 530
    }

    private class Session(host: String, port: Int) {
        val socket = MailSocket(host, port, tls = false)
        var reader = MailReader(socket)

        fun reply(): Pair<Int, String> {
            val text = StringBuilder()
            while (true) {
                val line = reader.readLine() ?: throw MailIoException("Connection closed")
                text.append(line.drop(4)).append('\n')
                if (line.length < 4 || line[3] != '-') return (line.take(3).toIntOrNull() ?: 0) to text.toString().trim()
            }
        }

        fun send(line: String, vararg expected: Int): String {
            socket.write((line + "\r\n").encodeToByteArray())
            val (code, text) = reply()
            if (code !in expected) throw SmtpException(code, "$code $text")
            return text
        }
    }

    @OptIn(ExperimentalEncodingApi::class)
    fun send(from: String, accessToken: String, recipients: List<String>, message: ByteArray) {
        val s = Session(host, port)
        try {
            s.reply().let { (code, text) -> if (code != 220) throw SmtpException(code, text) }
            s.send("EHLO etsplus", 250)
            s.send("STARTTLS", 220)
            s.reader.discardBuffered()
            s.socket.startTls()
            s.send("EHLO etsplus", 250)
            val sasl = "user=$from\u0001auth=Bearer $accessToken\u0001\u0001"
            s.send("AUTH XOAUTH2 " + Base64.Default.encode(sasl.encodeToByteArray()), 235)
            s.send("MAIL FROM:<$from>", 250)
            recipients.forEach { s.send("RCPT TO:<$it>", 250, 251) }
            s.send("DATA", 354)
            s.socket.write(dotStuff(message))
            s.send(".", 250)
            runCatching { s.send("QUIT", 221) }
        } finally {
            s.socket.close()
        }
    }
}

fun dotStuff(message: ByteArray): ByteArray {
    val text = app.etsprivate.platform.latin1(message).replace("\r\n", "\n").replace("\r", "\n")
    val lines = text.split('\n').let { if (it.lastOrNull() == "") it.dropLast(1) else it }
    val out = lines.joinToString("\r\n", postfix = "\r\n") { if (it.startsWith(".")) ".$it" else it }
    return latin1Bytes(out)
}
