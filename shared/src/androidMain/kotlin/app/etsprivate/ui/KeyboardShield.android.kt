package app.etsprivate.ui

import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsAnimationCompat
import androidx.core.view.WindowInsetsCompat

@Composable
actual fun KeyboardShieldEffect(shielding: Boolean) {
    val sheetLayout = LocalView.current.parent as? View
    val shield = remember(sheetLayout) { sheetLayout?.let { KeyboardShield(it) } }
    SideEffect { shield?.shielding = shielding }
}

private class KeyboardShield(private val layout: View) {
    private var installed = false

    var shielding: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            if (value && !installed) install()
            ViewCompat.requestApplyInsets(layout)
        }

    private fun install() {
        installed = true
        ViewCompat.setOnApplyWindowInsetsListener(layout) { _, insets ->
            val keyboardUp = insets.isVisible(WindowInsetsCompat.Type.ime())
            if (!shielding && !keyboardUp) {
                uninstall()
                insets
            } else {
                WindowInsetsCompat.Builder(insets)
                    .setInsets(WindowInsetsCompat.Type.ime(), Insets.NONE)
                    .setVisible(WindowInsetsCompat.Type.ime(), false)
                    .build()
            }
        }
        ViewCompat.setWindowInsetsAnimationCallback(
            layout,
            object : WindowInsetsAnimationCompat.Callback(
                WindowInsetsAnimationCompat.Callback.DISPATCH_MODE_STOP,
            ) {
                override fun onProgress(
                    insets: WindowInsetsCompat,
                    running: MutableList<WindowInsetsAnimationCompat>,
                ) = insets
            },
        )
    }

    private fun uninstall() {
        installed = false
        layout.post {
            if (installed) return@post
            ViewCompat.setOnApplyWindowInsetsListener(layout, null)
            ViewCompat.setWindowInsetsAnimationCallback(layout, null)
            ViewCompat.requestApplyInsets(layout)
        }
    }
}
