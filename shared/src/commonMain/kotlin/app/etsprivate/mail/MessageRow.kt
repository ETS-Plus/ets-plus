package app.etsprivate.mail

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.etsprivate.compat.Calendar
import app.etsprivate.compat.Date
import app.etsprivate.compat.Locale
import app.etsprivate.compat.SimpleDateFormat
import app.etsprivate.res.R
import app.etsprivate.res.stringResource
import app.etsprivate.settings.MailSwipeAction
import app.etsprivate.ui.Clock
import app.etsprivate.ui.LoadingSpinner
import app.etsprivate.ui.groupColor
import app.etsprivate.ui.inShape
import app.etsprivate.ui.platform.platformContext
import app.etsprivate.ui.theme.Spacing
import kotlin.math.abs
import kotlinx.coroutines.flow.first

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessageRow(
    modifier: Modifier = Modifier,
    message: MailMessage,

    role: MailFolderRole,
    swipeEnabled: Boolean,
    leftAction: MailSwipeAction,
    rightAction: MailSwipeAction,
    selected: Boolean,
    highlighted: Boolean,

    busy: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onAction: (MailSwipeAction) -> Unit,
    onStar: () -> Unit,
    highlight: String?,
) {
    if (!swipeEnabled || busy) {
        MessageRowContent(message, selected, highlighted, busy, onClick, onLongClick, onStar, highlight, modifier)
        return
    }

    val latestOnAction = rememberUpdatedState(onAction)

    val dismissState = rememberSwipeToDismissBoxState(confirmValueChange = { it == SwipeToDismissBoxValue.Settled })
    var width by remember { mutableIntStateOf(0) }
    val leftNow = rememberUpdatedState(leftAction)
    val rightNow = rememberUpdatedState(rightAction)

    val haptic = LocalHapticFeedback.current
    var pressed by remember { mutableStateOf(false) }
    var armed by remember { mutableStateOf(false) }
    LaunchedEffect(dismissState, width) {
        snapshotFlow {
            val offset = runCatching { dismissState.requireOffset() }.getOrDefault(0f)
            pressed && width > 0 && abs(offset) >= width * SWIPE_ACTS_AT
        }.collect { now ->
            if (now != armed) {
                if (pressed) {
                    haptic.performHapticFeedback(
                        if (now) HapticFeedbackType.GestureThresholdActivate
                        else HapticFeedbackType.SegmentTick,
                    )
                }
                armed = now
            }
        }
    }
    SwipeToDismissBox(
        modifier = modifier
            .onSizeChanged { width = it.width }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                    } while (event.changes.any { it.pressed })
                    pressed = false

                    val offset = runCatching { dismissState.requireOffset() }.getOrDefault(0f)
                    if (width > 0 && abs(offset) >= width * SWIPE_ACTS_AT) {
                        val action = if (offset > 0) rightNow.value else leftNow.value
                        if (action != MailSwipeAction.NONE) latestOnAction.value(action)
                    }
                }
            },
        state = dismissState,
        enableDismissFromStartToEnd = rightAction != MailSwipeAction.NONE,
        enableDismissFromEndToStart = leftAction != MailSwipeAction.NONE,
        backgroundContent = {
            if (dismissState.dismissDirection != SwipeToDismissBoxValue.Settled) {
                val action = if (dismissState.dismissDirection == SwipeToDismissBoxValue.StartToEnd) rightAction else leftAction
                SwipeActionBackground(action, role, dismissState.dismissDirection, armed)
            }
        },
    ) {
        MessageRowContent(message, selected, highlighted, busy, onClick, onLongClick, onStar, highlight)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeActionBackground(action: MailSwipeAction, role: MailFolderRole, direction: SwipeToDismissBoxValue, armed: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val (color, icon) = when (action) {
        MailSwipeAction.ARCHIVE -> colors.primaryContainer to archiveAction(role).first
        MailSwipeAction.DELETE -> colors.errorContainer to Icons.Outlined.Delete
        MailSwipeAction.TOGGLE_READ -> colors.secondaryContainer to Icons.Outlined.MarkEmailRead
        MailSwipeAction.NONE -> Color.Transparent to Icons.Outlined.MarkEmailUnread
    }
    Box(
        modifier = Modifier.fillMaxSize().background(color).padding(horizontal = Spacing.triple),
        contentAlignment = if (direction == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd,
    ) {
        val scale by animateFloatAsState(
            if (armed) 1f else 0.75f,
            animationSpec = spring(dampingRatio = 0.5f, stiffness = 600f),
            label = "swipe-armed",
        )

        Icon(icon, contentDescription = null, tint = contentColorFor(color), modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale })
    }
}

private const val SWIPE_ACTS_AT = 0.35f

@Composable
private fun MessageRowContent(
    message: MailMessage,
    selected: Boolean,
    highlighted: Boolean,
    busy: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onStar: () -> Unit,
    highlight: String?,
    modifier: Modifier = Modifier,
) {
    val appLocale = Locale.getDefault()

    val surface = groupColor
    val background by animateColorAsState(
        targetValue = when {
            highlighted -> MaterialTheme.colorScheme.primary.copy(alpha = 0.14f).compositeOver(surface)
            selected -> MaterialTheme.colorScheme.secondaryContainer
            else -> surface
        },
        animationSpec = tween(if (highlighted) 150 else 700),
        label = "message-row-highlight",
    )
    val context = platformContext()
    val sender = OwnName.seenSender(context, message).ifBlank { stringResource(R.string.mail_unknown_sender) }
    val unread = !message.isRead

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(background)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .height(IntrinsicSize.Min)
            .padding(start = Spacing.oneHalf, end = Spacing.quarter, top = Spacing.oneHalf, bottom = Spacing.half),
        verticalAlignment = Alignment.Top,
    ) {
        Box(modifier = Modifier.clip(CircleShape).clickable(onClick = onLongClick)) {
            if (selected) {
                Box(
                    modifier = Modifier.size(40.dp).background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
                }
            } else {
                SenderAvatar(sender, size = 40.dp, endPadding = 0.dp)
            }
        }

        val strong = if (unread) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
        val weight = if (unread) FontWeight.Bold else FontWeight.Normal
        Column(modifier = Modifier.weight(1f).padding(start = Spacing.oneHalf)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    searchHighlight(sender, highlight),
                    style = MaterialTheme.typography.bodyLarge,
                    color = strong,
                    fontWeight = weight,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (message.hasAttachment) {
                    Icon(
                        Icons.Outlined.AttachFile,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = Spacing.half).size(16.dp),
                    )
                }
            }
            Text(
                searchHighlight(message.subject, highlight),
                style = MaterialTheme.typography.bodyMedium,
                color = strong,
                fontWeight = weight,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
            if (message.preview.isNotBlank()) {
                Text(
                    searchHighlight(message.preview, highlight),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxHeight().padding(start = Spacing.half),
        ) {
            if (busy) {
                LoadingSpinner(Modifier.padding(end = Spacing.default), size = 16.dp)
            } else if (message.date > 0) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = Spacing.default)) {
                    Text(
                        remember(message.date, appLocale) { mailTime(message.date, appLocale, Clock.pattern(context)) },
                        style = MaterialTheme.typography.labelMedium,
                        color = strong,
                        fontWeight = weight,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onStar),
                contentAlignment = Alignment.Center,
            ) {
                StarIcon(message.isStarred, Modifier.size(22.dp))
            }
        }
    }
}

@Composable
fun StarIcon(starred: Boolean, modifier: Modifier = Modifier) = Icon(
    if (starred) Icons.Filled.Star else Icons.Outlined.StarBorder,
    contentDescription = stringResource(if (starred) R.string.mail_unstar else R.string.mail_star),
    tint = if (starred) Color(0xFFF4B400) else MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = modifier,
)

fun searchHighlight(text: String, needle: String?): AnnotatedString {
    if (needle.isNullOrBlank()) return AnnotatedString(text)
    val lower = text.lowercase()
    val n = needle.lowercase()
    return buildAnnotatedString {
        var i = 0
        while (true) {
            val j = lower.indexOf(n, i)
            if (j < 0) { append(text.substring(i)); break }
            append(text.substring(i, j))
            pushStyle(SpanStyle(background = Color(0xFFFDD663), color = Color(0xFF1F1F1F)))
            append(text.substring(j, j + n.length))
            pop()
            i = j + n.length
        }
    }
}

fun mailTime(millis: Long, locale: Locale, clockPattern: String, yesterday: String? = null): String {
    val then = Calendar.getInstance().apply { timeInMillis = millis }
    val now = Calendar.getInstance()
    val before = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
    fun on(day: Calendar) = then.get(Calendar.YEAR) == day.get(Calendar.YEAR) && then.get(Calendar.DAY_OF_YEAR) == day.get(Calendar.DAY_OF_YEAR)
    if (yesterday != null && on(before)) return yesterday
    val pattern = when {
        on(now) -> clockPattern
        then.get(Calendar.YEAR) == now.get(Calendar.YEAR) -> "d MMM"
        else -> "d MMM yyyy"
    }
    return SimpleDateFormat(pattern, locale).format(Date(millis))
}

private val AvatarColors = listOf(
    0xFF1A73E8, 0xFFD93025, 0xFF188038, 0xFFE37400, 0xFF9334E6, 0xFF007B83, 0xFFC5221F, 0xFF12A4AF, 0xFFE52592, 0xFF5F6368,
).map { Color(it) }

@Composable
fun SenderAvatar(name: String, size: Dp = 48.dp, endPadding: Dp = Spacing.oneHalf) {
    Box(
        modifier = Modifier
            .padding(end = endPadding)
            .size(size)
            .clip(CircleShape)
            .background(AvatarColors[(name.lowercase().hashCode() and 0x7fffffff) % AvatarColors.size]),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            avatarInitials(name),
            style = MaterialTheme.typography.titleMedium.inShape(),
            color = Color.White,
        )
    }
}
