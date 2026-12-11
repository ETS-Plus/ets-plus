package app.etsprivate.platform

expect class Prefs(name: String) {
    fun contains(key: String): Boolean
    fun getString(key: String, default: String?): String?
    fun getBoolean(key: String, default: Boolean): Boolean
    fun getInt(key: String, default: Int): Int
    fun getLong(key: String, default: Long): Long
    fun getStringSet(key: String, default: Set<String>?): Set<String>?
    fun putString(key: String, value: String?)
    fun putBoolean(key: String, value: Boolean)
    fun putInt(key: String, value: Int)
    fun putLong(key: String, value: Long)
    fun putStringSet(key: String, value: Set<String>?)
    fun remove(key: String)
    fun clear()
}
