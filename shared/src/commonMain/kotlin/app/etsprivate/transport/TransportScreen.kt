@file:OptIn(ExperimentalComposeUiApi::class)

package app.etsprivate.transport

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.etsprivate.cache.MemoryCache
import app.etsprivate.res.R
import app.etsprivate.res.stringResource
import app.etsprivate.time.nowMillis
import app.etsprivate.ui.GroupGap
import app.etsprivate.ui.GroupMargin
import app.etsprivate.ui.PlainField
import app.etsprivate.ui.SearchPage
import app.etsprivate.ui.TopLoadingBar
import app.etsprivate.ui.groupColor
import app.etsprivate.ui.groupShape
import app.etsprivate.ui.platform.platformContext
import app.etsprivate.ui.theme.AppShapes
import app.etsprivate.ui.theme.Spacing
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.material.icons.outlined.Navigation

object TransportPlatform {
    var map: @Composable (legs: List<MapLeg>, focus: LatLng?, modifier: Modifier) -> Unit = { _, _, modifier ->
        Box(modifier.background(MaterialTheme.colorScheme.surfaceContainer))
    }
}

private enum class TransportPage { HOME, PLANNER, MAP }

const val TRANSPORT_PAGE = "transport/page"
private const val PLAN_ON_OPEN = "transport/planOnOpen"

fun plannedTrip(): SavedTrip? = MemoryCache.get<Place>("transport/origin")?.let { from ->
    MemoryCache.get<Place>("transport/destination")?.let { to -> SavedTrip(from, to) }
}

private fun pageCalled(name: String?) = TransportPage.entries.firstOrNull { it.name == name }

@Composable
fun TransportScreen(
    visible: Boolean = true,

    following: Itinerary? = null,

    onOpen: (Itinerary) -> Itinerary = { it },

    home: (@Composable (search: @Composable BoxScope.() -> Unit) -> Unit)? = null,

    route: (@Composable (trip: Itinerary?, onBack: () -> Unit) -> Unit)? = null,
) {
    if (MemoryCache.get<String>("transport/language") != Chrono.language) {
        MemoryCache.put("transport/language", Chrono.language)
        MemoryCache.put("transport/results", null)
    }
    var page by remember { mutableStateOf(pageCalled(MemoryCache.get<String>(TRANSPORT_PAGE)) ?: TransportPage.HOME) }
    LaunchedEffect(page) { MemoryCache.put(TRANSPORT_PAGE, page.name) }

    if (home == null) LaunchedEffect(Unit) { if (!Here.granted()) Here.request() }
    var saved by remember { mutableStateOf(SavedTrips.load()) }

    LaunchedEffect(page) { saved = SavedTrips.load() }

    fun open(trip: Itinerary) {
        MemoryCache.put("transport/route", onOpen(trip))

        MemoryCache.put("transport/routeFrom", page.name)
        page = TransportPage.MAP
    }

    when (page) {
        TransportPage.HOME -> {
            val search: @Composable BoxScope.() -> Unit = {
                MapSearch(
                    following = following != null,
                    saved = saved,
                    onSearch = { page = TransportPage.PLANNER },
                    onResume = { following?.let(::open) },
                    onTrip = { trip ->
                        MemoryCache.put("transport/origin", trip.origin)
                        MemoryCache.put("transport/destination", trip.destination)
                        MemoryCache.put("transport/results", null)
                        MemoryCache.put(PLAN_ON_OPEN, true)
                        page = TransportPage.PLANNER
                    },
                )
            }
            if (home != null) home(search) else Box(Modifier.fillMaxSize()) {
                TransportPlatform.map(emptyList(), null, Modifier.fillMaxSize())
                search()
            }
        }
        TransportPage.PLANNER -> {
            BackHandler(enabled = visible) { page = TransportPage.HOME }
            PlannerPage(
                visible = visible,
                onBack = { page = TransportPage.HOME },
                onSavedChange = { saved = it },
                onOpen = ::open,
            )
        }
        TransportPage.MAP -> {
            val trip = MemoryCache.get<Itinerary>("transport/route")
            val back = { page = pageCalled(MemoryCache.get<String>("transport/routeFrom")) ?: TransportPage.PLANNER }
            if (route != null) {
                route(trip, back)
            } else if (trip == null) {
                page = TransportPage.PLANNER
            } else {
                BackHandler(enabled = visible, onBack = back)
                RoutePage(trip, saved, onSavedChange = { saved = it }, onBack = back)
            }
        }
    }
}

@Composable
private fun BoxScope.MapSearch(
    following: Boolean,
    saved: List<SavedTrip>,
    onSearch: () -> Unit,
    onResume: () -> Unit,
    onTrip: (SavedTrip) -> Unit,
) {
    Column(modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(top = Spacing.default)) {
        Surface(
            onClick = onSearch,
            shape = CircleShape,
            color = groupColor,
            shadowElevation = 3.dp,
            modifier = Modifier.padding(horizontal = Spacing.oneHalf).fillMaxWidth().height(48.dp),
        ) {
            Row(modifier = Modifier.padding(horizontal = Spacing.oneHalf), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    stringResource(R.string.transit_where_to),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = Spacing.oneHalf),
                )
            }
        }
        if (following || saved.isNotEmpty()) {
            var picking by remember { mutableStateOf(false) }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.oneHalf, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(Spacing.half),
            ) {
                if (following) {
                    Chip(
                        stringResource(R.string.transit_trip_in_progress),
                        Icons.Outlined.Navigation,
                        raised = true,
                        container = MaterialTheme.colorScheme.primaryContainer,
                        content = MaterialTheme.colorScheme.onPrimaryContainer,
                        onClick = onResume,
                    )
                }
                if (saved.isNotEmpty()) {
                    Chip(stringResource(R.string.transit_favorites), Icons.Outlined.Star, raised = true, trailingArrow = true) { picking = true }
                }
            }
            if (picking) FavoritesPicker(saved, onDismiss = { picking = false }, onPick = { picking = false; onTrip(it) })
        }
    }
}

@Composable
private fun FavoritesPicker(trips: List<SavedTrip>, onDismiss: () -> Unit, onPick: (SavedTrip) -> Unit) {
    SearchPage(stringResource(R.string.transit_favorites_search), onDismiss, typeAtOnce = false) { typed ->
        val needle = typed.lowercase()
        val shown = if (needle.isEmpty()) trips else trips.filter { trip ->
            listOf(trip.label, trip.origin.name, trip.destination.name).any { it.lowercase().contains(needle) }
        }
        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            shown.forEach { trip ->
                SuggestionRow(
                    title = trip.name?.takeIf { it.isNotBlank() } ?: trip.destination.name.substringBefore(", "),
                    subtitle = "${trip.origin.name.substringBefore(", ")} → ${trip.destination.name.substringBefore(", ")}",
                    icon = Icons.Outlined.Star,
                    accent = true,
                    onClick = { onPick(trip) },
                )
            }
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.ime))
        }
    }
}

private enum class End { FROM, TO }

@Composable
private fun PlannerPage(visible: Boolean, onBack: () -> Unit, onSavedChange: (List<SavedTrip>) -> Unit, onOpen: (Itinerary) -> Unit) {
    val context = platformContext()
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val myPosition = stringResource(R.string.transit_my_position)
    var origin by remember { mutableStateOf<Place?>(MemoryCache.get<Place>("transport/origin") ?: Place(myPosition, null, null, null).also { MemoryCache.put("transport/origin", it) }) }
    var destination by remember { mutableStateOf(MemoryCache.get<Place>("transport/destination")) }
    var saved by remember { mutableStateOf(SavedTrips.load()) }
    var results by remember { mutableStateOf(MemoryCache.get<List<Itinerary>>("transport/results").orEmpty()) }
    var tripTime by remember { mutableStateOf(TripTime()) }
    var pickingTime by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var planning by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<End?>(if (destination == null) End.TO else null) }
    var originText by remember { mutableStateOf(origin?.name.orEmpty()) }
    var destText by remember { mutableStateOf(destination?.name.orEmpty()) }
    var suggestions by remember { mutableStateOf<List<Place>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var answeredFor by remember { mutableStateOf<String?>(null) }
    val originFocus = remember { FocusRequester() }
    val destFocus = remember { FocusRequester() }
    val savedMessage = stringResource(R.string.transit_trip_saved)
    val noItineraries = stringResource(R.string.transit_no_itineraries)
    val planFailed = stringResource(R.string.transit_error_plan)
    val timeInPast = stringResource(R.string.transit_time_in_past)
    val noPosition = stringResource(R.string.transit_no_position)

    fun plan(from: Place?, to: Place?, at: TripTime = tripTime) {
        if (from == null || to == null) return
        if (at.at != null && at.at < nowMillis() / 1000) {
            results = emptyList()
            MemoryCache.put("transport/results", null)
            status = timeInPast
            return
        }
        planning = true
        status = null
        saved = SavedTrips.touch(from.name, to.name)
        onSavedChange(saved)
        scope.launch {
            try {
                val start = Here.refreshed(from)
                val end = Here.refreshed(to)
                if (Here.isLost(start) || Here.isLost(end)) {
                    status = noPosition
                    return@launch
                }
                results = Chrono.itineraries(start, end, departAt = at.at?.takeIf { !at.arriving }, arriveBy = at.at?.takeIf { at.arriving })
                MemoryCache.put("transport/results", results)
                if (results.isEmpty()) status = noItineraries
            } catch (e: Exception) {
                status = planFailed
            } finally {
                planning = false
            }
        }
    }

    fun choose(end: End, place: Place) {
        suggestions = emptyList()
        if (end == End.FROM) {
            origin = place
            originText = place.name
            MemoryCache.put("transport/origin", place)
        } else {
            destination = place
            destText = place.name
            MemoryCache.put("transport/destination", place)
        }
        when {
            origin == null -> { editing = End.FROM; runCatching { originFocus.requestFocus() } }
            destination == null -> { editing = End.TO; runCatching { destFocus.requestFocus() } }
            else -> { editing = null; focus.clearFocus(); plan(origin, destination) }
        }
    }

    fun chooseHere(end: End) {
        if (!Here.granted()) {
            Here.request()
            return
        }
        choose(end, Place(myPosition, null, null, null))
    }

    val query = when (editing) {
        End.FROM -> originText.takeIf { it != origin?.name }
        End.TO -> destText.takeIf { it != destination?.name }
        null -> null
    }.orEmpty()
    LaunchedEffect(query) {
        if (query.length < 3) {
            suggestions = emptyList()
            searching = false
            return@LaunchedEffect
        }
        delay(300)
        searching = true
        suggestions = runCatching { Chrono.suggestPlaces(query) }.getOrDefault(emptyList())
        answeredFor = query
        searching = false
    }
    LaunchedEffect(Unit) {
        if (MemoryCache.get<Boolean>(PLAN_ON_OPEN) == true) {
            MemoryCache.put(PLAN_ON_OPEN, null)
            plan(origin, destination)
        } else if (editing == End.TO) {
            runCatching { destFocus.requestFocus() }
        }
    }
    BackHandler(enabled = visible && editing != null && destination != null) {
        originText = origin?.name.orEmpty()
        destText = destination?.name.orEmpty()
        editing = null
        focus.clearFocus()
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        val currentTrip = origin?.let { o -> destination?.let { d -> SavedTrip(o, d) } }
        val star = favoriteStar(currentTrip, saved, visible) {
            saved = it
            onSavedChange(it)
        }
        val outline = MaterialTheme.colorScheme.outline
        Row(modifier = Modifier.fillMaxWidth().padding(start = Spacing.quarter, end = Spacing.quarter, top = Spacing.default), verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.padding(top = 6.dp)) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.action_back)) }
            }
            Column(
                modifier = Modifier
                    .padding(horizontal = Spacing.quarter)
                    .weight(1f)
                    .clip(AppShapes.card)
                    .background(groupColor)
                    .drawBehind {
                        val x = 4.dp.toPx() + 22.dp.toPx()
                        drawLine(
                            outline,
                            Offset(x, 4.dp.toPx() + 26.dp.toPx() + 11.dp.toPx()),
                            Offset(x, 4.dp.toPx() + 79.dp.toPx() - 14.dp.toPx()),
                            strokeWidth = 2.5.dp.toPx(),
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.1f, 5.dp.toPx())),
                        )
                    }
                    .padding(Spacing.quarter),
            ) {
                EndField(End.FROM, stringResource(R.string.transit_from), originText, isHere = origin?.let { Here.isHere(it) } == true && originText == origin?.name, editing = editing == End.FROM, focusRequester = originFocus, onText = { originText = it }, onFocus = { editing = End.FROM })
                HorizontalDivider(modifier = Modifier.padding(start = 44.dp, end = Spacing.half), color = MaterialTheme.colorScheme.outlineVariant)
                EndField(End.TO, stringResource(R.string.transit_to), destText, isHere = destination?.let { Here.isHere(it) } == true && destText == destination?.name, editing = editing == End.TO, focusRequester = destFocus, onText = { destText = it }, onFocus = { editing = End.TO })
            }
            Column(modifier = Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                IconButton(onClick = { star?.toggle?.invoke() }, enabled = star != null) {
                    val on = star?.on == true
                    Icon(
                        if (on) Icons.Filled.Star else Icons.Outlined.StarOutline,
                        contentDescription = stringResource(if (on) R.string.transit_remove_trip else R.string.transit_save_trip),
                        tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = {
                    val swapped = origin
                    origin = destination
                    destination = swapped
                    originText = origin?.name.orEmpty()
                    destText = destination?.name.orEmpty()
                    MemoryCache.put("transport/origin", origin)
                    MemoryCache.put("transport/destination", destination)
                    editing = null
                    focus.clearFocus()
                    plan(origin, destination)
                }) {
                    Icon(Icons.Outlined.SwapVert, contentDescription = stringResource(R.string.transit_swap))
                }
            }
        }

        val end = editing
        if (end != null) {
            if (searching) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.oneHalf, vertical = Spacing.half).clip(CircleShape))
            } else {
                Spacer(Modifier.height(12.dp))
            }
            Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                SuggestionRow(myPosition, null, Icons.Outlined.MyLocation, accent = true) { chooseHere(end) }
                suggestions.forEach { place ->
                    SuggestionRow(
                        title = place.name.substringBefore(", "),
                        subtitle = place.name.substringAfter(", ", "").ifBlank { null },
                        icon = if (place.isTransitStop) Icons.Outlined.DirectionsBus else Icons.Outlined.Place,
                    ) { choose(end, place) }
                }
                if (!searching && suggestions.isEmpty() && query.length >= 3 && answeredFor == query) {
                    Text(
                        stringResource(R.string.transit_no_place),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(Spacing.oneHalf),
                    )
                }
                Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.ime))
            }
            return@Column
        }

        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Row(modifier = Modifier.padding(horizontal = Spacing.oneHalf, vertical = Spacing.default), horizontalArrangement = Arrangement.spacedBy(Spacing.half)) {
                Chip(
                    tripTimeLabel(tripTime),
                    Icons.Outlined.Schedule,
                    trailingArrow = true,
                    container = if (tripTime.isNow) groupColor else MaterialTheme.colorScheme.secondaryContainer,
                    content = if (tripTime.isNow) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSecondaryContainer,
                ) { pickingTime = true }
                if (saved.isNotEmpty()) {
                    var picking by remember { mutableStateOf(false) }
                    Chip(stringResource(R.string.transit_favorites), Icons.Outlined.Star, trailingArrow = true) { picking = true }
                    if (picking) {
                        FavoritesPicker(saved, onDismiss = { picking = false }, onPick = { trip ->
                            picking = false
                            origin = trip.origin
                            destination = trip.destination
                            originText = trip.origin.name
                            destText = trip.destination.name
                            MemoryCache.put("transport/origin", trip.origin)
                            MemoryCache.put("transport/destination", trip.destination)
                            plan(trip.origin, trip.destination)
                        })
                    }
                }
            }
            if (pickingTime && visible) {
                TripTimeSheet(
                    current = tripTime,
                    onDismiss = { pickingTime = false },
                    onPick = {
                        tripTime = it
                        pickingTime = false
                        plan(origin, destination, it)
                    },
                )
            }
            if (planning && results.isEmpty()) TopLoadingBar()
            status?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = GroupMargin + Spacing.oneHalf, vertical = Spacing.half),
                )
            }
            if (results.isNotEmpty()) {
                Column(modifier = Modifier.padding(horizontal = Spacing.oneHalf).padding(bottom = Spacing.oneHalf), verticalArrangement = Arrangement.spacedBy(GroupGap)) {
                    results.forEachIndexed { index, itinerary ->
                        RouteRow(itinerary, groupShape(index, results.size)) { onOpen(itinerary) }
                    }
                }
            }
            Spacer(Modifier.height(Spacing.default))
        }
    }
}

@Composable
private fun SuggestionRow(title: String, subtitle: String?, icon: ImageVector, accent: Boolean = false, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 56.dp).padding(horizontal = Spacing.oneHalf, vertical = Spacing.half),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = if (accent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
        Column(modifier = Modifier.weight(1f).padding(start = Spacing.oneHalf)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
    }
}

@Composable
private fun EndField(
    mark: End,
    label: String,
    text: String,
    isHere: Boolean,
    editing: Boolean,
    focusRequester: FocusRequester,
    onText: (String) -> Unit,
    onFocus: () -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.width(44.dp), contentAlignment = Alignment.Center) {
            when (mark) {
                End.FROM -> Box(modifier = Modifier.size(14.dp).border(2.5.dp, MaterialTheme.colorScheme.primary, CircleShape))
                End.TO -> Icon(Icons.Outlined.Place, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(22.dp))
            }
        }
        PlainField(
            text,
            onText,
            label,
            Modifier.weight(1f).padding(vertical = 14.dp).focusRequester(focusRequester).onFocusChanged { if (it.isFocused) onFocus() },
            color = if (isHere) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
        if (editing && text.isNotEmpty()) {
            IconButton(onClick = { onText("") }) {
                Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.action_clear), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            Spacer(Modifier.width(12.dp))
        }
    }
}

@Composable
private fun Chip(
    label: String,
    icon: ImageVector,
    raised: Boolean = false,
    trailingArrow: Boolean = false,
    container: Color = groupColor,
    content: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    Surface(onClick = onClick, shape = CircleShape, color = container, shadowElevation = if (raised) 2.dp else 0.dp) {
        Row(modifier = Modifier.heightIn(min = 36.dp).padding(start = Spacing.default, end = if (trailingArrow) Spacing.half else 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = content, maxLines = 1, modifier = Modifier.padding(start = Spacing.half))
            if (trailingArrow) Icon(Icons.Outlined.ArrowDropDown, contentDescription = null, tint = content, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun RouteRow(itinerary: Itinerary, shape: Shape, onOpen: () -> Unit) {
    val clock = clockFormat()
    Column(
        modifier = Modifier.fillMaxWidth().clip(shape).background(groupColor).clickable(onClick = onOpen).padding(horizontal = Spacing.oneHalf, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            RouteLegs(itinerary, Modifier.weight(1f).padding(end = Spacing.half))
            Text(durationLabel(itinerary), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        Text("${clock.at(itinerary.departureTime)} – ${clock.at(itinerary.arrivalTime)}", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 6.dp))
        LeavesFrom(itinerary, Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun RoutePage(itinerary: Itinerary, saved: List<SavedTrip>, onSavedChange: (List<SavedTrip>) -> Unit, onBack: () -> Unit) {
    val clock = clockFormat()
    val myPosition = stringResource(R.string.transit_my_position)
    val primary = MaterialTheme.colorScheme.primary
    val walk = MaterialTheme.colorScheme.outline
    val legs = remember(itinerary) {
        itinerary.milestones.map { m ->
            val points = m.polyline?.let(::decodePolyline)?.takeIf { it.size >= 2 }
                ?: listOfNotNull(m.departPoint, m.arrivePoint)
            MapLeg(m, points, m.serverColor() ?: if (m.isTransit) primary else walk)
        }
    }
    var focus by remember(itinerary) { mutableStateOf<LatLng?>(null) }
    val firstRide = itinerary.milestones.firstOrNull { it.isTransit }
    var next by remember(itinerary) { mutableStateOf<List<Long>>(emptyList()) }
    LaunchedEffect(itinerary) {
        if (firstRide != null) next = runCatching { Chrono.nextDepartures(firstRide) }.getOrDefault(emptyList())
    }
    val star = favoriteStar(plannedTrip(), saved, onChange = onSavedChange)

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        Box(Modifier.fillMaxWidth().weight(0.45f)) {
            TransportPlatform.map(legs, focus, Modifier.fillMaxSize())
            Surface(
                onClick = onBack,
                shape = CircleShape,
                color = groupColor,
                shadowElevation = 3.dp,
                modifier = Modifier.padding(Spacing.default).size(44.dp),
            ) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.action_back)) }
            }
        }
        Column(Modifier.fillMaxWidth().weight(0.55f).verticalScroll(rememberScrollState()).padding(bottom = Spacing.default)) {
            Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = Spacing.oneHalf, top = Spacing.oneHalf, bottom = Spacing.oneHalf)) {
                RouteLegs(itinerary)
                RouteTimes(itinerary, Modifier.padding(top = Spacing.default))
                val later = next.filter { it != firstRide?.departureTime }
                if (later.isNotEmpty()) {
                    Text(
                        stringResource(R.string.transit_next_departures, later.joinToString(" · ") { clock.at(it) }),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                star?.let { FavoriteButton(it, Modifier.padding(top = 14.dp)) }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(8.dp))
            RouteSteps(itinerary, legs) { focus = it }
        }
    }
}
