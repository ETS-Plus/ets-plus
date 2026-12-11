package app.etsprivate.cache

import app.etsprivate.platform.PlatformContext as Context
import app.etsprivate.platform.attach

object DiskCache {
    fun read(context: Context, key: String): String? {
        context.attach()
        return TextCache.read(key)
    }

    fun write(context: Context, key: String, value: String) {
        context.attach()
        TextCache.write(key, value)
    }

    fun clear(context: Context) {
        context.attach()
        TextCache.clear()
    }
}

suspend fun <T> loadCached(
    context: Context,
    key: String,
    decode: (String) -> T,
    encode: (T) -> String,
    fetch: suspend () -> T,
    render: (T) -> Unit,
    keep: (T) -> Boolean = { true },
) {
    context.attach()
    loadCached(key, decode, encode, fetch, render, keep)
}
