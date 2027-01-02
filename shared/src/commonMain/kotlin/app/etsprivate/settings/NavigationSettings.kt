package app.etsprivate.settings

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import app.etsprivate.AppShell
import app.etsprivate.NavDestination
import app.etsprivate.res.R
import app.etsprivate.res.stringResource
import app.etsprivate.ui.GroupFooter
import app.etsprivate.ui.GroupHeader
import app.etsprivate.ui.SettingsGroup
import app.etsprivate.ui.SettingsItem
import app.etsprivate.ui.Trailing
import app.etsprivate.ui.platform.platformContext
import app.etsprivate.ui.theme.Spacing

@Composable
internal fun NavigationSettings(pageScroll: ScrollState) {
    val context = platformContext()
    var rememberPages by remember { mutableStateOf(Settings.getRememberPages(context)) }
    var rememberMail by remember { mutableStateOf(Settings.getRememberMail(context)) }

    var startId by remember { mutableStateOf(Settings.getStartDestination(context)) }
    var chosen by remember { mutableStateOf(NavDestination.chosen(context)) }

    fun persist(next: List<NavDestination>) {
        chosen = next
        Settings.setNavDestinations(context, next.map { it.id })
        AppShell.onDestinationsChange(next)
    }

    val rest = NavDestination.CHOICES - chosen.toSet()
    val full = chosen.size >= NavDestination.MAX_CHOSEN

    GroupHeader(stringResource(R.string.settings_navigation_shown))
    ReorderableColumn(
        items = NavDestination.bar(chosen),
        key = { it.id },
        rowHeight = 56.dp,

        onOrder = { order -> persist(order.filter { it in chosen }) },
        scroll = pageScroll,
        movable = { it in chosen },
    ) { destination ->
        val starts = destination.id == (startId ?: NavDestination.ETS.id)
        SettingsItem(
            shape = RectangleShape,
            title = stringResource(destination.label),
            icon = destination.icon,
            trailing = Trailing.Custom {
                Row {
                    IconButton(onClick = { startId = destination.id; Settings.setStartDestination(context, destination.id) }) {
                        Icon(
                            if (starts) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = stringResource(R.string.settings_navigation_starts_here),
                            tint = if (starts) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        enabled = destination in chosen,
                        onClick = {
                            persist(chosen - destination)

                            if (startId == destination.id) {
                                startId = null
                                Settings.setStartDestination(context, "")
                            }
                        },
                    ) { Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.action_remove)) }
                }
            },
            modifier = Modifier.requiredHeight(56.dp),
        )
    }
    GroupFooter(stringResource(R.string.settings_hold_to_move))
    Box(modifier = Modifier.padding(bottom = Spacing.default))

    SettingsGroup(
        header = stringResource(R.string.settings_navigation_other),
        footer = if (full) stringResource(R.string.settings_navigation_full) else null,
    ) {
        rest.forEach { destination ->
            row {
                SettingsItem(
                    it, title = stringResource(destination.label), icon = destination.icon, enabled = !full,
                    trailing = Trailing.Custom {
                        Icon(Icons.Outlined.Add, contentDescription = null, tint = if (full) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary)
                    },
                    onClick = { persist(chosen + destination) },
                )
            }
        }
    }

    SettingsGroup(header = stringResource(R.string.settings_navigation_returning)) {
        row {
            SettingsItem(
                it, title = stringResource(R.string.settings_remember_pages),
                trailing = Trailing.Toggle(rememberPages) { on -> rememberPages = on; Settings.setRememberPages(context, on) },
            )
        }

        row {
            SettingsItem(
                it, title = stringResource(R.string.settings_remember_mail), enabled = !rememberPages,
                trailing = Trailing.Toggle(rememberPages || rememberMail) { on -> rememberMail = on; Settings.setRememberMail(context, on) },
            )
        }
    }
}
