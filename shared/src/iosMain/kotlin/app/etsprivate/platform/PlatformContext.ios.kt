package app.etsprivate.platform

actual abstract class PlatformContext

object IosContext : PlatformContext()

actual fun PlatformContext.prefs(name: String): Prefs = Prefs(name)

actual fun PlatformContext.attach() {}

actual val PlatformContext.appContext: PlatformContext get() = this
