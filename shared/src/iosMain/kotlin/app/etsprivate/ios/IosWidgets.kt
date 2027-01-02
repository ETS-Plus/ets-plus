package app.etsprivate.ios

import app.etsprivate.platform.IosContext
import app.etsprivate.time.nowMillis
import app.etsprivate.transport.TransportSnapshot
import app.etsprivate.widget.WidgetSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private var departuresWrittenAt = 0L

fun writeWidgets() {
    WidgetSnapshot.write(IosContext)
    if (nowMillis() - departuresWrittenAt < 5 * 60_000) return
    departuresWrittenAt = nowMillis()
    CoroutineScope(Dispatchers.Main).launch { TransportSnapshot.write(IosContext) }
}

fun onWidgetsWritten(reload: () -> Unit) {
    WidgetSnapshot.onWritten = reload
}
