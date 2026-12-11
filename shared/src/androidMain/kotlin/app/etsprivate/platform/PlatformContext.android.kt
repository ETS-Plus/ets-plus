package app.etsprivate.platform

actual typealias PlatformContext = android.content.Context

actual fun PlatformContext.prefs(name: String): Prefs {
    AndroidPlatform.init(this)
    return Prefs(name)
}

actual fun PlatformContext.attach() = AndroidPlatform.init(this)

actual val PlatformContext.appContext: PlatformContext get() = applicationContext
