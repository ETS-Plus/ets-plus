package app.etsprivate.ui.platform

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import app.etsprivate.platform.PlatformContext

class PlatformSettingsPage(val id: String, val title: @Composable () -> String, val words: String)

interface TransportSettings {
    val pages: List<PlatformSettingsPage>
    @Composable fun Root(onOpen: (String) -> Unit)
    @Composable fun Page(id: String)
}

class ModuleSettingsPage(val id: String, val name: String, val icon: ImageVector, val content: @Composable () -> Unit)

interface BackgroundChecks {
    fun allowed(context: PlatformContext): Boolean
    fun requestAllowed(context: PlatformContext)
    fun scheduleMail(context: PlatformContext)
    fun scheduleEts(context: PlatformContext)
    fun lastMail(context: PlatformContext): Long
    fun lastEts(context: PlatformContext): Long

    @Composable fun OnResume(onResume: () -> Unit)
}

object PlatformSettings {
    var transport: TransportSettings? = null
    var modules: (@Composable () -> Unit)? = null
    var modulesBadge: (PlatformContext) -> Boolean = { false }
    var update: (@Composable () -> Unit)? = null
    var updateBadge: () -> Boolean = { false }
    var modulePages: () -> List<ModuleSettingsPage> = { emptyList() }

    var navigation: (@Composable (ScrollState) -> Unit)? = null

    var background: BackgroundChecks? = null

    var moduleCredits: () -> List<ExtraCredit> = { emptyList() }

    var versionName: String = ""

    var appIcon: (PlatformContext) -> androidx.compose.ui.graphics.ImageBitmap? = { null }

    var refreshWidgets: suspend (PlatformContext) -> Unit = {}

    var recreate: (PlatformContext) -> Unit = {}
}

class ExtraCredit(val name: String, val note: String, val licence: String, val url: String, val section: String)
