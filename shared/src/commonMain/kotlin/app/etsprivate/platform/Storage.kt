package app.etsprivate.platform

expect object Storage {
    fun cacheDir(): String

    fun filesDir(): String

    fun read(path: String): String?
    fun write(path: String, text: String)

    fun delete(path: String)

    fun rename(path: String, to: String)

    fun modifiedAt(path: String): Long

    fun list(dir: String): List<String>
}

fun joinPath(dir: String, name: String) = if (dir.endsWith("/")) dir + name else "$dir/$name"
