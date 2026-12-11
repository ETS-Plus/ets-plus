package app.etsprivate.platform

expect abstract class PlatformContext

expect fun PlatformContext.prefs(name: String): Prefs

expect fun PlatformContext.attach()

expect val PlatformContext.appContext: PlatformContext
