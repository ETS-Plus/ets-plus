package app.etsprivate.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.window.DialogProperties
import app.etsprivate.ui.theme.IosBars

actual fun fullPageDialogProperties() = DialogProperties(usePlatformDefaultWidth = false)

@Composable
actual fun DialogBarsAppearance(light: Boolean) {
    IosBars.light = light
}

@Composable
actual fun ViewHapticsEffect(enabled: Boolean) = Unit
