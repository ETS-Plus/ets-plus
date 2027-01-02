package app.etsprivate.transport

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import app.etsprivate.compat.Calendar
import app.etsprivate.compat.Date
import app.etsprivate.compat.Locale
import app.etsprivate.compat.SimpleDateFormat
import app.etsprivate.ets.ClassWeekPicker
import app.etsprivate.ets.TodayGlyph
import app.etsprivate.ets.warmMonthActivities
import app.etsprivate.res.R
import app.etsprivate.res.stringResource
import app.etsprivate.ui.AppBottomSheet
import app.etsprivate.ui.Clock
import app.etsprivate.ui.bleed
import app.etsprivate.ui.platform.platformContext
import app.etsprivate.ui.theme.AppShapes
import app.etsprivate.ui.theme.Spacing
import app.etsprivate.time.localDateTimeOf
import app.etsprivate.time.startOfDay
import app.etsprivate.time.pickerMillis
import app.etsprivate.time.pickedDay
import app.etsprivate.ui.dayLabel
import app.etsprivate.ets.signetsMinute

private enum class TripWhen { NOW, LEAVE, ARRIVE }

@Composable
fun tripTimeLabel(time: TripTime): String {
    if (time.isNow) return stringResource(R.string.transit_leave_now)
    val context = platformContext()
    val format = SimpleDateFormat(Clock.withTime(context, "EEE d MMM, HH:mm"), Locale.getDefault())
    val text = format.format(Date(time.at!! * 1000))
    return stringResource(if (time.arriving) R.string.transit_arrive_at else R.string.transit_depart_at, text)
}

private val classStartFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale("en"))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripTimeSheet(current: TripTime, onDismiss: () -> Unit, onPick: (TripTime) -> Unit) {
    val context = platformContext()
    val start = remember { Calendar.getInstance().apply { current.at?.let { timeInMillis = it * 1000 } } }
    var mode by remember {
        mutableStateOf(
            when {
                current.isNow -> TripWhen.NOW
                current.arriving -> TripWhen.ARRIVE
                else -> TripWhen.LEAVE
            },
        )
    }
    var day by remember { mutableStateOf(localDateTimeOf(start.timeInMillis).date) }
    var hour by remember { mutableIntStateOf(start.get(Calendar.HOUR_OF_DAY)) }
    var minute by remember { mutableIntStateOf(start.get(Calendar.MINUTE)) }
    var pickingDate by remember { mutableStateOf(false) }
    var pickingTime by remember { mutableStateOf(false) }
    var pickingClass by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { warmMonthActivities(context) }

    fun chosen(): TripTime {
        if (mode == TripWhen.NOW) return TripTime()
        val at = Calendar.getInstance().apply {
            timeInMillis = startOfDay(day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
        }
        return TripTime(at.timeInMillis / 1000, arriving = mode == TripWhen.ARRIVE)
    }

    val closeSheet = remember { arrayOfNulls<(() -> Unit) -> Unit>(1) }

    AppBottomSheet(
        title = stringResource(R.string.transit_trip_time),
        onDismissRequest = onDismiss,
        confirmLabel = stringResource(R.string.transit_use_this_time),
        onConfirm = { onPick(chosen()) },
        dismissLabel = stringResource(R.string.action_cancel),
    ) { close ->
        closeSheet[0] = close
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            TripWhen.entries.forEachIndexed { index, option ->
                SegmentedButton(
                    selected = mode == option,
                    onClick = { mode = option },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = TripWhen.entries.size),
                ) {
                    Text(
                        stringResource(
                            when (option) {
                                TripWhen.NOW -> R.string.transit_now
                                TripWhen.LEAVE -> R.string.transit_departing
                                TripWhen.ARRIVE -> R.string.transit_arriving
                            },
                        ),
                    )
                }
            }
        }
        val enabled = mode != TripWhen.NOW
        Row(modifier = Modifier.fillMaxWidth().padding(top = Spacing.default), horizontalArrangement = Arrangement.spacedBy(Spacing.default)) {
            OutlinedButton(onClick = { pickingDate = true }, enabled = enabled, modifier = Modifier.weight(1f)) {
                Icon(Icons.Outlined.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(dayLabel(day, "EEE d MMM"), modifier = Modifier.padding(start = Spacing.half))
            }
            OutlinedButton(onClick = { pickingTime = true }, enabled = enabled, modifier = Modifier.weight(1f)) {
                Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(
                    "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}",
                    modifier = Modifier.padding(start = Spacing.half),
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(top = Spacing.oneHalf))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .bleed(Spacing.half)
                .clip(AppShapes.small)
                .clickable { pickingClass = true }
                .padding(horizontal = Spacing.half, vertical = Spacing.oneHalf),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.School, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Text(stringResource(R.string.transit_for_a_class), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(start = Spacing.default))
            Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    if (pickingDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = pickerMillis(day))
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { day = pickedDay(it) }
                    if (mode == TripWhen.NOW) mode = TripWhen.LEAVE
                    pickingDate = false
                }) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = { TextButton(onClick = { pickingDate = false }) { Text(stringResource(R.string.action_cancel)) } },
        ) {
            DatePicker(state = state)
        }
    }

    if (pickingTime) {
        val state = rememberTimePickerState(initialHour = hour, initialMinute = minute, is24Hour = Clock.is24(context))
        TimePickerDialog(
            onDismissRequest = { pickingTime = false },
            title = { Text(stringResource(R.string.transit_pick_time)) },
            confirmButton = {
                TextButton(onClick = {
                    hour = state.hour
                    minute = state.minute
                    if (mode == TripWhen.NOW) mode = TripWhen.LEAVE
                    pickingTime = false
                }) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = { TextButton(onClick = { pickingTime = false }) { Text(stringResource(R.string.action_cancel)) } },
        ) {
            TimePicker(state = state)
        }
    }

    if (pickingClass) {
        var weekAnchor by remember { mutableStateOf(Calendar.getInstance()) }
        AppBottomSheet(
            title = stringResource(R.string.transit_for_a_class),
            onDismissRequest = { pickingClass = false },
            titleAction = {
                IconButton(onClick = { weekAnchor = Calendar.getInstance() }) {
                    TodayGlyph(Calendar.getInstance().get(Calendar.DAY_OF_MONTH))
                }
            },
        ) { close ->
            ClassWeekPicker(anchor = weekAnchor, onAnchorChange = { weekAnchor = it }) { activity ->
                val startsAt = runCatching { classStartFormat.parse(activity.start.signetsMinute()) }.getOrNull()
                if (startsAt != null) {
                    close {}
                    val picked = TripTime(startsAt.time / 1000, arriving = true)
                    closeSheet[0]?.invoke { onPick(picked) } ?: onPick(picked)
                }
            }
        }
    }
}
