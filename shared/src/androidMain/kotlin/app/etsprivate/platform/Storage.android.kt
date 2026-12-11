package app.etsprivate.platform

import java.io.File

actual object Storage {
    actual fun cacheDir(): String = AndroidPlatform.context.cacheDir.path
    actual fun filesDir(): String = AndroidPlatform.context.filesDir.path

    actual fun read(path: String): String? = runCatching { File(path).takeIf { it.exists() }?.readText() }.getOrNull()

    actual fun write(path: String, text: String) {
        runCatching {
            File(path).apply { parentFile?.mkdirs() }.writeText(text)
        }
    }

    actual fun delete(path: String) {
        runCatching { File(path).delete() }
    }

    actual fun list(dir: String): List<String> = File(dir).list()?.toList() ?: emptyList()
}
