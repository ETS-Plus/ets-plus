package app.etsprivate.transit

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DirectionsWalk
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.etsprivate.compat.Date
import app.etsprivate.compat.Locale
import app.etsprivate.compat.SimpleDateFormat
import app.etsprivate.ets.ClassCard
import app.etsprivate.ets.SignetsActivityOccurrence
import app.etsprivate.ets.nowMinute
import app.etsprivate.platform.formatString
import app.etsprivate.res.R
import app.etsprivate.res.stringResource
import app.etsprivate.settings.MapTheme
import app.etsprivate.settings.Settings
import app.etsprivate.time.nowMillis
import app.etsprivate.transport.Chrono
import app.etsprivate.transport.FavoriteButton
import app.etsprivate.transport.FavoriteStar
import app.etsprivate.transport.Itinerary
import app.etsprivate.transport.LatLng
import app.etsprivate.transport.MapLeg
import app.etsprivate.transport.Milestone
import app.etsprivate.transport.RouteLegs
import app.etsprivate.transport.RouteSteps
import app.etsprivate.transport.RouteTimes
import app.etsprivate.transport.at
import app.etsprivate.transport.clockFormat
import app.etsprivate.transport.icon
import app.etsprivate.transport.isRail
import app.etsprivate.transport.plannedTrip
import app.etsprivate.ui.AppBottomSheet
import app.etsprivate.ui.Clock
import app.etsprivate.ui.bleed
import app.etsprivate.ui.groupColor
import app.etsprivate.ui.platform.openUrl
import app.etsprivate.ui.platform.platformContext
import app.etsprivate.ui.theme.AppShapes
import app.etsprivate.ui.theme.Spacing

@Composable
fun NavigationBanner(
    leg: Milestone?,
    departures: List<Long> = emptyList(),
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = AppShapes.card,
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        shadowElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = Spacing.oneHalf),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (leg?.isTransit == true) leg.icon() else Icons.Outlined.DirectionsWalk,
                contentDescription = null,
                modifier = Modifier.size(36.dp),
            )
            Column(modifier = Modifier.weight(1f).padding(start = Spacing.oneHalf)) {
                Text(
                    leg?.summary ?: stringResource(R.string.transit_follow_running),
                    style = MaterialTheme.typography.titleLarge,
                )
                val detail = leg?.arrivalStop.orEmpty()
                if (detail.isNotBlank()) {
                    Text(detail, style = MaterialTheme.typography.bodyMedium, color = LocalContentColor.current.copy(alpha = 0.85f))
                }
                if (departures.isNotEmpty()) {
                    val clock = SimpleDateFormat(Clock.pattern(platformContext()), Locale.getDefault())
                    Text(
                        stringResource(
                            R.string.transit_next_departures,
                            departures.joinToString(" · ") { clock.format(Date(it * 1000)) },
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(top = Spacing.quarter),
                    )
                }
            }
        }
    }
}

@Composable
fun FollowSheet(
    itinerary: Itinerary,
    legs: List<MapLeg>,
    activeLeg: Int?,
    arrivalTime: Long,
    remaining: Double,
    onStop: () -> Unit,
    onFocus: (LatLng) -> Unit,
    onHeadHeight: (Int) -> Unit,
    stepsShown: () -> Float,
    scroll: ScrollState,
    onSteps: () -> Unit,
    nextClass: SignetsActivityOccurrence? = null,
) {
    val context = platformContext()
    val locale = Locale.getDefault()
    val clock = SimpleDateFormat(Clock.pattern(context), locale)
    val minutes = ((arrivalTime - nowMillis() / 1000) / 60).toInt().coerceAtLeast(0)
    Column(modifier = Modifier.fillMaxWidth().verticalScroll(scroll).navigationBarsPadding().padding(bottom = Spacing.default)) {
        Row(
            modifier = Modifier.fillMaxWidth().onSizeChanged { onHeadHeight(it.height) }.padding(start = Spacing.default, end = Spacing.default, bottom = Spacing.oneHalf),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onSteps,
                modifier = Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest),
            ) {
                Icon(Icons.AutoMirrored.Outlined.List, contentDescription = stringResource(R.string.transit_steps))
            }
            Column(modifier = Modifier.weight(1f).padding(horizontal = Spacing.default), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    when {
                        arrivalTime <= 0 -> stringResource(R.string.transit_follow_running)

                        minutes >= 60 -> "${minutes / 60} h ${(minutes % 60).toString().padStart(2, '0')}"
                        else -> "$minutes min"
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                val under = listOfNotNull(
                    remaining.takeIf { it > 0 }?.let { distanceLabel(it) },
                    arrivalTime.takeIf { it > 0 }?.let { clock.format(Date(it * 1000)) },
                ).joinToString(" · ")
                if (under.isNotEmpty()) {
                    Text(under, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            IconButton(
                onClick = onStop,
                modifier = Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest),
            ) {
                Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.transit_follow_stop))
            }
        }
        Column(modifier = Modifier.graphicsLayer { alpha = stepsShown() }) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(8.dp))
            RouteSteps(itinerary, legs, activeLeg, onFocus)
            NextClassCard(nextClass, Modifier.padding(horizontal = Spacing.default, vertical = Spacing.half))
        }
    }
}

@Composable
fun RoutePanel(
    itinerary: Itinerary,
    legs: List<MapLeg>,
    onStart: () -> Unit,
    onClose: (() -> Unit)?,

    star: FavoriteStar?,
    onFocus: (LatLng) -> Unit,
    onHeadHeight: (Int) -> Unit,
    stepsShown: () -> Float,
    scroll: ScrollState,
    nextClass: SignetsActivityOccurrence? = null,
) {
    Column(modifier = Modifier.fillMaxWidth().verticalScroll(scroll).navigationBarsPadding().padding(bottom = Spacing.default)) {
        Column(modifier = Modifier.fillMaxWidth().onSizeChanged { onHeadHeight(it.height) }.padding(start = 20.dp, end = Spacing.oneHalf, bottom = Spacing.oneHalf)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RouteLegs(itinerary, Modifier.weight(1f).padding(end = Spacing.half))
                if (onClose != null) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    ) {
                        Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.action_back))
                    }
                }
            }

            RouteTimes(itinerary, Modifier.padding(top = Spacing.default))

            Row(modifier = Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(Spacing.half)) {
                Button(onClick = onStart, modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(Icons.Outlined.Navigation, contentDescription = null, modifier = Modifier.size(20.dp))
                    Text(stringResource(R.string.transit_follow_start), maxLines = 1, modifier = Modifier.padding(start = Spacing.half))
                }
                star?.let { FavoriteButton(it) }
            }
        }
        Column(modifier = Modifier.graphicsLayer { alpha = stepsShown() }) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(8.dp))
            LaterDepartures(itinerary)
            RouteSteps(itinerary, legs, onFocus = onFocus)
            NextClassCard(nextClass, Modifier.padding(horizontal = Spacing.default, vertical = Spacing.half))
        }
    }
}

@Composable
private fun LaterDepartures(itinerary: Itinerary) {
    val ride = itinerary.milestones.firstOrNull { it.isTransit } ?: return
    var next by remember(itinerary) { mutableStateOf<List<Long>>(emptyList()) }
    LaunchedEffect(itinerary) { next = runCatching { Chrono.nextDepartures(ride) }.getOrDefault(emptyList()) }
    val later = next.filter { it > ride.departureTime }.ifEmpty { return }
    val clock = clockFormat()
    Text(
        stringResource(R.string.transit_next_departures, later.joinToString(" · ") { clock.at(it) }),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = Spacing.half),
    )
}

@Composable
fun GetOffCard(ride: Milestone, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = AppShapes.card,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shadowElevation = 6.dp,
    ) {
        Row(modifier = Modifier.padding(horizontal = 20.dp, vertical = Spacing.default), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.NotificationsActive, contentDescription = null)
            Column(modifier = Modifier.padding(start = Spacing.oneHalf)) {
                Text(
                    stringResource(if (ride.isRail()) R.string.transit_alert_metro_title else R.string.transit_alert_bus_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                ride.arrivalStop?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }
}

@Composable
fun NextClassCard(next: SignetsActivityOccurrence?, modifier: Modifier = Modifier) {
    if (next == null) return
    Surface(modifier = modifier.fillMaxWidth(), shape = AppShapes.large, color = groupColor, shadowElevation = 2.dp) { ClassCard(next) }
}

private val SCHOOL = LatLng(45.4946, -73.5622)

fun Itinerary.endsAtSchool(): Boolean =
    milestones.lastOrNull { it.arrivePoint != null }?.arrivePoint?.let { distanceMeters(it, SCHOOL) < 450 } == true

@Composable
fun RouteEnds(itinerary: Itinerary, onBack: (() -> Unit)?, modifier: Modifier = Modifier) {
    val planned = plannedTrip()
    val from = planned?.origin?.name
        ?: itinerary.milestones.firstOrNull()?.departureStop.orEmpty()
    val to = planned?.destination?.name
        ?: itinerary.milestones.lastOrNull()?.arrivalStop.orEmpty()
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = AppShapes.card,
        color = groupColor,
        shadowElevation = 6.dp,
    ) {
        Row(modifier = Modifier.padding(Spacing.quarter), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.action_back))
                }
            }
            Column(modifier = Modifier.weight(1f).padding(end = Spacing.default, top = Spacing.quarter, bottom = Spacing.quarter)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.padding(horizontal = Spacing.quarter).size(10.dp).border(2.dp, MaterialTheme.colorScheme.primary, CircleShape))
                    Text(from, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = Spacing.half))
                }
                Row(modifier = Modifier.padding(top = Spacing.half), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Place, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                    Text(to, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = Spacing.quarter))
                }
            }
        }
    }
}

fun remainingMeters(legs: List<MapLeg>, progress: TripPoint?): Double {
    if (legs.isEmpty()) return 0.0
    val total = legs.sumOf { lengthMeters(it.points) }
    val done = progress?.let { travelled(legs, it) } ?: 0.0
    return (total - done).coerceAtLeast(0.0)
}

private fun travelled(legs: List<MapLeg>, point: TripPoint): Double =
    legs.take(point.legIndex).sumOf { lengthMeters(it.points) } + point.alongMeters

private fun distanceLabel(meters: Double): String =
    if (meters >= 1000) formatString("%.1f km", meters / 1000) else "${meters.toInt()} m"

@Composable
fun MapCredit(modifier: Modifier) {
    val context = platformContext()
    var showingSources by remember { mutableStateOf(false) }

    Surface(
        onClick = { showingSources = true },
        shape = AppShapes.small,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
        modifier = modifier,
    ) {
        Text(
            stringResource(R.string.transit_map_credit),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Spacing.half, vertical = 2.dp),
        )
    }

    if (showingSources) {
        AppBottomSheet(
            title = stringResource(R.string.transit_map_sources),
            onDismissRequest = { showingSources = false },
            dismissLabel = stringResource(R.string.action_cancel),
        ) { close ->
            MAP_SOURCES.forEach { (name, licence, url) ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .bleed(Spacing.half)
                        .clip(AppShapes.small)
                        .clickable {
                            close {
                                showingSources = false
                                openUrl(context, url)
                            }
                        }
                        .padding(horizontal = Spacing.half, vertical = Spacing.default),
                ) {
                    Text(name, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        licence,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

val MAP_SOURCES = listOf(
    Triple("OpenStreetMap", "ODbL 1.0", "https://www.openstreetmap.org/copyright"),
    Triple("OpenFreeMap", "openfreemap.org", "https://openfreemap.org/"),
    Triple("MapLibre", "BSD-2-Clause", "https://maplibre.org/"),
)

private fun isNight(): Boolean {
    val hour = nowMinute().substring(11, 13).toInt()
    return hour < 7 || hour >= 19
}

private fun Color.isDark(): Boolean = (red * 0.299f + green * 0.587f + blue * 0.114f) < 0.5f

@Composable
fun mapIsDark(visible: Boolean): Boolean {
    val context = platformContext()
    val appIsDark = MaterialTheme.colorScheme.surface.isDark()

    return remember(appIsDark, Settings.mapThemeChanges.intValue, visible) {
        when (Settings.mapTheme(context)) {
            MapTheme.APP -> appIsDark
            MapTheme.DAY_NIGHT -> isNight()
            MapTheme.LIGHT -> false
            MapTheme.DARK -> true
        }
    }
}
