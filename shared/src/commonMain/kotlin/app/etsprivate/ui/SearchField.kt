package app.etsprivate.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import app.etsprivate.res.R
import app.etsprivate.res.stringResource
import app.etsprivate.ui.theme.Spacing

@Composable
fun PlainField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = color),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        decorationBox = { field ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) {
                    Text(hint, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
                field()
            }
        },
        modifier = modifier,
    )
}

@Composable
fun ClearButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) { Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.action_clear)) }
}

@Composable
fun BackButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.action_back)) }
}

@Composable
fun SearchPill(query: String, onQuery: (String) -> Unit, hint: String, onBack: () -> Unit, field: Modifier = Modifier) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = Spacing.oneHalf, end = Spacing.oneHalf, top = 20.dp, bottom = Spacing.half)
            .height(48.dp).clip(CircleShape).background(groupColor).padding(horizontal = Spacing.quarter),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BackButton(onBack)
        PlainField(query, onQuery, hint, field.weight(1f))
        if (query.isNotEmpty()) ClearButton { onQuery("") }
    }
}

@Composable
fun SearchPage(
    hint: String,
    onDismiss: () -> Unit,

    typeAtOnce: Boolean = true,
    content: @Composable (typed: String) -> Unit,
) {
    var typed by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (typeAtOnce) focus.requestFocus() }
    FullScreenDialog(onDismissRequest = onDismiss) {
        Surface(modifier = Modifier.fillMaxSize(), color = pageColor) {
            Column(modifier = Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.quarter, vertical = Spacing.half), verticalAlignment = Alignment.CenterVertically) {
                    BackButton(onDismiss)
                    PlainField(typed, { typed = it }, hint, Modifier.weight(1f).padding(horizontal = Spacing.half).focusRequester(focus))
                    if (typed.isNotEmpty()) ClearButton { typed = "" }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                content(typed.trim())
            }
        }
    }
}
