package app.etsprivate.platform

expect object SecureStore {
    fun get(context: PlatformContext, key: String): String?
    fun put(context: PlatformContext, key: String, value: String)
    fun remove(context: PlatformContext, key: String)
}

expect fun secureRandomBytes(count: Int): ByteArray
