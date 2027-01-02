@file:OptIn(ExperimentalComposeUiApi::class)

package app.etsprivate.ets

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import app.etsprivate.cache.mapObjects
import app.etsprivate.cache.rememberCached
import app.etsprivate.json.JSONObject
import app.etsprivate.platform.PlatformContext
import app.etsprivate.platform.httpText
import app.etsprivate.res.R
import app.etsprivate.res.stringResource
import app.etsprivate.time.localNow
import app.etsprivate.time.localToday
import app.etsprivate.ui.ChipRow
import app.etsprivate.ui.Clock
import app.etsprivate.ui.ExpressivePage
import app.etsprivate.ui.GroupMargin
import app.etsprivate.ui.InAppBrowser
import app.etsprivate.ui.LoadedPage
import app.etsprivate.ui.PillChip
import app.etsprivate.ui.SettingsGroup
import app.etsprivate.ui.SettingsItem
import app.etsprivate.ui.TopLoadingBar
import app.etsprivate.ui.Trailing
import app.etsprivate.ui.dayLabel
import androidx.compose.ui.backhandler.BackHandler
import app.etsprivate.ui.platform.platformContext
import app.etsprivate.ui.rememberDelayedLoading
import app.etsprivate.ui.rememberTimesResumed
import app.etsprivate.ui.theme.Spacing
import app.etsprivate.ui.theme.semantic
import kotlinx.coroutines.CancellationException
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

data class LibraryDay(val date: String, val open: Pair<Int, Int>?)

data class StudyRoom(val name: String, val free: List<Pair<Int, Int>>)

private const val LIBCAL = "https://etsmtl.libcal.com"
private const val ROOMS = "$LIBCAL/spaces?lid=1772&gid=3190"

internal fun clockMinutes(text: String): Int? {
    val (hour, minute, half) = Regex("(\\d{1,2})(?::(\\d{2}))?\\s*([ap])m", RegexOption.IGNORE_CASE).find(text)?.destructured ?: return null
    return (hour.toInt() % 12 + if (half.lowercase() == "p") 12 else 0) * 60 + (minute.toIntOrNull() ?: 0)
}

internal fun libraryDays(json: String): List<LibraryDay> {
    val weeks = JSONObject(json).getJSONArray("locations").getJSONObject(0).getJSONArray("weeks")
    return weeks.mapObjects { week ->
        listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday").mapNotNull { week.optJSONObject(it) }.map { day ->
            val hours = day.optJSONObject("times")?.optJSONArray("hours")?.takeIf { it.length() > 0 }
            val from = hours?.getJSONObject(0)?.optString("from")?.let(::clockMinutes)
            val to = hours?.getJSONObject(hours.length() - 1)?.optString("to")?.let(::clockMinutes)
            LibraryDay(day.getString("date"), if (from == null || to == null) null else from to if (to <= from) 24 * 60 else to)
        }
    }.flatten()
}

internal fun studyRooms(page: String, grid: String): List<StudyRoom> {
    val names = Regex("title:\\s*\"([^\"]*)\",\\s*url:\\s*\"/space/(\\d+)\"").findAll(page).associate { match ->
        val title = Regex("\\\\u([0-9A-Fa-f]{4})").replace(match.groupValues[1]) { it.groupValues[1].toInt(16).toChar().toString() }
        match.groupValues[2] to (Regex("[A-Z]-\\d{4}").find(title)?.value ?: title.substringBefore(" ("))
    }
    fun minutes(stamp: String) = stamp.substring(11, 13).toInt() * 60 + stamp.substring(14, 16).toInt()
    return JSONObject(grid).getJSONArray("slots").mapObjects { it }.groupBy { it.getInt("itemId").toString() }

        .mapNotNull { (id, slots) ->
            val free = mutableListOf<Pair<Int, Int>>()
            slots.filter { it.optString("className").isBlank() }.sortedBy { it.getString("start") }.forEach { slot ->
                val from = minutes(slot.getString("start"))
                val to = minutes(slot.getString("end")).let { if (it <= from) 24 * 60 else it }
                val last = free.lastOrNull()
                if (last?.second == from) free[free.lastIndex] = last.first to to else free += from to to
            }
            names[id]?.let { StudyRoom(it, free) }
        }.sortedBy { it.name }
}

@Composable
fun LibraryScreen(visible: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = visible, onBack = onBack)
    val context = platformContext()
    val today = localToday()
    val minute = rememberMinute()
    val resumed = rememberTimesResumed()
    val now = remember(minute, resumed) { localNow().let { it.hour * 60 + it.minute } }
    val hours = rememberCached("ets/library/hours", ::libraryDays) { httpText("$LIBCAL/widget/hours/grid?format=json&weeks=2") }
    var day by remember(today) { mutableStateOf(today) }

    var rooms by remember(day) { mutableStateOf<List<StudyRoom>?>(null) }
    var roomsFailed by remember(day) { mutableStateOf(false) }

    var booking by remember { mutableStateOf(false) }
    if (booking) return InAppBrowser(url = "$LIBCAL/reserve/salles-de-travail", onBack = { booking = false }, visible = visible)
    LaunchedEffect(day, resumed, minute / 5) {
        try {
            val form = mapOf(
                "lid" to "1772", "gid" to "3190", "eid" to "-1", "seat" to "0", "seatId" to "0", "zone" to "0",
                "start" to day.toString(), "end" to day.plus(1, DateTimeUnit.DAY).toString(), "pageIndex" to "0", "pageSize" to "18",
            )
            rooms = studyRooms(
                httpText(ROOMS),
                httpText("$LIBCAL/spaces/availability/grid", form, mapOf("Referer" to ROOMS, "X-Requested-With" to "XMLHttpRequest")),
            )
            roomsFailed = false
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            rooms = null
            roomsFailed = true
        }
    }
    ExpressivePage(title = stringResource(R.string.library_title), onBack = onBack) {
        LoadedPage(hours) { days ->
            ChipRow {
                days.map { LocalDate.parse(it.date) to it.open }.filter { (date, open) -> date == today || (date > today && open != null) }.forEach { (date, _) ->
                    PillChip(dayLabel(date, "EEE d MMM"), date == day) { day = date }
                }
            }
            HoursGroup(days.filter { it.date == day.toString() }, null)
        }
        val listed = rooms?.map { it to if (day == today) roomStatus(context, it, now) else freeHours(context, it) }.orEmpty()
        when {
            rooms == null && !roomsFailed -> if (rememberDelayedLoading(true)) TopLoadingBar()

            day != today && listed.any { it.second != null } -> SettingsGroup(header = stringResource(R.string.library_rooms)) {
                listed.forEach { (room, free) -> row { SettingsItem(it, title = room.name, summary = free ?: stringResource(R.string.library_room_full)) } }
            }

            listed.any { it.second != null } -> SettingsGroup(header = stringResource(R.string.library_rooms)) {
                listed.sortedBy { (room, _) -> room.free.firstOrNull { it.second > now }?.first?.coerceAtLeast(now) ?: Int.MAX_VALUE }.forEach { (room, status) ->
                    row { shape ->
                        SettingsItem(
                            shape,
                            title = room.name,
                            trailing = Trailing.Custom {
                                Text(
                                    status ?: stringResource(R.string.library_room_full),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (room.free.any { now in it.first until it.second }) MaterialTheme.semantic.success else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                        )
                    }
                }
            }
            else -> Text(
                stringResource(if (roomsFailed) R.string.page_failed else R.string.library_no_rooms),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = GroupMargin + Spacing.oneHalf, vertical = Spacing.default),
            )
        }
        Column(modifier = Modifier.padding(start = GroupMargin, end = GroupMargin, bottom = Spacing.oneHalf)) {
            Button(onClick = { booking = true }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.library_book))
            }
        }
        hours.value?.let { days -> HoursGroup(days.filter { it.date > today.toString() }.take(6), stringResource(R.string.library_hours)) }
    }
}

@Composable
private fun HoursGroup(days: List<LibraryDay>, header: String?) {
    val context = platformContext()
    SettingsGroup(header = header) {
        days.forEach { day ->
            row { shape ->
                SettingsItem(
                    shape,
                    title = dayLabel(LocalDate.parse(day.date), "EEEE d MMMM").replaceFirstChar { it.titlecase() },
                    trailing = Trailing.Custom {
                        Text(
                            day.open?.let { "${Clock.minutes(context, it.first)} – ${Clock.minutes(context, it.second)}" } ?: stringResource(R.string.library_closed),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                )
            }
        }
    }
}

private fun freeHours(context: PlatformContext, room: StudyRoom): String? =
    room.free.joinToString(", ") { "${Clock.minutes(context, it.first)} – ${Clock.minutes(context, it.second)}" }.ifEmpty { null }

@Composable
private fun roomStatus(context: PlatformContext, room: StudyRoom, now: Int): String? {
    val next = room.free.firstOrNull { it.second > now } ?: return null
    return if (next.first <= now) stringResource(R.string.library_free_until, Clock.minutes(context, next.second))
    else stringResource(R.string.library_free_at, Clock.minutes(context, next.first))
}
