package app.etsprivate.platform

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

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
        runCatching { File(path).deleteRecursively() }
    }

    actual fun rename(path: String, to: String) {
        runCatching { Files.move(File(path).toPath(), File(to).toPath(), StandardCopyOption.REPLACE_EXISTING) }
    }

    actual fun modifiedAt(path: String): Long = runCatching { File(path).lastModified() }.getOrDefault(0L)

    actual fun list(dir: String): List<String> = File(dir).list()?.toList() ?: emptyList()
}
