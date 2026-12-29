package app.etsprivate.transit

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withTimeoutOrNull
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

private fun Location.asFix(cached: Boolean = false): PositionFix = PositionFix(
    point = LatLng(latitude, longitude),
    bearing = if (hasBearing()) bearing else null,
    speed = if (hasSpeed()) speed else null,
    accuracy = if (hasAccuracy()) accuracy else null,
    elapsedMs = elapsedRealtimeNanos / 1_000_000,
    provider = provider,
    cached = cached,
)

object CurrentPosition {
    val PERMISSIONS = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

    fun granted(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun updates(context: Context): Flow<PositionFix> = callbackFlow {
        if (!granted(context)) {
            close()
            return@callbackFlow
        }
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        if (manager == null) {
            close()
            return@callbackFlow
        }
        val listener = LocationListener { location -> trySend(location.asFix()) }

        val providers = buildList {
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
        }.filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
        providers.forEach { provider ->
            runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
                ?.let { trySend(it.asFix(cached = true)) }

            runCatching { manager.requestLocationUpdates(provider, 1_000L, 0f, listener, Looper.getMainLooper()) }
        }
        awaitClose { runCatching { manager.removeUpdates(listener) } }
    }

    suspend fun locate(context: Context): LatLng? {
        if (!granted(context)) return null

        return withTimeoutOrNull(5_000) { updates(context).firstOrNull { !it.cached } }?.point ?: lastKnown(context)
    }

    fun lastKnown(context: Context): LatLng? {
        if (!granted(context)) return null
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        return runCatching {
            manager.allProviders
                .mapNotNull { provider ->
                    @Suppress("MissingPermission")
                    runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
                }
                .maxByOrNull(Location::getTime)
                ?.let { LatLng(it.latitude, it.longitude) }
        }.getOrNull()
    }
}
