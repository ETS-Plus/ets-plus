package app.etsprivate.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

object Haptics {
    var enabled by androidx.compose.runtime.mutableStateOf(true)

    val silent = object : androidx.compose.ui.hapticfeedback.HapticFeedback {
        override fun performHapticFeedback(hapticFeedbackType: androidx.compose.ui.hapticfeedback.HapticFeedbackType) = Unit
    }
}
