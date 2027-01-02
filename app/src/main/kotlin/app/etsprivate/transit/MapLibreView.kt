package app.etsprivate.transit

import android.content.Context
import android.view.ContextThemeWrapper
import android.view.View
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import app.etsprivate.res.R
import app.etsprivate.transport.LatLng
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.constants.MapLibreConstants
import org.maplibre.android.geometry.LatLng as MapLatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

@Composable
fun MapLibreView(
    dark: Boolean,
    visible: Boolean,
    loadColor: Int,
    onRelease: () -> Unit,
    onMap: (MapLibreMap, Style) -> Unit,
) {
    val context = mapContext(LocalContext.current)
    val styleUrl = mapStyleUrl(dark)

    remember { MapLibre.getInstance(mapContext(context.applicationContext)) }

    val mapView = remember {
        MapView(context, MapLibreMapOptions.createFromAttributes(context).foregroundLoadColor(loadColor))
    }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        mapView.onCreate(null)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        mapView.onStart()
        mapView.onResume()
        onDispose {
            onRelease()
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onPause()
            mapView.onStop()
            mapView.onDestroy()
        }
    }

    LaunchedEffect(styleUrl) {
        mapView.getMapAsync { map ->
            map.setStyle(styleUrl) { style -> onMap(map, style) }
        }
    }

    AndroidView(
        factory = { mapView },
        modifier = Modifier.fillMaxSize(),
        update = { view -> view.visibility = if (visible) View.VISIBLE else View.INVISIBLE },
    )
}

fun mapStyleUrl(dark: Boolean): String =
    if (dark) "https://tiles.openfreemap.org/styles/dark" else "https://tiles.openfreemap.org/styles/bright"

private fun mapContext(context: Context): Context =
    ContextThemeWrapper(context, com.google.android.material.R.style.Theme_MaterialComponents_DayNight_NoActionBar)

fun MapLibreMap.pose(at: LatLng, zoom: Double, bearing: Double = cameraPosition.bearing, tilt: Double = 0.0): CameraPosition =
    CameraPosition.Builder().target(MapLatLng(at.lat, at.lng)).zoom(zoom).bearing(bearing).tilt(tilt).build()

fun MapLibreMap.frame(points: List<LatLng>, padding: IntArray, millis: Int = MapLibreConstants.ANIMATION_DURATION, upright: Boolean = false): Boolean {
    val bounds = points.boundsOrNull() ?: return false
    val (l, t, r, b) = padding
    val fit = if (upright) CameraUpdateFactory.newLatLngBounds(bounds, 0.0, 0.0, l, t, r, b) else CameraUpdateFactory.newLatLngBounds(bounds, l, t, r, b)
    animateCamera(fit, millis)
    return true
}

fun List<LatLng>.boundsOrNull(): LatLngBounds? {
    if (isEmpty()) return null
    val north = maxOf { it.lat } + 0.001
    val south = minOf { it.lat } - 0.001
    val east = maxOf { it.lng } + 0.001
    val west = minOf { it.lng } - 0.001
    return runCatching { LatLngBounds.from(north, east, south, west) }.getOrNull()
}
