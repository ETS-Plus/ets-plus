package app.etsprivate.mail.proto

import kotlin.time.Clock
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.Foundation.NSInputStream
import platform.Foundation.NSOutputStream
import platform.Foundation.NSStream
import platform.Foundation.NSStreamSocketSecurityLevelKey
import platform.Foundation.NSStreamSocketSecurityLevelNegotiatedSSL
import platform.Foundation.NSStreamStatusAtEnd
import platform.Foundation.NSStreamStatusClosed
import platform.Foundation.NSStreamStatusError
import platform.Foundation.NSStreamStatusOpen
import platform.Foundation.NSStreamStatusOpening
import platform.Foundation.getStreamsToHostWithName
import platform.posix.usleep

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
actual class MailSocket actual constructor(host: String, port: Int, tls: Boolean) {
    private val input: NSInputStream
    private val output: NSOutputStream

    init {
        var i: NSInputStream? = null
        var o: NSOutputStream? = null
        memScoped {
            val inVar = alloc<ObjCObjectVar<NSInputStream?>>()
            val outVar = alloc<ObjCObjectVar<NSOutputStream?>>()
            NSStream.getStreamsToHostWithName(host, port.convert(), inVar.ptr, outVar.ptr)
            i = inVar.value
            o = outVar.value
        }
        input = i ?: throw MailIoException("No connection to $host")
        output = o ?: throw MailIoException("No connection to $host")
        if (tls) secure()
        input.open()
        output.open()
        waitOpen()
    }

    private fun secure() {
        input.setProperty(NSStreamSocketSecurityLevelNegotiatedSSL, NSStreamSocketSecurityLevelKey)
        output.setProperty(NSStreamSocketSecurityLevelNegotiatedSSL, NSStreamSocketSecurityLevelKey)
    }

    private fun waitOpen() {
        val deadline = now() + CONNECT_TIMEOUT
        while (input.streamStatus == NSStreamStatusOpening || output.streamStatus == NSStreamStatusOpening) {
            if (now() > deadline) throw MailIoException("Connection timed out")
            usleep(5_000u)
        }
        if (input.streamStatus != NSStreamStatusOpen || output.streamStatus != NSStreamStatusOpen) {
            throw MailIoException(input.streamError?.localizedDescription ?: "Connection failed")
        }
    }

    private fun now() = Clock.System.now().toEpochMilliseconds()

    actual fun startTls() = secure()

    actual fun write(bytes: ByteArray) {
        var sent = 0
        var deadline = now() + QUIET_TIMEOUT
        bytes.usePinned { pinned ->
            while (sent < bytes.size) {
                if (output.streamStatus == NSStreamStatusError || output.streamStatus == NSStreamStatusClosed) {
                    throw MailIoException(output.streamError?.localizedDescription ?: "Connection lost")
                }
                if (!output.hasSpaceAvailable) {
                    if (now() > deadline) throw MailIoException("Write timed out")
                    usleep(2_000u)
                    continue
                }
                val n = output.write(pinned.addressOf(sent).reinterpret(), (bytes.size - sent).convert()).toInt()
                if (n < 0) throw MailIoException(output.streamError?.localizedDescription ?: "Write failed")
                sent += n

                if (n > 0) deadline = now() + QUIET_TIMEOUT
            }
        }
    }

    actual fun read(buffer: ByteArray): Int {
        val deadline = now() + QUIET_TIMEOUT
        while (!input.hasBytesAvailable) {
            when (input.streamStatus) {
                NSStreamStatusAtEnd, NSStreamStatusClosed -> return -1
                NSStreamStatusError -> throw MailIoException(input.streamError?.localizedDescription ?: "Read failed")
            }
            if (now() > deadline) throw MailIoException("Read timed out")
            usleep(2_000u)
        }
        val n = buffer.usePinned { input.read(it.addressOf(0).reinterpret(), buffer.size.convert()).toInt() }
        if (n < 0) throw MailIoException(input.streamError?.localizedDescription ?: "Read failed")
        return if (n == 0) -1 else n
    }

    actual fun close() {
        runCatching { input.close() }
        runCatching { output.close() }
    }
}
