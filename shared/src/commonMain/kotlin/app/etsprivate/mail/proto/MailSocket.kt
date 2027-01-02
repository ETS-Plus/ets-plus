package app.etsprivate.mail.proto

expect class MailSocket(host: String, port: Int, tls: Boolean) {
    fun startTls()
    fun write(bytes: ByteArray)

    fun read(buffer: ByteArray): Int
    fun close()
}

internal const val CONNECT_TIMEOUT = 30_000

internal const val QUIET_TIMEOUT = 120_000

class MailReader(private val socket: MailSocket) {
    private val buffer = ByteArray(64 * 1024)
    private var start = 0
    private var end = 0

    private fun fill(): Boolean {
        if (start < end) return true
        val n = socket.read(buffer)
        if (n <= 0) return false
        start = 0
        end = n
        return true
    }

    fun readLine(): String? {
        val sb = StringBuilder()
        while (true) {
            if (!fill()) return if (sb.isEmpty()) null else sb.toString()
            val b = buffer[start++]
            if (b == '\n'.code.toByte()) {
                if (sb.isNotEmpty() && sb.last() == '\r') sb.setLength(sb.length - 1)
                return sb.toString()
            }
            sb.append((b.toInt() and 0xff).toChar())
        }
    }

    fun readBytes(count: Int): ByteArray {
        val out = ByteArray(count)
        var got = 0
        while (got < count) {
            if (!fill()) throw MailIoException("Connection closed")
            val n = minOf(count - got, end - start)
            buffer.copyInto(out, got, start, start + n)
            start += n
            got += n
        }
        return out
    }

    fun discardBuffered() {
        start = 0
        end = 0
    }
}

class MailIoException(message: String) : Exception(message)
