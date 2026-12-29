package app.etsprivate.ios

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.UIKitView
import app.etsprivate.transport.Here
import app.etsprivate.transport.LatLng
import app.etsprivate.transport.MapLeg
import app.etsprivate.transport.TransportPlatform
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.useContents
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import platform.CoreLocation.CLLocation
import platform.CoreLocation.CLLocationCoordinate2D
import platform.CoreLocation.CLLocationCoordinate2DMake
import platform.CoreLocation.CLLocationManager
import platform.CoreLocation.CLLocationManagerDelegateProtocol
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedAlways
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedWhenInUse
import platform.CoreLocation.kCLLocationAccuracyNearestTenMeters
import platform.Foundation.NSError
import platform.Foundation.NSNumber
import platform.MapKit.MKCoordinateRegionMakeWithDistance
import platform.MapKit.MKMapRectUnion
import platform.MapKit.MKMapView
import platform.MapKit.MKMapViewDelegateProtocol
import platform.MapKit.MKOverlayProtocol
import platform.MapKit.MKOverlayRenderer
import platform.MapKit.MKPolyline
import platform.MapKit.MKPolylineRenderer
import platform.MapKit.addOverlay
import platform.MapKit.overlays
import platform.MapKit.removeOverlays
import platform.UIKit.UIColor
import platform.UIKit.UIEdgeInsetsMake
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

private val SCHOOL = LatLng(45.4946, -73.5622)

@OptIn(ExperimentalForeignApi::class)
class PositionSource : NSObject(), CLLocationManagerDelegateProtocol {
    val manager = CLLocationManager().apply { desiredAccuracy = kCLLocationAccuracyNearestTenMeters }
    private var waiting: CompletableDeferred<LatLng?>? = null

    var authorized by mutableStateOf(readStatus())

    private fun readStatus(): Boolean = manager.authorizationStatus.let {
        it == kCLAuthorizationStatusAuthorizedWhenInUse || it == kCLAuthorizationStatusAuthorizedAlways
    }

    fun granted(): Boolean = authorized

    init {
        manager.delegate = this
    }

    override fun locationManagerDidChangeAuthorization(manager: CLLocationManager) {
        authorized = readStatus()
    }

    suspend fun locate(): LatLng? {
        if (!granted()) return null
        val answer = CompletableDeferred<LatLng?>()
        waiting = answer
        manager.requestLocation()

        return withTimeoutOrNull(6_000) { answer.await() } ?: manager.location?.point()
    }

    override fun locationManager(manager: CLLocationManager, didUpdateLocations: List<*>) {
        val newest = didUpdateLocations.lastOrNull() as? CLLocation ?: return
        waiting?.complete(newest.point())
        waiting = null
    }

    override fun locationManager(manager: CLLocationManager, didFailWithError: NSError) {
        waiting?.complete(null)
        waiting = null
    }

    private fun CLLocation.point(): LatLng = coordinate.useContents { LatLng(latitude, longitude) }
}

private val positions by lazy { PositionSource() }

@OptIn(ExperimentalForeignApi::class)
class RouteMapDelegate : NSObject(), MKMapViewDelegateProtocol {
    val styles = mutableMapOf<MKPolyline, MapLeg>()
    var shown: List<MapLeg>? = null
    var focused: LatLng? = null

    override fun mapView(mapView: MKMapView, rendererForOverlay: MKOverlayProtocol): MKOverlayRenderer {
        val line = rendererForOverlay as? MKPolyline ?: return MKOverlayRenderer(rendererForOverlay)
        val leg = styles[line]
        return MKPolylineRenderer(line).apply {
            strokeColor = (leg?.color ?: Color.Gray).toUIColor()
            lineWidth = if (leg?.walking == true) 4.0 else 6.0
            if (leg?.walking == true) lineDashPattern = listOf(NSNumber(int = 2), NSNumber(int = 8))
        }
    }
}

private fun Color.toUIColor(): UIColor = UIColor.colorWithRed(red.toDouble(), green.toDouble(), blue.toDouble(), alpha.toDouble())

@OptIn(ExperimentalForeignApi::class)
@Composable
private fun RouteMap(legs: List<MapLeg>, focus: LatLng?, modifier: Modifier) {
    UIKitView(
        factory = {
            val delegate = RouteMapDelegate()
            MKMapView().apply {
                this.delegate = delegate

                retainedDelegates[this] = delegate
                showsUserLocation = positions.granted()
                showsCompass = true
                val start = SCHOOL
                setRegion(MKCoordinateRegionMakeWithDistance(CLLocationCoordinate2DMake(start.lat, start.lng), 4_000.0, 4_000.0), animated = false)
            }
        },
        update = { map ->
            val delegate = retainedDelegates[map] ?: return@UIKitView
            map.showsUserLocation = positions.granted()
            if (delegate.shown != legs) {
                delegate.shown = legs
                map.removeOverlays(map.overlays)
                delegate.styles.clear()
                var bounds: CValue<platform.MapKit.MKMapRect>? = null
                legs.filter { it.points.size >= 2 }.forEach { leg ->
                    val line = memScoped {
                        val coords = allocArray<CLLocationCoordinate2D>(leg.points.size)
                        leg.points.forEachIndexed { i, p ->
                            coords[i].latitude = p.lat
                            coords[i].longitude = p.lng
                        }
                        MKPolyline.polylineWithCoordinates(coords, leg.points.size.toULong())
                    }
                    delegate.styles[line] = leg
                    map.addOverlay(line)
                    bounds = bounds?.let { MKMapRectUnion(it, line.boundingMapRect) } ?: line.boundingMapRect
                }
                val frame = bounds
                if (frame != null) {
                    dispatch_async(dispatch_get_main_queue()) {
                        map.setVisibleMapRect(frame, edgePadding = UIEdgeInsetsMake(60.0, 40.0, 40.0, 40.0), animated = false)
                    }
                } else if (positions.granted()) {
                    positions.manager.location?.coordinate?.let { here ->
                        map.setRegion(MKCoordinateRegionMakeWithDistance(here, 1_500.0, 1_500.0), animated = false)
                    }
                }
            }
            if (focus != null && focus != delegate.focused) {
                delegate.focused = focus
                map.setRegion(MKCoordinateRegionMakeWithDistance(CLLocationCoordinate2DMake(focus.lat, focus.lng), 600.0, 600.0), animated = true)
            }
        },
        modifier = modifier,
        onRelease = { retainedDelegates.remove(it) },
    )
}

private val retainedDelegates = mutableMapOf<MKMapView, RouteMapDelegate>()

fun installTransport() {
    Here.granted = { positions.granted() }
    Here.request = { positions.manager.requestWhenInUseAuthorization() }
    Here.locate = { positions.locate() }
    TransportPlatform.map = { legs, focus, modifier -> RouteMap(legs, focus, modifier) }
}
