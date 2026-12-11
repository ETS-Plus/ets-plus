package app.etsprivate.platform

actual fun systemIsFrench(): Boolean =
    android.content.res.Resources.getSystem().configuration.locales[0].language == "fr"
actual val platformName: String = "Android"
