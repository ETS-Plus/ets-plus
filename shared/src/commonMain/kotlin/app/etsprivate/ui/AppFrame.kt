package app.etsprivate.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.etsprivate.ets.Notices
import app.etsprivate.settings.AppThemeMode
import app.etsprivate.settings.Settings
import app.etsprivate.ui.platform.platformContext
import app.etsprivate.ui.theme.EtsPrivateTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Composable
fun AppLook(theme: AppThemeMode, content: @Composable () -> Unit) {
    val context = platformContext()
    EtsPrivateTheme(mode = theme) {
        remember { Haptics.enabled = Settings.getVibrations(context) }
        RespectHaptics(content)
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) CoroutineScope(Dispatchers.Default).launch { Notices.refresh(context) }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
}

class BarButton(val label: String, val icon: ImageVector, val selected: Boolean, val notice: Boolean = false, val onClick: () -> Unit)

@Composable
fun AppFrame(buttons: List<BarButton>, content: @Composable (PaddingValues) -> Unit) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,

        snackbarHost = {
            if (!SnackbarLayer.covered) {
                Box(modifier = Modifier.padding(bottom = Immersive.snackbarLift)) { AppSnackbarHost() }
            }
        },
        bottomBar = {
            if (!Immersive.hideBottomBar) NavigationBar {
                buttons.forEach { button ->
                    NavigationBarItem(
                        selected = button.selected,
                        onClick = button.onClick,
                        icon = { WithNoticeDot(button.notice) { BarIcon(button.icon, button.selected) } },

                        label = { Text(button.label, textAlign = TextAlign.Center, maxLines = 2, lineHeight = 14.sp) },
                    )
                }
            }
        },
        content = content,
    )
}
