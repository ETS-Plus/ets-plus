package app.etsprivate.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.etsprivate.ui.theme.Spacing
import kotlinx.coroutines.delay
import app.etsprivate.ui.theme.AppShapes

val GroupGap: Dp = 2.dp

private val OuterCorner = 24.dp
private val InnerCorner = 4.dp

val GroupMargin: Dp = 16.dp

fun groupShape(index: Int, count: Int): Shape {
    val top = if (index == 0) OuterCorner else InnerCorner
    val bottom = if (index == count - 1) OuterCorner else InnerCorner
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

private val isDark: Boolean @Composable get() = MaterialTheme.colorScheme.surface.luminance() < 0.5f

val pageColor: Color
    @Composable get() = MaterialTheme.colorScheme.surface

val groupColor: Color
    @Composable get() = if (isDark) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerLowest

@Composable
fun ExpressivePage(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {},
    scroll: ScrollState? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current

    val section = true

    val titleHeight = with(density) { SectionTitleHeight.roundToPx() }
    val state = scroll ?: rememberScrollState(initial = if (section) titleHeight else 0)

    fun progress() = (state.value.toFloat() / titleHeight).coerceIn(0f, 1f)

    if (section) {
        androidx.compose.runtime.LaunchedEffect(state) {
            snapshotFlow { state.isScrollInProgress }.collect { scrolling ->
                val at = state.value
                if (!scrolling && at in 1 until titleHeight) {
                    state.animateScrollTo(if (at < titleHeight / 2) 0 else titleHeight)
                }
            }
        }
    }
    Column(modifier = Modifier.fillMaxSize().background(pageColor)) {
        if (section) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = Spacing.quarter, end = Spacing.half),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onBack != null) RoundBackButton(onBack)
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,

                    modifier = Modifier.weight(1f).padding(start = if (onBack != null) Spacing.half else Spacing.default).graphicsLayer {
                        val shown = ((progress() - 0.6f) / 0.4f).coerceIn(0f, 1f)
                        alpha = shown
                        translationY = (1f - shown) * 12.dp.toPx()
                    },
                )
                actions()
            }
        }
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val least = if (section) maxHeight + with(density) { titleHeight.toDp() } else 0.dp
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(state)
                    .heightIn(min = least)
                    .padding(bottom = Spacing.double),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (section) Modifier.height(SectionTitleHeight) else Modifier)
                        .padding(start = GroupMargin + Spacing.default, end = GroupMargin, top = if (section) Spacing.half else 48.dp, bottom = if (section) 0.dp else 28.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        title,
                        style = if (section) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.displaySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,

                        modifier = Modifier.graphicsLayer {
                            val p = progress()
                            val scale = 1f - 0.3f * p
                            scaleX = scale
                            scaleY = scale
                            transformOrigin = TransformOrigin(0f, 0.5f)
                            alpha = (1f - p / 0.7f).coerceIn(0f, 1f)
                        },
                    )
                }
                content()
            }
        }
    }
}

val SectionTitleHeight: Dp = 96.dp

@Composable
fun rememberSectionScroll(): ScrollState {
    val px = with(LocalDensity.current) { SectionTitleHeight.roundToPx() }
    return rememberScrollState(initial = px)
}

class GroupScope internal constructor() {
    val rows = mutableListOf<@Composable (Shape) -> Unit>()

    fun row(content: @Composable (Shape) -> Unit) {
        rows += content
    }
}

@Composable
fun SettingsGroup(
    header: String? = null,
    footer: String? = null,
    build: GroupScope.() -> Unit,
) {
    val scope = GroupScope().apply(build)
    if (header != null) GroupHeader(header)
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = GroupMargin),
        verticalArrangement = Arrangement.spacedBy(GroupGap),
    ) {
        scope.rows.forEachIndexed { index, row -> row(groupShape(index, scope.rows.size)) }
    }
    if (footer != null) GroupFooter(footer)
    Box(modifier = Modifier.padding(bottom = if (footer == null) 20.dp else Spacing.default))
}

@Composable
fun RoundedGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = GroupMargin)
            .clip(AppShapes.card),
        verticalArrangement = Arrangement.spacedBy(GroupGap),
        content = content,
    )
}

@Composable
fun GroupHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = GroupMargin + Spacing.oneHalf, end = GroupMargin + Spacing.oneHalf, top = Spacing.quarter, bottom = Spacing.half),
    )
}

@Composable
fun GroupFooter(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = GroupMargin + Spacing.oneHalf, end = GroupMargin + Spacing.oneHalf, top = Spacing.half),
    )
}

sealed interface Trailing {
    data object Chevron : Trailing
    data class Toggle(val checked: Boolean, val onChange: (Boolean) -> Unit) : Trailing
    data class Radio(val selected: Boolean) : Trailing
    data class Custom(val content: @Composable () -> Unit) : Trailing
    data object None : Trailing
}

@Composable
fun SettingsItem(
    shape: Shape,
    title: String,
    summary: String? = null,
    icon: ImageVector? = null,

    iconColor: Color? = null,
    trailing: Trailing = Trailing.None,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    badge: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val tap: (() -> Unit)? = when {
        !enabled -> null
        trailing is Trailing.Toggle -> ({
            haptic.performHapticFeedback(
                if (!trailing.checked) HapticFeedbackType.ToggleOn
                else HapticFeedbackType.ToggleOff,
            )
            trailing.onChange(!trailing.checked)
        })
        else -> onClick
    }
    val content = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(groupColor)
            .pointedAt(title)
            .then(if (tap != null) Modifier.clickable(onClick = tap) else Modifier)
            .heightIn(min = if (summary != null) 72.dp else 56.dp)
            .padding(horizontal = Spacing.oneHalf, vertical = Spacing.default),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            val glyph: @Composable () -> Unit = {
                if (iconColor != null) {
                    Box(
                        modifier = Modifier.size(40.dp).clip(CircleShape).background(iconColor),
                        contentAlignment = Alignment.Center,
                    ) { Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp)) }
                } else {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
                }
            }
            if (!badge) {
                glyph()
            } else if (iconColor != null) {
                Box {
                    glyph()
                    NoticeDot(
                        Modifier
                            .offset(x = 28.dp, y = 0.dp)
                            .border(2.dp, groupColor, CircleShape)
                            .padding(2.dp),
                    )
                }
            } else {
                WithNoticeDot(true) { glyph() }
            }
            Box(modifier = Modifier.size(16.dp))
        }
        if (trailing is Trailing.Radio) {
            RadioButton(selected = trailing.selected, onClick = tap, enabled = enabled)
            Box(modifier = Modifier.size(8.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = content)
            if (summary != null) {
                Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        when (trailing) {
            Trailing.Chevron -> Icon(
                Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            is Trailing.Toggle -> {
                Box(modifier = Modifier.size(12.dp))
                ExpressiveSwitch(trailing.checked, trailing.onChange, enabled)
            }
            is Trailing.Custom -> trailing.content()
            else -> Unit
        }
    }
}

@Composable
fun ExpressiveSwitch(checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    val haptic = LocalHapticFeedback.current
    Switch(
        checked = checked,
        onCheckedChange = { on ->
            haptic.performHapticFeedback(
                if (on) HapticFeedbackType.ToggleOn
                else HapticFeedbackType.ToggleOff,
            )
            onChange(on)
        },
        enabled = enabled,

        colors = SwitchDefaults.colors(checkedIconColor = MaterialTheme.colorScheme.primary),
        thumbContent = {
            Icon(
                if (checked) Icons.Outlined.Check else Icons.Outlined.Close,
                contentDescription = null,
                modifier = Modifier.size(SwitchDefaults.IconSize),
            )
        },
    )
}

val IconColors = listOf(
    Color(0xFF4F7BD9), Color(0xFF2E9C6A), Color(0xFFD9822B), Color(0xFF8E5BD0),
    Color(0xFFD14B6E), Color(0xFF2B95B8), Color(0xFF7A8B2E), Color(0xFFB0654A),
)

object PointedSetting {
    var title by mutableStateOf<String?>(null)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.pointedAt(title: String): Modifier {
    val pointed = PointedSetting.title == title
    val requester = remember { BringIntoViewRequester() }
    var lit by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(pointed) {
        if (!pointed) return@LaunchedEffect

        delay(250)
        requester.bringIntoView()
        lit = true
        delay(1_600)
        lit = false
    }
    val wash by animateColorAsState(
        if (lit) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f) else Color.Transparent,
        animationSpec = tween(400),
        label = "pointed-setting",
    )
    return this
        .bringIntoViewRequester(requester)
        .drawBehind { drawRect(wash) }
}

object Immersive {
    var hideBottomBar by mutableStateOf(false)

    var lightStatusBar by mutableStateOf<Boolean?>(null)
        private set

    private var statusBarOwner: Any? = null

    fun claimStatusBar(owner: Any, light: Boolean) {
        statusBarOwner = owner
        lightStatusBar = light
    }

    fun releaseStatusBar(owner: Any) {
        if (statusBarOwner !== owner) return
        statusBarOwner = null
        lightStatusBar = null
    }

    var snackbarLift by mutableStateOf(0.dp)
}

@Composable
fun FullScreenDialog(onDismissRequest: () -> Unit, content: @Composable () -> Unit) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = fullPageDialogProperties(),
    ) {
        DialogBarsAppearance(light = !isDark)
        RespectHaptics { content() }

        SnackbarsOver(above = false)
    }
}

@Composable
fun NoticeDot(modifier: Modifier = Modifier) {
    Box(modifier.size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
}

@Composable
fun WithNoticeDot(shown: Boolean, content: @Composable () -> Unit) {
    Box {
        content()
        if (shown) NoticeDot(Modifier.align(Alignment.TopEnd).offset(x = 1.dp, y = 2.dp))
    }
}

@Composable
fun RespectHaptics(content: @Composable () -> Unit) {
    val enabled = Haptics.enabled
    ViewHapticsEffect(enabled)
    val own = LocalHapticFeedback.current
    CompositionLocalProvider(
        LocalHapticFeedback provides if (enabled) own else Haptics.silent,
        content = content,
    )
}

expect fun fullPageDialogProperties(): DialogProperties

@Composable
expect fun DialogBarsAppearance(light: Boolean)

@Composable
expect fun ViewHapticsEffect(enabled: Boolean)
