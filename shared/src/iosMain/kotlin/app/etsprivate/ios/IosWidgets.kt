package app.etsprivate.ios

import app.etsprivate.platform.IosContext
import app.etsprivate.widget.WidgetSnapshot

fun writeWidgets() = WidgetSnapshot.write(IosContext)

fun onWidgetsWritten(reload: () -> Unit) {
    WidgetSnapshot.onWritten = reload
}
