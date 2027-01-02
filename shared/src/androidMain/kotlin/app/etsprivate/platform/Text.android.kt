package app.etsprivate.platform

import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.text.Normalizer
import java.util.zip.DataFormatException
import java.util.zip.Inflater

actual fun decomposeAccents(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFD)

actual fun inflate(data: ByteArray): ByteArray {
    val inflater = Inflater()
    inflater.setInput(data)
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    try {
        while (!inflater.finished()) {
            val n = inflater.inflate(buffer)
            if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) break
            out.write(buffer, 0, n)
        }
    } catch (_: DataFormatException) {
    } finally {
        inflater.end()
    }
    return out.toByteArray()
}

actual fun platformDecode(bytes: ByteArray, charset: String): String? =
    runCatching { String(bytes, Charset.forName(charset.trim().trim('"'))) }.getOrNull()
