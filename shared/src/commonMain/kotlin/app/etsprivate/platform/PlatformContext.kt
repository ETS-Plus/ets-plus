package app.etsprivate.platform

expect abstract class PlatformContext

fun PlatformContext.prefs(name: String) = Prefs(name)

expect val PlatformContext.appContext: PlatformContext
