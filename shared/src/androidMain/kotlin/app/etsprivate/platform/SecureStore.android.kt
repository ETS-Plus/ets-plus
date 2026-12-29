package app.etsprivate.platform

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.security.KeyStoreException
import android.security.keystore.KeyPermanentlyInvalidatedException
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.io.IOException
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.AEADBadTagException

actual object SecureStore {
    private const val PREFS = "oauth_tokens"

    private fun prefs(context: Context): SharedPreferences =
        runCatching { open(context) }.recoverCatching { Thread.sleep(200); open(context) }.getOrElse { e ->
            val foreign = e is IOException || generateSequence(e) { it.cause }.any {
                it is AEADBadTagException ||
                    it is KeyPermanentlyInvalidatedException ||
                    (Build.VERSION.SDK_INT >= 33 && it is KeyStoreException && !it.isTransientFailure)
            }
            if (!foreign) throw e
            context.deleteSharedPreferences(PREFS)
            runCatching {
                KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(MasterKey.DEFAULT_MASTER_KEY_ALIAS)
            }
            open(context)
        }

    private fun open(context: Context) = EncryptedSharedPreferences.create(
        context,
        PREFS,
        MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )

    actual fun get(context: PlatformContext, key: String): String? = prefs(context).getString(key, null)
    actual fun put(context: PlatformContext, key: String, value: String) = prefs(context).edit().putString(key, value).apply()
    actual fun remove(context: PlatformContext, key: String) = prefs(context).edit().remove(key).apply()
}

actual fun secureRandomBytes(count: Int): ByteArray = ByteArray(count).also { SecureRandom().nextBytes(it) }
