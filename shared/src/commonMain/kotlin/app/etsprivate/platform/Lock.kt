package app.etsprivate.platform

expect class Lock() {
    fun lock()
    fun unlock()
}

inline fun <T> Lock.withLock(block: () -> T): T {
    lock()
    try {
        return block()
    } finally {
        unlock()
    }
}
