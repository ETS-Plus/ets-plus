package app.etsprivate.transit

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import app.etsprivate.transport.LatLng
import app.etsprivate.transport.MapLeg
import app.etsprivate.transport.isRail
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.MultiLineString
import org.maplibre.geojson.MultiPoint
import org.maplibre.geojson.Point

object MaterialColors {
    const val stopFill = 0xFF5F6368.toInt()
    const val stopStroke = 0xFFFFFFFF.toInt()
    const val labelText = 0xFF202124.toInt()
    const val labelHalo = 0xFFFFFFFF.toInt()
}

const val TRIP_SOURCE = "trip"

const val STOP_SOURCE = "stops"

const val POSITION_SOURCE = "position"

const val LINE_STOPS_LAYER = "line-stops"

const val LINE_STOP_LABELS_LAYER = "line-stop-labels"

const val STATION_SOURCE = "stations"

const val POSITION_ICON = "position-beam"

fun Style.addTripLayers(legs: List<MapLeg>, progress: TripPoint?) {
    addSource(GeoJsonSource(TRIP_SOURCE, tripFeatures(legs, progress)))
    addSource(GeoJsonSource(STOP_SOURCE, stopFeatures(legs)))
    addSource(GeoJsonSource(POSITION_SOURCE))
    addSource(GeoJsonSource(STATION_SOURCE))
    addLayer(
        LineLayer("trip-line", TRIP_SOURCE).withProperties(
            PropertyFactory.lineColor(Expression.get("color")),
            PropertyFactory.lineOpacity(Expression.get("opacity")),
            PropertyFactory.lineWidth(6f),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
        ),
    )
    addLayer(
        CircleLayer("trip-stops", STOP_SOURCE).withProperties(
            PropertyFactory.circleColor(MaterialColors.stopStroke),
            PropertyFactory.circleRadius(6f),
            PropertyFactory.circleStrokeColor(Expression.get("color")),
            PropertyFactory.circleStrokeWidth(3f),
        ),
    )

    addLayer(
        CircleLayer(LINE_STOPS_LAYER, "openmaptiles").apply {
            sourceLayer = "poi"
            minZoom = 13f
            setFilter(Expression.literal(false))
        }.withProperties(
            PropertyFactory.circleRadius(4f),
            PropertyFactory.circleColor(MaterialColors.stopFill),
            PropertyFactory.circleStrokeColor(MaterialColors.stopStroke),
            PropertyFactory.circleStrokeWidth(2f),
        ),
    )

    addLayer(
        SymbolLayer("trip-stop-labels", STOP_SOURCE).apply { minZoom = 13.5f }.withProperties(
            PropertyFactory.textField(Expression.get("name")),
            PropertyFactory.textFont(arrayOf("Noto Sans Regular")),
            PropertyFactory.textSize(11f),
            PropertyFactory.textAnchor(Property.TEXT_ANCHOR_BOTTOM),
            PropertyFactory.textOffset(arrayOf(0f, -0.9f)),
            PropertyFactory.textColor(MaterialColors.labelText),
            PropertyFactory.textHaloColor(MaterialColors.labelHalo),
            PropertyFactory.textHaloWidth(1.4f),
            PropertyFactory.textOptional(true),
        ),
    )
    addLayer(
        CircleLayer("stations", STATION_SOURCE).apply { minZoom = 12f }.withProperties(
            PropertyFactory.circleRadius(5f),
            PropertyFactory.circleColor(MaterialColors.stopStroke),
            PropertyFactory.circleStrokeColor(MaterialColors.stopFill),
            PropertyFactory.circleStrokeWidth(3f),
        ),
    )
    addLayer(
        SymbolLayer(LINE_STOP_LABELS_LAYER, STATION_SOURCE).apply { minZoom = 13.5f }.withProperties(
            PropertyFactory.textField(Expression.get("name")),
            PropertyFactory.textFont(arrayOf("Noto Sans Regular")),
            PropertyFactory.textSize(11f),
            PropertyFactory.textAnchor(Property.TEXT_ANCHOR_BOTTOM),
            PropertyFactory.textOffset(arrayOf(0f, -0.8f)),
            PropertyFactory.textColor(MaterialColors.labelText),

            PropertyFactory.textHaloColor(MaterialColors.labelHalo),
            PropertyFactory.textHaloWidth(1.4f),
            PropertyFactory.textAllowOverlap(false),
            PropertyFactory.textOptional(true),
        ),
    )

    addImage(POSITION_ICON, headingBeam())
    RiddenVehicle.entries.forEach { addImage(it.image, vehicleSprite(it)) }
    val onBoard = Expression.neq(
        Expression.get("vehicle"),
        Expression.literal(""),
    )
    fun hiddenOnBoard(shown: Float) = Expression.switchCase(
        onBoard,
        Expression.literal(0f),
        Expression.literal(shown),
    )

    addLayer(
        SymbolLayer("position-heading", POSITION_SOURCE).withProperties(
            PropertyFactory.iconImage(POSITION_ICON),
            PropertyFactory.iconRotate(Expression.get("bearing")),
            PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
            PropertyFactory.iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_MAP),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
            PropertyFactory.iconOpacity(
                Expression.switchCase(
                    onBoard,
                    Expression.literal(0f),
                    Expression.get("facing"),
                    Expression.literal(1f),
                    Expression.literal(0f),
                ),
            ),
        ),
    )

    addLayer(
        CircleLayer("position-shadow", POSITION_SOURCE).withProperties(
            PropertyFactory.circleColor(android.graphics.Color.BLACK),
            PropertyFactory.circleOpacity(hiddenOnBoard(0.18f)),
            PropertyFactory.circleRadius(12f),
            PropertyFactory.circleBlur(0.8f),
            PropertyFactory.circlePitchAlignment(Property.CIRCLE_PITCH_ALIGNMENT_MAP),
        ),
    )

    addLayer(
        CircleLayer("position-dot", POSITION_SOURCE).withProperties(
            PropertyFactory.circleColor(android.graphics.Color.parseColor("#1A73E8")),
            PropertyFactory.circleRadius(8f),
            PropertyFactory.circleStrokeColor(Color.White.toArgb()),
            PropertyFactory.circleStrokeWidth(3f),
            PropertyFactory.circleOpacity(hiddenOnBoard(1f)),
            PropertyFactory.circleStrokeOpacity(hiddenOnBoard(1f)),
            PropertyFactory.circlePitchAlignment(Property.CIRCLE_PITCH_ALIGNMENT_MAP),
        ),
    )

    addLayer(
        SymbolLayer("position-vehicle", POSITION_SOURCE).withProperties(
            PropertyFactory.iconImage(Expression.get("vehicle")),
            PropertyFactory.iconRotate(Expression.get("bearing")),
            PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
            PropertyFactory.iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_MAP),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
            PropertyFactory.iconSize(
                Expression.interpolate(
                    Expression.linear(),
                    Expression.zoom(),
                    Expression.stop(13, 0.45f),
                    Expression.stop(17, 0.8f),
                ),
            ),
        ),
    )

    getLayer("highway-name-minor")?.minZoom = 13.5f
    getLayer("highway-name-path")?.minZoom = 14.5f
    getLayer("highway-name-major")?.minZoom = 11f
}

fun Style.showTrip(legs: List<MapLeg>, progress: TripPoint?) {
    getSourceAs<GeoJsonSource>(TRIP_SOURCE)?.setGeoJson(tripFeatures(legs, progress))
    getSourceAs<GeoJsonSource>(STOP_SOURCE)?.setGeoJson(stopFeatures(legs))
}

fun Style.showPosition(here: LatLng, bearing: Float?, ridden: RiddenVehicle?) {
    getSourceAs<GeoJsonSource>(POSITION_SOURCE)?.setGeoJson(
        Feature.fromGeometry(Point.fromLngLat(here.lng, here.lat)).apply {
            addNumberProperty("bearing", bearing ?: 0f)
            addBooleanProperty("facing", bearing != null)
            addStringProperty("vehicle", ridden?.image ?: "")
        },
    )
}

fun Style.showStopsAlong(legs: List<MapLeg>, riddenLeg: Int?) {
    val ridden = riddenLeg?.let { legs.getOrNull(it)?.takeIf { leg -> leg.milestone.isTransit } }
    val lines = if (ridden != null) listOf(ridden) else legs.filter { it.milestone.isTransit }
    val layer = getLayer(LINE_STOPS_LAYER) as? CircleLayer ?: return
    val busLines = lines.filter { !it.milestone.isRail() }

    val railLines = legs.filter { it.milestone.isRail() }

    val visibility = if (legs.isEmpty()) Property.VISIBLE else Property.NONE
    listOf("poi_transit", "poi_r1", "poi_r7", "poi_r20").forEach { id ->
        getLayer(id)?.setProperties(PropertyFactory.visibility(visibility))
    }

    val tripEnds = legs.filter { it.milestone.isTransit }
        .flatMap { listOfNotNull(it.points.firstOrNull(), it.points.lastOrNull()) }
    val stations = railLines.flatMap { stationsAlong(it.points) }
        .distinct()
        .filterNot { station -> tripEnds.any { distanceMeters(it, station.point) < 120 } }
    getSourceAs<GeoJsonSource>(STATION_SOURCE)?.setGeoJson(
        FeatureCollection.fromFeatures(
            stations.map { station ->
                Feature.fromGeometry(Point.fromLngLat(station.lng, station.lat)).apply {
                    addStringProperty("name", station.name)
                }
            },
        ),
    )

    layer.setFilter(
        busLines.takeIf { it.isNotEmpty() }?.let { lines ->
            val nearLine = onLine(lines, BUS_STOPS, 25)
            if (tripEnds.isEmpty()) {
                nearLine
            } else {
                Expression.all(
                    nearLine,
                    Expression.gt(
                        Expression.distance(
                            MultiPoint.fromLngLats(tripEnds.map { Point.fromLngLat(it.lng, it.lat) }),
                        ),
                        Expression.literal(140),
                    ),
                )
            }
        } ?: Expression.literal(false),
    )
}

fun tripFeatures(legs: List<MapLeg>, progress: TripPoint?): FeatureCollection {
    fun line(points: List<LatLng>, color: String, opacity: Float) =
        Feature.fromGeometry(LineString.fromLngLats(points.map { Point.fromLngLat(it.lng, it.lat) })).apply {
            addStringProperty("color", color)
            addNumberProperty("opacity", opacity)
        }

    val features = mutableListOf<Feature>()
    legs.forEachIndexed { index, leg ->
        val color = leg.color.toHex()
        when {
            progress == null || index > progress.legIndex -> features.add(line(leg.points, color, 1f))
            index < progress.legIndex -> features.add(line(leg.points, color, PASSED_OPACITY))
            else -> {
                val (behind, ahead) = splitAtMeters(leg.points, progress.alongMeters)
                if (behind.size > 1) features.add(line(behind, color, PASSED_OPACITY))
                if (ahead.size > 1) features.add(line(ahead, color, 1f))
            }
        }
    }
    return FeatureCollection.fromFeatures(features)
}

private const val PASSED_OPACITY = 0.3f

fun stopFeatures(legs: List<MapLeg>): FeatureCollection =
    FeatureCollection.fromFeatures(
        legs.filter { it.milestone.isTransit }.flatMap { leg ->
            listOfNotNull(
                leg.points.firstOrNull()?.let { it to leg.milestone.departureStop },
                leg.points.lastOrNull()?.let { it to leg.milestone.arrivalStop },
            ).map { (point, name) ->
                Feature.fromGeometry(Point.fromLngLat(point.lng, point.lat)).apply {
                    addStringProperty("color", leg.color.toHex())
                    addStringProperty("name", name.orEmpty())
                }
            }
        },
    )

fun onLine(lines: List<MapLeg>, subclasses: List<String>, meters: Int): Expression {
    val shape = MultiLineString.fromLineStrings(
        lines.map { line -> LineString.fromLngLats(line.points.map { Point.fromLngLat(it.lng, it.lat) }) },
    )
    return Expression.all(
        Expression.match(
            Expression.get("subclass"),
            Expression.literal(false),
            *subclasses.map { Expression.stop(it, true) }.toTypedArray(),
        ),
        Expression.lt(Expression.distance(shape), Expression.literal(meters)),
    )
}

val BUS_STOPS = listOf("bus_stop", "bus_station")

private fun Color.toHex(): String = String.format("#%06X", 0xFFFFFF and toArgb())
