package app.etsprivate.platform

import android.content.Context

actual typealias PlatformContext = Context

actual val PlatformContext.appContext: PlatformContext get() = applicationContext
