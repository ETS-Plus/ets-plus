package app.etsprivate.transport

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Train
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.etsprivate.compat.Date
import app.etsprivate.compat.Locale
import app.etsprivate.compat.SimpleDateFormat
import app.etsprivate.res.R
import app.etsprivate.res.stringResource
import app.etsprivate.transit.splitAtMeters
import app.etsprivate.ui.AppFeedback
import app.etsprivate.ui.Clock
import app.etsprivate.ui.ConfirmDialog
import app.etsprivate.ui.platform.platformContext
import app.etsprivate.ui.theme.Spacing
import kotlin.math.roundToInt

data class MapLeg(val milestone: Milestone, val points: List<LatLng>, val color: Color) {
    val walking: Boolean get() = !milestone.isTransit
}

fun fadedBehind(legs: List<MapLeg>, at: Pair<Int, Double>?): List<MapLeg> = legs.flatMapIndexed { index, leg ->
    fun faded(points: List<LatLng>) = leg.copy(points = points, color = leg.color.copy(alpha = 0.35f))
    when {
        at == null || index > at.first -> listOf(leg)
        index < at.first -> listOf(faded(leg.points))
        else -> splitAtMeters(leg.points, at.second).let { (behind, ahead) -> listOf(faded(behind), leg.copy(points = ahead)) }
    }
}.filter { it.points.size > 1 }

@Composable
fun clockFormat(): SimpleDateFormat {
    val context = platformContext()
    return remember { SimpleDateFormat(Clock.pattern(context), Locale.getDefault()) }
}

fun SimpleDateFormat.at(seconds: Long): String = if (seconds <= 0) "--:--" else format(Date(seconds * 1000))

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RouteLegs(itinerary: Itinerary, modifier: Modifier = Modifier) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        val legs = itinerary.milestones.filter { it.isTransit || it.durationSeconds >= 60 }
        legs.forEachIndexed { index, leg ->
            if (index > 0) Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
            LegChip(leg)
        }
    }
}

@Composable
fun LegChip(leg: Milestone) {
    if (!leg.isTransit) {
        Row(verticalAlignment = Alignment.Bottom) {
            Icon(Icons.AutoMirrored.Outlined.DirectionsWalk, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            Text("${(leg.durationSeconds / 60).roundToInt().coerceAtLeast(1)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    val line = leg.routeColor()
    val container = line ?: MaterialTheme.colorScheme.surfaceContainerHighest
    val content = when {
        line == null -> MaterialTheme.colorScheme.onSurface
        line.luminance() > 0.45f -> Color.Black
        else -> Color.White
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(leg.icon(), contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
        leg.routeLabel()?.let {
            Text(
                it,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = content,
                maxLines = 1,
                modifier = Modifier.padding(start = 3.dp).clip(RoundedCornerShape(5.dp)).background(container).padding(horizontal = 6.dp, vertical = 1.dp),
            )
        }
    }
}

@Composable
fun LeavesFrom(itinerary: Itinerary, modifier: Modifier = Modifier) {
    val ride = itinerary.milestones.firstOrNull { it.isTransit }?.takeIf { it.departureTime > 0 } ?: return
    val from = ride.departureStop?.takeIf { it.isNotBlank() } ?: return
    Text(
        stringResource(R.string.transit_leaves_from, clockFormat().at(ride.departureTime), from),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

@Composable
fun RouteTimes(itinerary: Itinerary, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(durationLabel(itinerary), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1)
        if (itinerary.arrivalTime > 0) {
            Text(stringResource(R.string.transit_arrives, clockFormat().at(itinerary.arrivalTime)), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 2.dp))
        }
        LeavesFrom(itinerary)
    }
}

@Composable
fun RouteSteps(itinerary: Itinerary, legs: List<MapLeg>, activeLeg: Int? = null, onFocus: (LatLng) -> Unit) {
    val clock = clockFormat()
    val starts = remember(itinerary) {
        var previousEnd = itinerary.departureTime
        itinerary.milestones.map { leg ->
            val start = if (leg.departureTime > 0) leg.departureTime else previousEnd
            previousEnd = if (leg.arrivalTime > 0) leg.arrivalTime else start + leg.durationSeconds.toLong()
            start
        }
    }
    legs.forEachIndexed { index, leg ->
        val milestone = leg.milestone
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (index == activeLeg) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f) else Color.Transparent)
                .clickable { leg.points.firstOrNull()?.let(onFocus) }
                .height(IntrinsicSize.Min)
                .padding(start = Spacing.default, end = 20.dp),
        ) {
            Text(
                clock.at(starts.getOrElse(index) { 0L }),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(52.dp).padding(top = 14.dp),
            )
            Canvas(modifier = Modifier.width(20.dp).fillMaxHeight()) {
                val x = size.width / 2
                val top = 18.dp.toPx()
                drawCircle(leg.color, radius = 6.dp.toPx(), center = Offset(x, top))
                drawCircle(Color.White, radius = 3.dp.toPx(), center = Offset(x, top))
                drawLine(
                    leg.color,
                    Offset(x, top + 7.dp.toPx()),
                    Offset(x, size.height),
                    strokeWidth = 4.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = if (leg.walking) PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 6.dp.toPx())) else null,
                )
            }
            Column(modifier = Modifier.weight(1f).padding(start = Spacing.default, top = Spacing.half, bottom = Spacing.oneHalf)) {
                milestone.departureStop?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.titleSmall) }
                Row(modifier = Modifier.padding(top = Spacing.quarter), verticalAlignment = Alignment.CenterVertically) {
                    LegChip(milestone)
                    Text(milestone.summary, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = Spacing.half))
                }
                val detail = listOfNotNull(
                    milestone.stopCount?.let { stringResource(R.string.transit_map_stops, it) },
                    milestone.arrivalStop?.takeIf { it.isNotBlank() },
                ).joinToString(" · ")
                if (detail.isNotEmpty()) {
                    Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
                }
            }
        }
    }
}

class FavoriteStar(val on: Boolean, val toggle: () -> Unit)

@Composable
fun RemoveTripDialog(trip: SavedTrip, onDone: () -> Unit, onChange: (List<SavedTrip>) -> Unit) = ConfirmDialog(
    title = stringResource(R.string.transit_remove_trip_title),
    onDismissRequest = onDone,
    confirmLabel = stringResource(R.string.transit_remove_trip),
    onConfirm = {
        onChange(SavedTrips.remove(trip))
        onDone()
    },
    dismissLabel = stringResource(R.string.action_cancel),
)

@Composable
fun favoriteStar(trip: SavedTrip?, saved: List<SavedTrip>, visible: Boolean = true, onChange: (List<SavedTrip>) -> Unit): FavoriteStar? {
    var removing by remember { mutableStateOf<SavedTrip?>(null) }
    val savedMessage = stringResource(R.string.transit_trip_saved)
    removing?.takeIf { visible }?.let { kept -> RemoveTripDialog(kept, onDone = { removing = null }, onChange = onChange) }
    if (trip == null) return null
    val kept = saved.firstOrNull { it.sameEnds(trip) }
    return FavoriteStar(on = kept != null) {
        if (kept != null) {
            removing = kept
        } else {
            onChange(SavedTrips.add(trip))
            AppFeedback.show(savedMessage)
        }
    }
}

@Composable
fun FavoriteButton(star: FavoriteStar, modifier: Modifier = Modifier) {
    FilledTonalButton(onClick = star.toggle, modifier = modifier.heightIn(min = 48.dp)) {
        Icon(if (star.on) Icons.Filled.Star else Icons.Outlined.StarOutline, contentDescription = null, modifier = Modifier.size(20.dp))
        Text(stringResource(R.string.transit_favorite), maxLines = 1, modifier = Modifier.padding(start = Spacing.half))
    }
}

fun durationLabel(itinerary: Itinerary): String {
    val seconds = if (itinerary.departureTime > 0 && itinerary.arrivalTime > itinerary.departureTime) {
        itinerary.arrivalTime - itinerary.departureTime
    } else {
        itinerary.milestones.sumOf { it.durationSeconds }.toLong()
    }
    val minutes = (seconds / 60).toInt().coerceAtLeast(1)
    return if (minutes < 60) "$minutes min" else "${minutes / 60} h ${(minutes % 60).toString().padStart(2, '0')} min"
}

fun Milestone.routeColor(): Color? = if (isRail()) serverColor() else null

fun Milestone.serverColor(): Color? {
    val raw = color?.trim()?.removePrefix("#") ?: return null
    if (raw.length != 6) return null
    val value = raw.toLongOrNull(16) ?: return null
    return Color(0xFF000000 or value)
}

fun Milestone.routeLabel(): String? {
    val short = routeShortName?.trim().orEmpty()
    val looksLikeCode = short.isEmpty() ||
        short.equals(vehicleType?.trim(), ignoreCase = true) ||
        short.equals(mode?.trim(), ignoreCase = true) ||
        short.uppercase() in setOf("LOC", "BUS", "METRO", "MÉTRO", "TRAIN", "REM")
    if (!looksLikeCode) return short
    return title?.trim()?.takeIf { it.isNotEmpty() } ?: short.takeIf { it.isNotEmpty() }
}

fun Milestone.isRail(): Boolean {
    val type = (vehicleType ?: mode).orEmpty()
    return listOf("METRO", "MÉTRO", "TRAIN", "REM", "SUBWAY", "RAIL").any { type.contains(it, ignoreCase = true) }
}

fun Milestone.icon(): ImageVector = when {
    !isTransit -> Icons.AutoMirrored.Outlined.DirectionsWalk
    isRail() -> Icons.Outlined.Train
    else -> Icons.Outlined.DirectionsBus
}
