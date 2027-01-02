package app.etsprivate.platform

import platform.Foundation.NSLog

actual fun debugLog(tag: String, message: String) {
    NSLog("$tag: $message".replace("%", "%%"))
}
