package app.etsprivate.ui.platform

import androidx.compose.foundation.background
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import app.etsprivate.platform.PlatformContext

interface BackgroundChecks {
    fun allowed(context: PlatformContext): Boolean
    fun requestAllowed(context: PlatformContext)
    fun scheduleMail(context: PlatformContext)
    fun scheduleEts(context: PlatformContext)
    fun lastMail(context: PlatformContext): Long
    fun lastEts(context: PlatformContext): Long
}

object PlatformSettings {
    var update: (@Composable () -> Unit)? = null
    var updateBadge: () -> Boolean = { false }

    var background: BackgroundChecks? = null

    var versionName: String = ""

    var appIcon: (PlatformContext) -> ImageBitmap? = { null }

    var refreshWidgets: suspend (PlatformContext) -> Unit = {}

    var recreate: (PlatformContext) -> Unit = {}
}
