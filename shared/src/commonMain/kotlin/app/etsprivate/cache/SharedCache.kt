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
    private fun path(key: String) = joinPath(dir(), sha256Hex(key))

    fun read(key: String): String? = Storage.read(path(key))

    fun write(key: String, value: String) = Storage.write(path(key), value)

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
) {
    val cached = MemoryCache.get<T>(key)
        ?: withContext(Dispatchers.IO) { TextCache.read(key) }?.let { runCatching { decode(it) }.getOrNull() }
            ?.also { MemoryCache.put(key, it) }
    cached?.let(render)
    val fresh = try {
        fetch()
    } catch (e: Exception) {
        if (e is AuthRequired || cached == null) throw e else return
    }
    if (keep(fresh)) {
        MemoryCache.put(key, fresh)
        withContext(Dispatchers.IO) { TextCache.write(key, encode(fresh)) }
    }
    if (fresh != cached) render(fresh)
}

fun <T> JSONArray.mapObjects(transform: (JSONObject) -> T): List<T> = (0 until length()).map { transform(getJSONObject(it)) }
fun JSONObject.putOrBlank(key: String, value: String?) { put(key, value ?: "") }
fun JSONObject.getOrNullString(key: String): String? = getString(key).ifBlank { null }
fun JSONObject.putOrBlank(key: String, value: Double?) { put(key, value?.toString() ?: "") }
fun JSONObject.getOrNullDouble(key: String): Double? = getString(key).toDoubleOrNull()
fun JSONObject.putOrBlank(key: String, value: Int?) { put(key, value?.toString() ?: "") }
fun JSONObject.getOrNullInt(key: String): Int? = getString(key).toIntOrNull()
