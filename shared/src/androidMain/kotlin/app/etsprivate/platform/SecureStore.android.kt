package app.etsprivate.platform

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

actual object SecureStore {
    private fun prefs(context: Context) = EncryptedSharedPreferences.create(
        context,
        "oauth_tokens",
        MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )

    actual fun get(context: PlatformContext, key: String): String? = prefs(context).getString(key, null)
    actual fun put(context: PlatformContext, key: String, value: String) = prefs(context).edit().putString(key, value).apply()
    actual fun remove(context: PlatformContext, key: String) = prefs(context).edit().remove(key).apply()
}

actual fun secureRandomBytes(count: Int): ByteArray = ByteArray(count).also { java.security.SecureRandom().nextBytes(it) }
