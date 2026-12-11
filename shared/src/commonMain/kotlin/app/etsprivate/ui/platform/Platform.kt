package app.etsprivate.ui.platform

import androidx.compose.runtime.Composable
import app.etsprivate.platform.PlatformContext

@Composable
expect fun platformContext(): PlatformContext

expect fun openUrl(context: PlatformContext, url: String)

expect fun shareText(context: PlatformContext, text: String, subject: String? = null)

expect fun shareFile(context: PlatformContext, filename: String, mimeType: String, bytes: ByteArray)

expect fun composeMailTo(context: PlatformContext, address: String)

@Composable
expect fun windowContext(): PlatformContext
