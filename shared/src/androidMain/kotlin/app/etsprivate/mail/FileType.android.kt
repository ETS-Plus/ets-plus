package app.etsprivate.mail

actual fun mimeTypeForExtension(extension: String): String? =
    android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
