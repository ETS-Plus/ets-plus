package app.etsprivate.cache

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException

class Cached<T>(val value: T?, val failed: Boolean, val loading: Boolean)

@Composable
fun <T> rememberCached(
    key: String,
    parse: (String) -> T,
    again: Any? = Unit,
    keep: (T) -> Boolean = { (it as? Collection<*>)?.isEmpty() != true && (it as? Map<*, *>)?.isEmpty() != true },
    fetch: suspend () -> String,
): Cached<T> {
    var value by remember(key) { mutableStateOf(MemoryCache.get<String>(key)?.let { runCatching { parse(it) }.getOrNull() }) }
    var failed by remember(key) { mutableStateOf(false) }
    var loading by remember(key) { mutableStateOf(true) }
    LaunchedEffect(key, again) {
        failed = false
        loading = true
        try {
            loadCached(
                key = key,
                decode = { text -> text.also { parse(it) } },
                encode = { it },
                fetch = { fetch().also { parse(it) } },
                render = { value = parse(it) },
                keep = { keep(parse(it)) },
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = value == null
        }
        loading = false
    }
    return Cached(value, failed, loading)
}
