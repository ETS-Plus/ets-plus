package app.etsprivate.platform

import android.content.res.Resources

actual fun systemIsFrench(): Boolean =
    Resources.getSystem().configuration.locales[0].language == "fr"
actual val platformName: String = "Android"
