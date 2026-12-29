package app.etsprivate

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.etsprivate.mail.ComposeDraft
import app.etsprivate.settings.AppThemeMode

object AppShell {
    var theme by mutableStateOf(AppThemeMode.APP_DEFAULT)
    var onThemeChange: (AppThemeMode) -> Unit = {}
    var onDestinationsChange: (List<NavDestination>) -> Unit = {}

    var pendingMail by mutableStateOf<NotificationTarget?>(null)

    var pendingShare by mutableStateOf<ComposeDraft?>(null)
    var pendingCourse by mutableStateOf<String?>(null)
    var pendingEvaluation by mutableStateOf<String?>(null)
}
