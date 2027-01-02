package app.etsprivate.cache

import app.etsprivate.platform.Lock
import app.etsprivate.platform.withLock

object MemoryCache {
    private val store = mutableMapOf<String, Any?>()

    private val lock = Lock()

    @Suppress("UNCHECKED_CAST")
    fun <T> get(key: String): T? = lock.withLock { store[key] } as? T

    fun put(key: String, value: Any?) {
        lock.withLock { store[key] = value }
    }

    fun clear() {
        lock.withLock { store.clear() }
    }

    fun clear(prefix: String) {
        lock.withLock { store.keys.removeAll { it.startsWith(prefix) } }
    }
}
