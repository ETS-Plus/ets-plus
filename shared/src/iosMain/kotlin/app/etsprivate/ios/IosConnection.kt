@file:OptIn(ExperimentalForeignApi::class)

package app.etsprivate.ios

import app.etsprivate.ui.platform.PlatformScreens
import kotlin.concurrent.Volatile
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Network.nw_path_get_status
import platform.Network.nw_path_monitor_create
import platform.Network.nw_path_monitor_set_queue
import platform.Network.nw_path_monitor_set_update_handler
import platform.Network.nw_path_monitor_start
import platform.Network.nw_path_status_unsatisfied
import platform.darwin.dispatch_get_main_queue

@Volatile
private var connected = true

private val monitor by lazy {
    nw_path_monitor_create().also {
        nw_path_monitor_set_queue(it, dispatch_get_main_queue())
        nw_path_monitor_set_update_handler(it) { path -> connected = nw_path_get_status(path) != nw_path_status_unsatisfied }
        nw_path_monitor_start(it)
    }
}

fun watchConnection() {
    monitor
    PlatformScreens.hasConnection = { connected }
}
