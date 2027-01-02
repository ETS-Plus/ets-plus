@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package app.etsprivate.ets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.graphics.Shape
import app.etsprivate.cache.mapObjects
import app.etsprivate.cache.rememberCached
import app.etsprivate.json.JSONArray
import app.etsprivate.json.JSONObject
import app.etsprivate.platform.PlatformContext
import app.etsprivate.platform.httpText
import app.etsprivate.platform.isFrench
import app.etsprivate.platform.plainText
import app.etsprivate.platform.prefs
import app.etsprivate.res.R
import app.etsprivate.res.StringKey
import app.etsprivate.res.getString
import app.etsprivate.res.stringResource
import app.etsprivate.time.formatDate
import app.etsprivate.time.localToday
import app.etsprivate.ui.AppBottomSheet
import app.etsprivate.ui.ChipRow
import app.etsprivate.ui.Clock
import app.etsprivate.ui.GroupMargin
import app.etsprivate.ui.LoadedPage
import app.etsprivate.ui.PillChip
import app.etsprivate.ui.SearchPill
import app.etsprivate.ui.SettingsGroup
import app.etsprivate.ui.SettingsItem
import app.etsprivate.ui.Trailing
import app.etsprivate.ui.dayLabel
import app.etsprivate.ui.pageColor
import app.etsprivate.ui.platform.openUrl
import app.etsprivate.ui.platform.platformContext
import app.etsprivate.ui.theme.Spacing
import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime

enum class EventTopic(val id: String, val label: StringKey, val categories: String = "") {
    SPORTS("sports", R.string.events_sports, "365743,1234954"),
    JOBS("jobs", R.string.events_jobs, "365699,936432,936433,2005048"),
    STUDY("study", R.string.events_study, "365709,948151,948153"),
    LIBRARY("library", R.string.library_title, "365712"),
    WELLNESS("wellness", R.string.events_wellness, "679831"),
    CULTURE("culture", R.string.events_culture, "762297,365727,390385"),
    GRADUATE("graduate", R.string.events_graduate, "679841"),

    ASSOCIATION("aeets", R.string.events_association),

    OTHER("other", R.string.events_other),
}

object MyEvents {
    private const val KEY = "my_events"
    private var revision by mutableIntStateOf(0)

    fun all(context: PlatformContext): List<CampusEvent> {
        revision
        return context.prefs("ets_ui").getString(KEY, null)?.let { runCatching { fromKept(it) }.getOrNull() }.orEmpty()
    }

    fun has(context: PlatformContext, event: CampusEvent) = all(context).any { it.same == event.same }

    fun toggle(context: PlatformContext, event: CampusEvent) {
        val mine = all(context)
        val others = mine.filterNot { it.same == event.same }
        context.prefs("ets_ui").putString(KEY, kept(if (others.size < mine.size) others else mine + event))
        revision++
    }
}

data class CampusEvent(
    val id: String, val title: String, val start: String, val end: String, val place: String, val url: String,

    val due: Boolean = false,
) {
    internal val same get() = title to start
}

private const val NO_HOUR = "00:00"

private val MONTREAL = TimeZone.of("America/Toronto")
private const val SCHOOL = "https://www.etsmtl.ca"

internal fun schoolEvents(json: String): List<CampusEvent> = JSONObject(json).getJSONArray("eventsData").mapObjects { event ->
    fun at(edge: String) = event.getString("${edge}Date").take(10) + "T" + (event.optString("${edge}Time").take(5).takeIf { Regex("\\d{2}:\\d{2}").matches(it) } ?: NO_HOUR)
    CampusEvent(event.get("id").toString(), event.getString("title").trim(), at("start"), at("end"), "", event.optString("url"))
}

internal fun associationEvents(html: String): List<CampusEvent> {
    val script = Regex("<script[^>]*id=\"wix-warmup-data\"[^>]*>").find(html) ?: error("no events data")
    val root = JSONObject(html.substring(script.range.last + 1).substringBefore("</script>")).getJSONObject("appsWarmupData")

    val lists = root.keys().asSequence().mapNotNull { root.optJSONObject(it) }.flatMap { app -> app.keys().asSequence().mapNotNull { app.optJSONObject(it) } }
        .mapNotNull { it.optJSONObject("events")?.optJSONArray("events") }.toList()
    return lists.flatMap { list -> list.mapObjects { it } }.mapNotNull { event ->
        val times = event.optJSONObject("scheduling")?.optJSONObject("config") ?: return@mapNotNull null
        fun at(key: String) = runCatching { Instant.parse(times.getString(key)).toLocalDateTime(MONTREAL).toString().take(16) }.getOrNull()
        val start = at("startDate") ?: return@mapNotNull null
        CampusEvent(
            "", event.getString("title").trim(), start, at("endDate") ?: start,
            event.optJSONObject("location")?.optString("name").orEmpty(), "https://www.aeets.com/event-details/${event.optString("slug")}",
        )
    }
}

internal fun eventPlaces(ical: String): Map<String, String> =
    ical.replace(Regex("\r?\n[ \t]"), "").split("BEGIN:VEVENT").drop(1).mapNotNull { event ->
        fun line(name: String) = Regex("(?m)^$name:(.*)$").find(event)?.groupValues?.get(1)?.trim().orEmpty()
        val place = line("LOCATION").replace(Regex("\\\\([,;\\\\])"), "$1").replace(Regex("\\s+"), " ").ifBlank { return@mapNotNull null }
        val start = Regex("(\\d{4})(\\d{2})(\\d{2})T(\\d{2})(\\d{2})(\\d{2})Z").find(line("DTSTART"))?.destructured ?: return@mapNotNull null
        val (y, mo, d, h, mi) = start
        val local = Instant.parse("$y-$mo-${d}T$h:$mi:00Z").toLocalDateTime(MONTREAL).toString().take(16)
        "${line("SUMMARY").substringBefore('-')} $local" to place
    }.toMap()

private fun kept(events: List<CampusEvent>) = JSONArray(
    events.map { JSONObject().put("id", it.id).put("title", it.title).put("start", it.start).put("end", it.end).put("place", it.place).put("url", it.url) },
).toString()

private fun fromKept(json: String) = JSONArray(json).mapObjects {
    CampusEvent(it.getString("id"), it.getString("title"), it.getString("start"), it.getString("end"), it.getString("place"), it.getString("url"))
}

private const val LONGEST_ON_THE_HOURS = 5 * 60

internal fun onDays(event: CampusEvent): List<Pair<String, CalendarExam>> {
    val start = runCatching { LocalDateTime.parse(event.start) }.getOrNull() ?: return emptyList()

    val end = runCatching { LocalDateTime.parse(event.end) }.getOrNull()?.takeIf { it > start } ?: start
    val nights = start.date.daysUntil(end.date).let { if (it > 0 && end.hour < 6) it - 1 else it }
    val minutes = start.date.daysUntil(end.date) * 24 * 60 + (end.hour * 60 + end.minute) - (start.hour * 60 + start.minute)
    val onHours = nights == 0 && minutes <= LONGEST_ON_THE_HOURS && event.start.takeLast(5) != NO_HOUR

    return (0..nights.coerceAtMost(6)).map { day ->
        start.date.plus(day, DateTimeUnit.DAY).toString() to CalendarExam(
            acronym = "",
            title = event.title,
            time = if (onHours) event.start.takeLast(5) else null,
            end = when {
                !onHours || minutes == 0 -> null
                end.date > start.date -> "24:00"
                else -> event.end.takeLast(5)
            },
            event = event,
        )
    }
}

internal fun withTopics(all: List<CampusEvent>, found: Map<EventTopic, List<CampusEvent>>): List<Pair<CampusEvent, Set<EventTopic>>> {
    val keys = found.mapValues { (_, events) -> events.map { it.same }.toSet() }
    return (all + found[EventTopic.ASSOCIATION].orEmpty()).distinctBy { it.same }
        .map { event -> event to keys.filterValues { event.same in it }.keys.ifEmpty { setOf(EventTopic.OTHER) } }
}

private suspend fun askSchool(vararg filter: Pair<String, String>) = kept(
    schoolEvents(httpText("$SCHOOL/api/evenements/get", mapOf("siteId" to "1", "perPage" to "300", *filter), mapOf("X-Requested-With" to "XMLHttpRequest", "Accept" to "application/json"))),
)

@Composable
fun EventSheet(event: CampusEvent, onOpenDue: (url: String) -> Unit, onDismiss: () -> Unit) {
    val context = platformContext()
    fun day(at: String) = formatDate(LocalDateTime.parse(at).date, "EEEE d MMMM", isFrench()).replaceFirstChar { it.titlecase() }
    fun hour(at: String) = Clock.hhmm(context, at.takeLast(5))
    val sameDay = event.end.take(10) <= event.start.take(10)
    AppBottomSheet(title = event.title, onDismissRequest = onDismiss) { close ->
        DetailRow(Icons.Outlined.Schedule) {
            val lines = when {
                !sameDay -> listOf(event.start, event.end).map { if (it.endsWith(NO_HOUR)) day(it) else "${day(it)}, ${hour(it)}" }
                event.start.endsWith(NO_HOUR) -> listOf(day(event.start))
                event.end > event.start -> listOf(day(event.start), "${hour(event.start)} – ${hour(event.end)}")
                else -> listOf(day(event.start), hour(event.start))
            }
            lines.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
        }
        if (event.place.isNotBlank()) DetailRow(Icons.Outlined.Place) { Text(event.place, style = MaterialTheme.typography.bodyLarge) }
        if (event.url.isNotBlank()) {
            val open = { if (event.due) close { onDismiss(); onOpenDue(event.url) } else openUrl(context, event.url) }
            DetailRow(Icons.Outlined.OpenInBrowser, onClick = open) {
                Text(stringResource(if (event.due) R.string.moodle_see_on_site else R.string.events_more), style = MaterialTheme.typography.bodyLarge)
            }
        }
        if (!event.due) {
            val mine = MyEvents.has(context, event)
            val flip = { MyEvents.toggle(context, event) }
            val wide = Modifier.fillMaxWidth().padding(top = Spacing.default)
            if (mine) OutlinedButton(onClick = flip, modifier = wide) { Text(stringResource(R.string.events_remove)) }
            else Button(onClick = flip, modifier = wide) { Text(stringResource(R.string.events_add)) }
        }
    }
}

@Composable
fun EventsScreen(visible: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = visible, onBack = onBack)
    val context = platformContext()
    var typed by remember { mutableStateOf("") }
    var topics by remember { mutableStateOf(emptySet<EventTopic>()) }
    var opened by remember { mutableStateOf<CampusEvent?>(null) }

    val all = rememberCached("ets/events/students", ::fromKept) { askSchool("publics" to "1256423") }
    val places = rememberCached("ets/events/places", ::eventPlaces) { httpText("$SCHOOL/evenements/ical") }.value.orEmpty()
    val found = (EventTopic.entries - EventTopic.OTHER).associateWith { topic ->
        key(topic) {
            rememberCached("ets/events/${topic.id}", ::fromKept) {
                if (topic == EventTopic.ASSOCIATION) kept(associationEvents(httpText("https://www.aeets.com/evenements"))) else askSchool("categories" to topic.categories)
            }.value.orEmpty()
        }
    }
    Column(modifier = Modifier.fillMaxSize().background(pageColor)) {
        SearchPill(typed, { typed = it }, stringResource(R.string.events_search), onBack)
        LoadedPage(all) { school ->
            val events = remember(school, found, places) {
                withTopics(school, found).map { (event, about) -> (if (event.place.isBlank()) event.copy(place = places["${event.id} ${event.start}"].orEmpty()) else event) to about }
            }
            val needle = plainText(typed.trim())
            val days = remember(events, topics, needle) {
                val wanted = events.filter { (event, about) ->
                    (topics.isEmpty() || about.any { it in topics }) && (needle in plainText(event.title) || needle in plainText(event.place))
                }
                comingEvents(wanted.flatMap { onDays(it.first) }.groupBy({ it.first }, { it.second }), localToday().toString())
            }
            ChipRow {
                val used = remember(events) { events.flatMap { it.second }.toSet() }
                EventTopic.entries.filter { it in used || it in topics }.forEach { topic ->
                    PillChip(stringResource(topic.label), topic in topics) { topics = if (topic in topics) topics - topic else topics + topic }
                }
            }
            if (days.isEmpty()) Text(stringResource(R.string.events_none), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(GroupMargin + Spacing.oneHalf))
            LazyColumn(contentPadding = PaddingValues(top = Spacing.default, bottom = Spacing.double)) {
                items(days, key = { it.first }) { (day, list) ->
                    SettingsGroup(header = dayLabel(LocalDate.parse(day), "EEEE d MMMM").replaceFirstChar { it.titlecase() }) {
                        list.forEach { exam -> exam.event?.let { event -> row { EventRow(it, event, exam) { opened = event } } } }
                    }
                }
            }
        }
    }
    if (visible) opened?.let { EventSheet(it, onOpenDue = {}) { opened = null } }
}

@Composable
private fun EventRow(shape: Shape, event: CampusEvent, day: CalendarExam, onClick: () -> Unit) {
    val context = platformContext()
    val mine = MyEvents.has(context, event)
    SettingsItem(
        shape, title = event.title,
        summary = listOfNotNull(
            day.time?.let { start -> listOfNotNull(start, day.end).joinToString(" – ") { Clock.hhmm(context, it) } },
            event.place.takeIf { it.isNotBlank() },
        ).joinToString(" · ").ifEmpty { null },
        trailing = Trailing.Custom {
            IconButton(onClick = { MyEvents.toggle(context, event) }) {
                Icon(
                    if (mine) Icons.Filled.EventAvailable else Icons.Outlined.Add,
                    contentDescription = stringResource(if (mine) R.string.events_remove else R.string.events_add),
                    tint = if (mine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        onClick = onClick,
    )
}

internal fun comingEvents(byDay: Map<String, List<CalendarExam>>, today: String): List<Pair<String, List<CalendarExam>>> {
    val told = mutableSetOf<CampusEvent>()
    return byDay.keys.filter { it >= today }.sorted()
        .map { day -> day to byDay.getValue(day).filter { it.event != null && told.add(it.event) }.sortedBy { it.time ?: "" } }
        .filter { it.second.isNotEmpty() }
}
