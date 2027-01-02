package app.etsprivate.platform

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.CVariable
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UByteVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSString
import platform.Foundation.create
import platform.Foundation.decomposedStringWithCanonicalMapping
import platform.zlib.ZLIB_VERSION
import platform.zlib.Z_NO_FLUSH
import platform.zlib.Z_OK
import platform.zlib.Z_STREAM_END
import platform.zlib.inflate as zInflate
import platform.zlib.inflateEnd
import platform.zlib.inflateInit_
import platform.zlib.z_stream

@Suppress("CAST_NEVER_SUCCEEDS")
actual fun decomposeAccents(text: String): String = (text as NSString).decomposedStringWithCanonicalMapping

@OptIn(ExperimentalForeignApi::class)
actual fun inflate(data: ByteArray): ByteArray {
    if (data.isEmpty()) return data
    val out = ArrayList<Byte>(data.size * 4)
    val buffer = ByteArray(8192)
    memScoped {
        val stream = alloc<z_stream>()
        if (inflateInit_(stream.ptr, ZLIB_VERSION, sizeOf<z_stream>().toInt()) != Z_OK) return ByteArray(0)
        data.usePinned { input ->
            stream.next_in = input.addressOf(0).reinterpret<UByteVar>()
            stream.avail_in = data.size.toUInt()
            buffer.usePinned { output ->
                while (true) {
                    stream.next_out = output.addressOf(0).reinterpret<UByteVar>()
                    stream.avail_out = buffer.size.toUInt()
                    val result = zInflate(stream.ptr, Z_NO_FLUSH)
                    val produced = buffer.size - stream.avail_out.toInt()
                    for (i in 0 until produced) out.add(buffer[i])
                    if (result == Z_STREAM_END || result != Z_OK || (produced == 0 && stream.avail_in == 0u)) break
                }
            }
        }
        inflateEnd(stream.ptr)
    }
    return out.toByteArray()
}

@OptIn(ExperimentalForeignApi::class)
private inline fun <reified T : CVariable> sizeOf(): Long = kotlinx.cinterop.sizeOf<T>()

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
actual fun platformDecode(bytes: ByteArray, charset: String): String? {
    val cf = platform.CoreFoundation.CFStringConvertIANACharSetNameToEncoding(
        platform.Foundation.CFBridgingRetain(charset.trim().trim('"')) as platform.CoreFoundation.CFStringRef?,
    )
    if (cf == platform.CoreFoundation.kCFStringEncodingInvalidId) return null
    val encoding = platform.CoreFoundation.CFStringConvertEncodingToNSStringEncoding(cf)
    val data = bytes.usePinned { pinned ->
        NSData.create(bytes = pinned.addressOf(0), length = bytes.size.toULong())
    }
    return NSString.create(data = data, encoding = encoding)?.toString()
}
