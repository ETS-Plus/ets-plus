package app.etsprivate.platform

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFMutableDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFTypeRef
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanTrue
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.SecRandomCopyBytes
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlock
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecRandomDefault
import platform.Security.kSecReturnData
import platform.Security.kSecValueData

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
actual object SecureStore {
    private const val SERVICE = "ca.synocti.etsplus.oauth"

    private fun <T> withQuery(key: String, fill: (CFMutableDictionaryRef?, (Any?) -> CFTypeRef?) -> Unit, run: (CFMutableDictionaryRef?) -> T): T {
        val retained = mutableListOf<CFTypeRef?>()
        val keep: (Any?) -> CFTypeRef? = { CFBridgingRetain(it).also { ref -> retained += ref } }
        val dict = CFDictionaryCreateMutable(null, 0, null, null)
        CFDictionaryAddValue(dict, kSecClass, kSecClassGenericPassword)
        CFDictionaryAddValue(dict, kSecAttrService, keep(SERVICE))
        CFDictionaryAddValue(dict, kSecAttrAccount, keep(key))
        fill(dict, keep)
        try {
            return run(dict)
        } finally {
            retained.forEach { if (it != null) CFRelease(it) }
            CFRelease(dict)
        }
    }

    actual fun get(context: PlatformContext, key: String): String? = withQuery(key, { dict, _ ->
        CFDictionaryAddValue(dict, kSecReturnData, kCFBooleanTrue)
        CFDictionaryAddValue(dict, kSecMatchLimit, kSecMatchLimitOne)
    }) { dict ->
        memScoped {
            val result = alloc<CFTypeRefVar>()
            if (SecItemCopyMatching(dict, result.ptr) != errSecSuccess) return@memScoped null
            val data = CFBridgingRelease(result.value) as? NSData ?: return@memScoped null
            NSString.create(data = data, encoding = NSUTF8StringEncoding)?.toString()
        }
    }

    actual fun put(context: PlatformContext, key: String, value: String) {
        remove(context, key)
        @Suppress("CAST_NEVER_SUCCEEDS")
        val data = (value as NSString).dataUsingEncoding(NSUTF8StringEncoding) ?: return
        withQuery(key, { dict, keep ->
            CFDictionaryAddValue(dict, kSecValueData, keep(data))
            CFDictionaryAddValue(dict, kSecAttrAccessible, kSecAttrAccessibleAfterFirstUnlock)
        }) { dict -> SecItemAdd(dict, null) }
    }

    actual fun remove(context: PlatformContext, key: String) {
        withQuery(key, { _, _ -> }) { dict -> SecItemDelete(dict) }
    }
}

@OptIn(ExperimentalForeignApi::class)
actual fun secureRandomBytes(count: Int): ByteArray {
    val bytes = ByteArray(count)
    bytes.usePinned { SecRandomCopyBytes(kSecRandomDefault, count.toULong(), it.addressOf(0)) }
    return bytes
}
