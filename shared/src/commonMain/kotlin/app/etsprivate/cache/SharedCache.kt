package app.etsprivate.cache

import app.etsprivate.json.JSONArray
import app.etsprivate.json.JSONObject
import app.etsprivate.platform.Storage
import app.etsprivate.platform.joinPath
import app.etsprivate.platform.sha256Hex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

object TextCache {
    private fun dir() = joinPath(Storage.cacheDir(), "netcache")

    private fun path(key: String): String {
        val hash = sha256Hex(key)
        val named = joinPath(dir(), "${key.substringBefore('/')}-$hash")
        val before = joinPath(dir(), hash)
        if (Storage.modifiedAt(named) == 0L && Storage.modifiedAt(before) != 0L) Storage.rename(before, named)
        return named
    }

    fun read(key: String): String? = Storage.read(path(key))

    fun write(key: String, value: String) = Storage.write(path(key), value)

    fun writtenAt(key: String): Long = Storage.modifiedAt(path(key))

    fun clear(about: String) {
        val d = dir()
        Storage.list(d).filter { it.startsWith("$about-") || '-' !in it }.forEach { Storage.delete(joinPath(d, it)) }
    }

    fun clear() {
        val d = dir()
        Storage.list(d).forEach { Storage.delete(joinPath(d, it)) }
    }
}

suspend fun <T> loadCached(
    key: String,
    decode: (String) -> T,
    encode: (T) -> String,
    fetch: suspend () -> T,
    render: (T) -> Unit,
    keep: (T) -> Boolean = { true },
): Boolean {
    val cached = MemoryCache.get<T>(key)
        ?: withContext(Dispatchers.IO) { TextCache.read(key) }?.let { runCatching { decode(it) }.getOrNull() }
            ?.also { MemoryCache.put(key, it) }
    cached?.let(render)
    val fresh = try {
        fetch()
    } catch (e: Exception) {
        if (e is AuthRequired || cached == null) throw e else return false
    }
    if (keep(fresh)) {
        MemoryCache.put(key, fresh)
        withContext(Dispatchers.IO) { TextCache.write(key, encode(fresh)) }
    } else if (cached != null) {
        return true
    }
    if (fresh != cached) render(fresh)
    return true
}

fun <T> JSONArray.mapObjects(transform: (JSONObject) -> T): List<T> = (0 until length()).map { transform(getJSONObject(it)) }
fun JSONObject.putOrBlank(key: String, value: String?) { put(key, value ?: "") }
fun JSONObject.getOrNullString(key: String): String? = getString(key).ifBlank { null }
fun JSONObject.putOrBlank(key: String, value: Double?) { put(key, value?.toString() ?: "") }
fun JSONObject.getOrNullDouble(key: String): Double? = getString(key).toDoubleOrNull()
fun JSONObject.putOrBlank(key: String, value: Int?) { put(key, value?.toString() ?: "") }
fun JSONObject.getOrNullInt(key: String): Int? = getString(key).toIntOrNull()
