package app.etsprivate.platform

class PrefsEditor internal constructor(private val prefs: Prefs) {
    fun putString(key: String, value: String?) = apply { prefs.putString(key, value) }
    fun putBoolean(key: String, value: Boolean) = apply { prefs.putBoolean(key, value) }
    fun putInt(key: String, value: Int) = apply { prefs.putInt(key, value) }
    fun putLong(key: String, value: Long) = apply { prefs.putLong(key, value) }
    fun putStringSet(key: String, value: Set<String>?) = apply { prefs.putStringSet(key, value) }
    fun remove(key: String) = apply { prefs.remove(key) }
    fun clear() = apply { prefs.clear() }
    fun apply() {}
    fun commit() = true
}

fun Prefs.edit() = PrefsEditor(this)
