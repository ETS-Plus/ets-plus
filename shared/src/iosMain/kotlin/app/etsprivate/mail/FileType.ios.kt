package app.etsprivate.mail

import platform.UniformTypeIdentifiers.UTType

actual fun mimeTypeForExtension(extension: String): String? =
    UTType.typeWithFilenameExtension(extension)?.preferredMIMEType
