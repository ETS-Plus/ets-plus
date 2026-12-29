package app.etsprivate.transit

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sqrt
import app.etsprivate.transport.LatLng

fun distanceMeters(a: LatLng, b: LatLng): Double {
    val earthRadius = 6_371_000.0
    val dLat = (b.lat - a.lat) * PI / 180.0
    val dLng = (b.lng - a.lng) * PI / 180.0
    val meanLat = (a.lat + b.lat) / 2.0 * PI / 180.0
    val x = dLng * cos(meanLat)
    return earthRadius * sqrt(x * x + dLat * dLat)
}
