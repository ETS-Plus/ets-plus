package app.etsprivate.platform

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSDate
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileModificationDate
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDomainMask
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.create
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.stringByDeletingLastPathComponent
import platform.Foundation.writeToFile

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
actual object Storage {
    const val APP_GROUP = "group.ca.synocti.etsplus"

    private val fm get() = NSFileManager.defaultManager

    private fun groupDir(sub: String): String? =
        fm.containerURLForSecurityApplicationGroupIdentifier(APP_GROUP)?.path?.let { joinPath(it, sub) }

    private fun systemDir(kind: ULong): String =
        (fm.URLsForDirectory(kind, NSUserDomainMask).firstOrNull() as? NSURL)?.path ?: NSTemporaryPath()

    private fun NSTemporaryPath(): String = platform.Foundation.NSTemporaryDirectory()

    actual fun cacheDir(): String = (groupDir("Library/Caches") ?: systemDir(NSCachesDirectory)).also { ensure(it) }
    actual fun filesDir(): String = (groupDir("Library/Files") ?: systemDir(NSApplicationSupportDirectory)).also { ensure(it) }

    private fun ensure(dir: String) {
        if (!fm.fileExistsAtPath(dir)) fm.createDirectoryAtPath(dir, true, null, null)
    }

    actual fun read(path: String): String? =
        if (!fm.fileExistsAtPath(path)) null
        else runCatching { NSString.create(contentsOfFile = path, encoding = NSUTF8StringEncoding, error = null) as String? }.getOrNull()

    actual fun write(path: String, text: String) {
        runCatching {
            @Suppress("CAST_NEVER_SUCCEEDS")
            val ns = text as NSString
            ensure(ns.stringByDeletingLastPathComponent)
            ns.writeToFile(path, atomically = true, encoding = NSUTF8StringEncoding, error = null)
        }
    }

    actual fun delete(path: String) {
        runCatching { fm.removeItemAtPath(path, null) }
    }

    actual fun rename(path: String, to: String) {
        fm.removeItemAtPath(to, null)
        fm.moveItemAtPath(path, toPath = to, error = null)
    }

    actual fun modifiedAt(path: String): Long =
        (fm.attributesOfItemAtPath(path, null)?.get(NSFileModificationDate) as? NSDate)?.timeIntervalSince1970?.let { (it * 1000).toLong() } ?: 0L

    actual fun list(dir: String): List<String> =
        fm.contentsOfDirectoryAtPath(dir, null)?.mapNotNull { it as? String } ?: emptyList()
}
