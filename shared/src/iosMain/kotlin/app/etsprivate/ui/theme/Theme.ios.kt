package app.etsprivate.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable

@Composable
actual fun dynamicColorScheme(dark: Boolean): ColorScheme? = null

@Composable
actual fun SystemBarsAppearance(lightStatusBar: Boolean, lightNavigationBar: Boolean) {
    IosBars.light = lightStatusBar
}

object IosBars {
    var listener: ((Boolean) -> Unit)? = null

    var light: Boolean = true
        set(value) {
            if (field == value) return
            field = value
            listener?.invoke(value)
        }
}
