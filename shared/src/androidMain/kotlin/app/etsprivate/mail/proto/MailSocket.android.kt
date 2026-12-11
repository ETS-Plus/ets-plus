package app.etsprivate.mail.proto

import java.net.InetSocketAddress
import java.net.Socket
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

actual class MailSocket actual constructor(private val host: String, private val port: Int, tls: Boolean, timeoutMillis: Int) {
    private var socket: Socket = Socket().also { s ->
        s.connect(InetSocketAddress(this.host, this.port), timeoutMillis)
        s.soTimeout = timeoutMillis
    }

    init {
        if (tls) startTls()
    }

    actual fun startTls() {
        val ssl = (SSLSocketFactory.getDefault() as SSLSocketFactory).createSocket(socket, host, port, true) as SSLSocket
        ssl.startHandshake()
        socket = ssl
    }

    actual fun write(bytes: ByteArray) {
        try {
            socket.getOutputStream().apply { write(bytes); flush() }
        } catch (e: java.io.IOException) {
            throw MailIoException(e.message ?: "write failed")
        }
    }

    actual fun read(buffer: ByteArray): Int = try {
        socket.getInputStream().read(buffer)
    } catch (e: java.io.IOException) {
        throw MailIoException(e.message ?: "read failed")
    }

    actual fun close() {
        runCatching { socket.close() }
    }
}
