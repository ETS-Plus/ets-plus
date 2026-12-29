package app.etsprivate.platform

import java.util.concurrent.locks.ReentrantLock

actual class Lock {
    private val held = ReentrantLock()
    actual fun lock() = held.lock()
    actual fun unlock() = held.unlock()
}
