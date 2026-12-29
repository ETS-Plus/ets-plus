package app.etsprivate.mail.proto

import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Timer
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import kotlin.concurrent.schedule

actual class MailSocket actual constructor(private val host: String, private val port: Int, tls: Boolean) {
    private val plain = Socket()
    private var socket = plain

    init {
        try {
            guarded("connection failed") {
                plain.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT)
                plain.soTimeout = CONNECT_TIMEOUT
            }
            if (tls) startTls()
            socket.soTimeout = QUIET_TIMEOUT
        } catch (e: MailIoException) {
            close()
            throw e
        }
    }

    actual fun startTls() = guarded("TLS failed") {
        val ssl = (SSLSocketFactory.getDefault() as SSLSocketFactory).createSocket(plain, host, port, true) as SSLSocket

        ssl.sslParameters = ssl.sslParameters.apply { endpointIdentificationAlgorithm = "HTTPS" }
        ssl.startHandshake()
        socket = ssl
    }

    actual fun write(bytes: ByteArray) = guarded("write failed") {
        val out = socket.getOutputStream()
        for (from in bytes.indices step PIECE) {
            val stuck = watch.schedule(QUIET_TIMEOUT.toLong()) { close() }
            try {
                out.write(bytes, from, minOf(PIECE, bytes.size - from))
                out.flush()
            } finally {
                stuck.cancel()
            }
        }
    }

    actual fun read(buffer: ByteArray): Int = guarded("read failed") { socket.getInputStream().read(buffer) }

    actual fun close() {
        runCatching { plain.close() }
    }

    private inline fun <T> guarded(otherwise: String, block: () -> T): T = try {
        block()
    } catch (e: IOException) {
        throw MailIoException(e.message ?: otherwise)
    }

    private companion object {
        const val PIECE = 256 * 1024
        val watch = Timer("mail-write", true)
    }
}
