package app.etsprivate.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import app.etsprivate.res.R
import app.etsprivate.res.stringResource

@Composable
fun MoreMenu(modifier: Modifier = Modifier, items: @Composable MoreMenuScope.() -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.action_more))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            MoreMenuScope { open = false }.items()
        }
    }
}

class MoreMenuScope(private val close: () -> Unit) {
    @Composable
    fun Item(label: String, icon: ImageVector? = null, color: Color = Color.Unspecified, onClick: () -> Unit) {
        DropdownMenuItem(
            text = { Text(label, color = color) },
            leadingIcon = icon?.let { { Icon(it, contentDescription = null, tint = if (color == Color.Unspecified) LocalContentColor.current else color) } },
            onClick = {
                close()
                onClick()
            },
        )
    }

    @Composable
    fun Divider() = HorizontalDivider()
}
