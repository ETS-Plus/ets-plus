package app.etsprivate.platform

actual abstract class PlatformContext

object IosContext : PlatformContext()

actual val PlatformContext.appContext: PlatformContext get() = this
