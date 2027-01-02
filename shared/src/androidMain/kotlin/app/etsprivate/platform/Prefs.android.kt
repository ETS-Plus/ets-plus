package app.etsprivate.platform

import android.content.Context

actual class Prefs actual constructor(name: String) {
    private val p = AndroidPlatform.context.getSharedPreferences(name, Context.MODE_PRIVATE)

    actual fun contains(key: String) = p.contains(key)
    actual fun getString(key: String, default: String?): String? = p.getString(key, default)
    actual fun getBoolean(key: String, default: Boolean) = p.getBoolean(key, default)
    actual fun getInt(key: String, default: Int) = p.getInt(key, default)
    actual fun getLong(key: String, default: Long) = p.getLong(key, default)
    actual fun getStringSet(key: String, default: Set<String>?): Set<String>? = p.getStringSet(key, default)?.toSet()
    actual fun putString(key: String, value: String?) = p.edit().putString(key, value).apply()
    actual fun putBoolean(key: String, value: Boolean) = p.edit().putBoolean(key, value).apply()
    actual fun putInt(key: String, value: Int) = p.edit().putInt(key, value).apply()
    actual fun putLong(key: String, value: Long) = p.edit().putLong(key, value).apply()
    actual fun putStringSet(key: String, value: Set<String>?) = p.edit().putStringSet(key, value).apply()
    actual fun remove(key: String) = p.edit().remove(key).apply()
    actual fun clear() = p.edit().clear().apply()
}
