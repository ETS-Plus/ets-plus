package app.etsprivate.platform

import platform.Foundation.NSRecursiveLock

actual class Lock {
    private val held = NSRecursiveLock()
    actual fun lock() = held.lock()
    actual fun unlock() = held.unlock()
}
