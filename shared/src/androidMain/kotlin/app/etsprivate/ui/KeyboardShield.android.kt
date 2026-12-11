package app.etsprivate.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

@Composable
actual fun KeyboardShieldEffect(shielding: Boolean) {
    val sheetLayout = LocalView.current.parent as? android.view.View
    val shield = remember(sheetLayout) { sheetLayout?.let { KeyboardShield(it) } }
    SideEffect { shield?.shielding = shielding }
}

private class KeyboardShield(private val layout: android.view.View) {
    private var installed = false

    var shielding: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            if (value && !installed) install()
            androidx.core.view.ViewCompat.requestApplyInsets(layout)
        }

    private fun install() {
        installed = true
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(layout) { _, insets ->
            val keyboardUp = insets.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime())
            if (!shielding && !keyboardUp) {
                uninstall()
                insets
            } else {
                androidx.core.view.WindowInsetsCompat.Builder(insets)
                    .setInsets(androidx.core.view.WindowInsetsCompat.Type.ime(), androidx.core.graphics.Insets.NONE)
                    .setVisible(androidx.core.view.WindowInsetsCompat.Type.ime(), false)
                    .build()
            }
        }
        androidx.core.view.ViewCompat.setWindowInsetsAnimationCallback(
            layout,
            object : androidx.core.view.WindowInsetsAnimationCompat.Callback(
                androidx.core.view.WindowInsetsAnimationCompat.Callback.DISPATCH_MODE_STOP,
            ) {
                override fun onProgress(
                    insets: androidx.core.view.WindowInsetsCompat,
                    running: MutableList<androidx.core.view.WindowInsetsAnimationCompat>,
                ) = insets
            },
        )
    }

    private fun uninstall() {
        installed = false
        layout.post {
            if (installed) return@post
            androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(layout, null)
            androidx.core.view.ViewCompat.setWindowInsetsAnimationCallback(layout, null)
            androidx.core.view.ViewCompat.requestApplyInsets(layout)
        }
    }
}
