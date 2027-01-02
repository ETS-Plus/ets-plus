package app.etsprivate.transit

import app.etsprivate.transport.LatLng

data class PositionFix(
    val point: LatLng,
    val bearing: Float?,
    val speed: Float?,

    val accuracy: Float? = null,

    val elapsedMs: Long = 0,

    val provider: String? = null,

    val cached: Boolean = false,
)
