package app.etsprivate.platform

import platform.Foundation.NSUserDefaults

actual class Prefs actual constructor(private val name: String) {
    private val d = NSUserDefaults(suiteName = Storage.APP_GROUP)

    private fun k(key: String) = "$name.$key"

    actual fun contains(key: String) = d.objectForKey(k(key)) != null
    actual fun getString(key: String, default: String?): String? = d.stringForKey(k(key)) ?: default
    actual fun getBoolean(key: String, default: Boolean) = if (contains(key)) d.boolForKey(k(key)) else default
    actual fun getInt(key: String, default: Int) = if (contains(key)) d.integerForKey(k(key)).toInt() else default
    actual fun getLong(key: String, default: Long) = if (contains(key)) d.integerForKey(k(key)) else default
    actual fun getStringSet(key: String, default: Set<String>?): Set<String>? =
        d.stringArrayForKey(k(key))?.mapNotNull { it as? String }?.toSet() ?: default
    actual fun putString(key: String, value: String?) = if (value == null) remove(key) else d.setObject(value, k(key))
    actual fun putBoolean(key: String, value: Boolean) = d.setBool(value, k(key))
    actual fun putInt(key: String, value: Int) = d.setInteger(value.toLong(), k(key))
    actual fun putLong(key: String, value: Long) = d.setInteger(value, k(key))
    actual fun putStringSet(key: String, value: Set<String>?) =
        if (value == null) remove(key) else d.setObject(value.toList(), k(key))
    actual fun remove(key: String) = d.removeObjectForKey(k(key))
    actual fun clear() {
        d.dictionaryRepresentation().keys.mapNotNull { it as? String }.filter { it.startsWith("$name.") }
            .forEach { d.removeObjectForKey(it) }
    }
}
