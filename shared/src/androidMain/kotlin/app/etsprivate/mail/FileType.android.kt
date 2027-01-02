package app.etsprivate.mail

import android.webkit.MimeTypeMap

actual fun mimeTypeForExtension(extension: String): String? =
    MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
