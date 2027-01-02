package app.etsprivate.ets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.etsprivate.cache.TextCache
import app.etsprivate.cache.MemoryCache
import app.etsprivate.compat.Calendar
import app.etsprivate.compat.Locale
import app.etsprivate.compat.time.DateTimeFormatter
import app.etsprivate.compat.time.TextStyle
import app.etsprivate.compat.time.WeekFields
import app.etsprivate.compat.time.YearMonth
import app.etsprivate.json.JSONArray
import app.etsprivate.platform.PlatformContext
import app.etsprivate.res.R
import app.etsprivate.res.stringResource
import app.etsprivate.ui.Clock
import app.etsprivate.ui.ConfirmDialog
import app.etsprivate.ui.ExpressiveSwitch
import app.etsprivate.ui.FullScreenDialog
import app.etsprivate.ui.GroupGap
import app.etsprivate.ui.dayLabel
import app.etsprivate.ui.groupColor
import app.etsprivate.ui.groupShape
import app.etsprivate.ui.pageColor
import app.etsprivate.ui.platform.platformContext
import app.etsprivate.ui.theme.AppShapes
import app.etsprivate.ui.theme.Spacing
import app.etsprivate.widget.WidgetData
import kotlinx.datetime.LocalDate

@Composable
private fun FormCard(
    shape: Shape,
    onClick: (() -> Unit)?,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(shape).background(groupColor)
            .then(if (onClick == null) Modifier else Modifier.clickable(onClick = onClick))
            .heightIn(min = 64.dp).padding(horizontal = 20.dp, vertical = Spacing.default),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
private fun TimePill(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier.clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .clickable(onClick = onClick).padding(vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
    }
}

private fun lengthLabel(minutes: Int): String =
    if (minutes < 60) "$minutes min" else if (minutes % 60 == 0) "${minutes / 60} h" else "${minutes / 60} h ${minutes % 60}"

@Composable
fun ExtraDateSheet(existing: GradeDates.Extra?, hour: HeldHour? = null, onDone: () -> Unit) {
    val context = platformContext()
    var removing by remember { mutableStateOf(false) }
    val sessions = remember { WidgetData.school(context)?.sessions.orEmpty() }
    FullScreenDialog(onDismissRequest = onDone) {
        DateForm(
            title = stringResource(if (existing == null) R.string.calendar_new_date else R.string.grades_date_title),
            initialIso = existing?.date ?: hour?.iso.orEmpty(),
            initialName = existing?.title.orEmpty(),
            initialTime = existing?.time ?: hour?.start,
            initialEnd = existing?.end ?: hour?.end,
            allDayAtFirst = (if (existing != null) existing.time else hour?.start).isNullOrBlank(),
            onDismiss = onDone,

            repeatUntil = { iso ->
                if (existing != null) null
                else sessions.firstOrNull { iso >= it.startDate.take(10) && iso < it.endDate.take(10) }?.endDate?.take(10)
            },
            onSave = { iso, name, time, end, until ->
                val extra = GradeDates.Extra(existing?.id ?: GradeDates.newId(), name, iso, time, end, existing?.series)
                if (until == null) GradeDates.saveExtra(context, extra) else GradeDates.saveWeekly(context, extra, until)
                onDone()
            },
            onRemove = if (existing == null) null else ({ removing = true }),
        )
    }
    if (removing && existing != null) {
        var all by remember { mutableStateOf(false) }
        val series = existing.series
        ConfirmDialog(
            title = stringResource(R.string.grades_remove_date),

            confirmLabel = stringResource(R.string.action_remove),
            onDismissRequest = { removing = false },
            dismissLabel = stringResource(R.string.action_cancel),
            onConfirm = {
                if (all && series != null) GradeDates.removeSeries(context, series) else GradeDates.removeExtra(context, existing.id)
                onDone()
            },
        ) {
            if (series == null) Text(stringResource(R.string.grades_remove_date_message))
            else listOf(false to R.string.calendar_remove_one, true to R.string.calendar_remove_all).forEach { (every, label) ->
                Row(
                    modifier = Modifier.fillMaxWidth().clip(CircleShape)
                        .selectable(selected = all == every, role = Role.RadioButton) { all = every }
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = all == every, onClick = null)
                    Text(stringResource(label), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = Spacing.default))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateForm(
    title: String,
    initialIso: String,
    initialName: String = "",
    initialTime: String? = null,
    initialEnd: String? = null,

    allDayAtFirst: Boolean = false,
    onDismiss: () -> Unit,

    repeatUntil: (iso: String) -> String? = { null },

    onSave: (iso: String, name: String, time: String?, end: String?, until: String?) -> Unit,
    onRemove: (() -> Unit)? = null,
) {
    var name by remember { mutableStateOf(initialName) }
    var day by remember { mutableStateOf(initialIso.takeIf { isIsoDate(it) } ?: isoToday()) }
    val startOf = minutesOf(initialTime.orEmpty()) ?: (8 * 60)
    var startMin by remember { mutableIntStateOf(startOf) }
    var endMin by remember { mutableIntStateOf(minutesOf(initialEnd.orEmpty()) ?: (startOf + 60).coerceAtMost(24 * 60)) }
    var allDay by remember { mutableStateOf(allDayAtFirst) }
    var weekly by remember { mutableStateOf(false) }
    val until = repeatUntil(day)
    var pickingDate by remember { mutableStateOf(false) }
    var pickingStart by remember { mutableStateOf(false) }
    var pickingEnd by remember { mutableStateOf(false) }
    val context = platformContext()

    Surface(modifier = Modifier.fillMaxSize(), color = pageColor) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = Spacing.quarter, end = Spacing.oneHalf, top = Spacing.half, bottom = Spacing.half),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.action_cancel))
                }
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f).padding(start = Spacing.half),
                )
                Button(
                    enabled = name.isNotBlank(),
                    onClick = {
                        onSave(day, name.trim(), if (allDay) null else clockText(startMin), if (allDay) null else clockText(endMin), until.takeIf { weekly })
                    },
                ) { Text(stringResource(R.string.action_save)) }
            }
            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Spacing.oneHalf, vertical = Spacing.half),
                verticalArrangement = Arrangement.spacedBy(GroupGap),
            ) {
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { if (name.isEmpty()) focus.requestFocus() }
                BasicTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.headlineSmall.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    decorationBox = { field ->
                        Box {
                            if (name.isEmpty()) {
                                Text(
                                    stringResource(R.string.calendar_add_title),
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            field()
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                        .clip(AppShapes.card)
                        .background(groupColor)
                        .padding(horizontal = 20.dp, vertical = Spacing.double)
                        .focusRequester(focus),
                )
                Spacer(Modifier.height(16.dp))

                val rows = (if (allDay) 2 else 4) + (if (until != null) 1 else 0)
                var row = 0
                FormCard(groupShape(row++, rows), onClick = { allDay = !allDay }) {
                    Icon(Icons.Outlined.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        stringResource(R.string.calendar_all_day),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f).padding(start = Spacing.oneHalf),
                    )
                    ExpressiveSwitch(checked = allDay, onChange = { allDay = it })
                }
                FormCard(groupShape(row++, rows), onClick = { pickingDate = true }) {
                    Icon(Icons.Outlined.CalendarMonth, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        dayLabel(LocalDate.parse(day), "EEEE d MMMM"),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f).padding(start = Spacing.oneHalf),
                    )
                }
                if (!allDay) {
                    FormCard(groupShape(row++, rows), onClick = null) {
                        TimePill(Clock.minutes(context, startMin), Modifier.weight(1f)) { pickingStart = true }
                        Icon(
                            Icons.AutoMirrored.Outlined.ArrowForward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = Spacing.default),
                        )
                        TimePill(Clock.minutes(context, endMin), Modifier.weight(1f)) { pickingEnd = true }
                    }
                    FormCard(groupShape(row++, rows), onClick = null) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.half),
                        ) {
                            listOf(30, 60, 90, 120, 180).forEach { length ->
                                FilterChip(
                                    shape = CircleShape,
                                    selected = endMin - startMin == length,
                                    onClick = { endMin = (startMin + length).coerceAtMost(24 * 60) },
                                    label = { Text(lengthLabel(length)) },
                                )
                            }
                        }
                    }
                }

                if (until != null) {
                    FormCard(groupShape(row++, rows), onClick = { weekly = !weekly }) {
                        Icon(Icons.Outlined.Repeat, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            stringResource(R.string.calendar_repeat_weekly),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f).padding(start = Spacing.oneHalf, end = Spacing.default),
                        )
                        ExpressiveSwitch(checked = weekly, onChange = { weekly = it })
                    }
                }

                if (onRemove != null) {
                    Spacer(Modifier.height(16.dp))
                    FormCard(groupShape(0, 1), onClick = onRemove) {
                        Icon(Icons.Outlined.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Text(
                            stringResource(R.string.grades_remove_date),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(start = Spacing.oneHalf),
                        )
                    }
                }
            }
        }
    }

    if (pickingDate) {
        ClassDatePickerDialog(
            initialIso = day,
            acronym = null,
            onDismiss = { pickingDate = false },
            onPick = { iso ->
                day = iso
                pickingDate = false
            },
        )
    }

    if (pickingStart) {
        ClockDialog(
            minutes = startMin,
            onDismiss = { pickingStart = false },
            onPick = { picked ->
                val duration = (endMin - startMin).coerceAtLeast(60)
                startMin = picked
                endMin = (picked + duration).coerceAtMost(24 * 60)
                pickingStart = false
            },
        )
    }
    if (pickingEnd) {
        ClockDialog(
            minutes = endMin.coerceAtMost(23 * 60 + 59),
            onDismiss = { pickingEnd = false },
            onPick = { picked ->
                endMin = if (picked <= startMin) (startMin + 60).coerceAtMost(24 * 60) else picked
                pickingEnd = false
            },
        )
    }
}

@Composable
fun GradeDateDialog(
    initialIso: String,
    onDismiss: () -> Unit,
    onSave: (iso: String) -> Unit,
    removeLabel: String? = null,
    onRemove: (() -> Unit)? = null,

    acronym: String? = null,
) {
    ClassDatePickerDialog(
        initialIso = initialIso,
        acronym = acronym,
        onDismiss = onDismiss,
        onPick = onSave,
        removeLabel = removeLabel,
        onRemove = onRemove,
    )
}

private fun classDays(context: PlatformContext, acronym: String?): Map<String, List<Color>> {
    val data = MemoryCache.get<EtsData>("ets/home")
        ?: TextCache.read("ets/home")?.let { runCatching { decodeEtsData(it) }.getOrNull() }
        ?: return emptyMap()
    val session = data.currentSession ?: return emptyMap()
    val key = sessionActivitiesKey(session)
    val all = MemoryCache.get<List<SignetsActivityOccurrence>>(key)
        ?: TextCache.read(key)?.let { json ->
            runCatching { JSONArray(json).let { a -> (0 until a.length()).map { activityFromJson(a.getJSONObject(it)) } } }.getOrNull()
        }
        ?: return emptyMap()
    return all.asSequence()
        .map { it.courseGroup.substringBefore('-').trim() to it.start.take(10) }
        .filter { (code, _) -> acronym == null || code.equals(acronym, ignoreCase = true) }
        .groupBy({ it.second }, { it.first })
        .mapValues { (_, codes) -> codes.distinct().take(3).map { CourseColors.forCourse(it) } }
}

@Composable
private fun ClassDatePickerDialog(
    initialIso: String,
    acronym: String?,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
    removeLabel: String? = null,
    onRemove: (() -> Unit)? = null,
) {
    val context = platformContext()
    val locale = Locale.getDefault()
    val initial = remember(initialIso) { runCatching { app.etsprivate.compat.time.LocalDate.parse(initialIso.take(10)) }.getOrDefault(app.etsprivate.compat.time.LocalDate.now()) }
    var selected by remember { mutableStateOf(initial) }
    var month by remember { mutableStateOf(YearMonth.from(initial)) }

    val days = remember(acronym) { if (acronym == null) emptyMap() else classDays(context, acronym) }
    val today = remember { app.etsprivate.compat.time.LocalDate.now() }
    val firstDay = remember(locale) { WeekFields.of(locale).firstDayOfWeek }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = AppShapes.dialog,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(modifier = Modifier.padding(top = 20.dp, bottom = Spacing.default)) {
                Text(
                    selected.format(DateTimeFormatter.ofPattern("EEE d MMM", locale)).replaceFirstChar { it.titlecase() },
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.padding(horizontal = Spacing.double),
                )
                HorizontalDivider(modifier = Modifier.padding(top = Spacing.default), color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = Spacing.double, end = Spacing.default, top = Spacing.quarter),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        month.format(DateTimeFormatter.ofPattern("MMMM yyyy", locale)).replaceFirstChar { it.titlecase() },
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { month = month.minusMonths(1) }) {
                        Icon(Icons.Outlined.ChevronLeft, contentDescription = stringResource(R.string.action_previous))
                    }
                    IconButton(onClick = { month = month.plusMonths(1) }) {
                        Icon(Icons.Outlined.ChevronRight, contentDescription = stringResource(R.string.action_next))
                    }
                }
                Column(modifier = Modifier.padding(horizontal = Spacing.default)) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        (0 until 7).forEach { i ->
                            val dow = firstDay.plus(i.toLong())
                            Text(
                                dow.getDisplayName(TextStyle.NARROW, locale),
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f).padding(vertical = Spacing.half),
                            )
                        }
                    }
                    val first = month.atDay(1)
                    val lead = ((first.dayOfWeek.value - firstDay.value) + 7) % 7
                    val cells = lead + month.lengthOfMonth()
                    (0 until (cells + 6) / 7).forEach { week ->
                        Row(modifier = Modifier.fillMaxWidth()) {
                            (0 until 7).forEach { col ->
                                val n = week * 7 + col - lead + 1
                                Box(modifier = Modifier.weight(1f).height(48.dp), contentAlignment = Alignment.Center) {
                                    if (n in 1..month.lengthOfMonth()) {
                                        val day = month.atDay(n)
                                        val isSelected = day == selected
                                        val dots = days[day.toString()].orEmpty()
                                        Box(
                                            modifier = Modifier.size(40.dp).clip(CircleShape)
                                                .background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent)
                                                .then(
                                                    if (day == today && !isSelected) {
                                                        Modifier.border(1.dp, MaterialTheme.colorScheme.primary, CircleShape)
                                                    } else Modifier,
                                                )
                                                .clickable { selected = day },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                n.toString(),
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = when {
                                                    isSelected -> MaterialTheme.colorScheme.onPrimary
                                                    day == today -> MaterialTheme.colorScheme.primary
                                                    else -> MaterialTheme.colorScheme.onSurface
                                                },
                                                modifier = Modifier.padding(bottom = if (dots.isEmpty()) 0.dp else 6.dp),
                                            )

                                            if (dots.isNotEmpty()) {
                                                Row(
                                                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp),
                                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                                ) {
                                                    dots.forEach { colour ->
                                                        Box(
                                                            modifier = Modifier.size(5.dp).clip(CircleShape)
                                                                .background(if (isSelected) MaterialTheme.colorScheme.onPrimary else colour),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (days.isNotEmpty()) {
                    Row(
                        modifier = Modifier.padding(horizontal = Spacing.double, vertical = Spacing.quarter),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier.size(6.dp).clip(CircleShape)
                                .background(if (acronym != null) CourseColors.forCourse(acronym) else MaterialTheme.colorScheme.onSurfaceVariant),
                        )
                        Text(
                            if (acronym != null) stringResource(R.string.calendar_days_of_course, acronym) else stringResource(R.string.calendar_days_with_class),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = Spacing.half),
                        )
                    }
                }
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.default, vertical = Spacing.quarter),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.half, Alignment.End),
                ) {
                    if (removeLabel != null && onRemove != null) {
                        TextButton(onClick = onRemove) { Text(removeLabel) }
                    }
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
                    TextButton(onClick = { onPick(selected.toString()) }) { Text(stringResource(R.string.action_save)) }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ClockDialog(minutes: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val state = rememberTimePickerState(
        initialHour = (minutes / 60).coerceIn(0, 23),
        initialMinute = minutes % 60,
        is24Hour = Clock.is24(platformContext()),
    )
    TimePickerDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.calendar_date_time)) },
        confirmButton = {
            TextButton(onClick = { onPick(state.hour * 60 + state.minute) }) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    ) {
        TimePicker(state = state)
    }
}

@Composable
fun RemoveDateSheet(
    title: String,
    message: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    ConfirmDialog(
        title = title,
        onDismissRequest = onDismiss,
        confirmLabel = confirmLabel,
        onConfirm = onConfirm,
        dismissLabel = stringResource(R.string.action_cancel),
    ) {
        Text(message)
    }
}
