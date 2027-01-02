package app.etsprivate.ios

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.UIKitView
import app.etsprivate.platform.IosContext
import app.etsprivate.transit.TripFollow
import app.etsprivate.transport.Here
import app.etsprivate.transport.LatLng
import app.etsprivate.transport.MapLeg
import app.etsprivate.transport.MapView
import app.etsprivate.transport.TransportPlatform
import app.etsprivate.transport.TransportSnapshot
import app.etsprivate.transport.WidgetTripChoice
import app.etsprivate.transport.fadedBehind
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.useContents
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import platform.CoreGraphics.CGRectMake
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
import platform.MapKit.MKAnnotationProtocol
import platform.MapKit.MKAnnotationView
import platform.MapKit.MKCoordinateRegionMakeWithDistance
import platform.MapKit.MKMapCamera
import platform.MapKit.MKMapRectUnion
import platform.MapKit.MKMapView
import platform.MapKit.MKMapViewDelegateProtocol
import platform.MapKit.MKOverlayProtocol
import platform.MapKit.MKOverlayRenderer
import platform.MapKit.MKPointAnnotation
import platform.MapKit.MKPolyline
import platform.MapKit.MKPolylineRenderer
import platform.MapKit.addOverlay
import platform.MapKit.removeOverlays
import platform.UIKit.UIApplication
import platform.UIKit.UIColor
import platform.UIKit.UIEdgeInsetsMake
import platform.UIKit.UIGestureRecognizer
import platform.UIKit.UIGestureRecognizerStateBegan
import platform.UIKit.UIGestureRecognizerStateEnded
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIView
import platform.UIKit.gestureRecognizers
import platform.UIKit.systemBlueColor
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

    fun last(): LatLng? = if (granted()) manager.location?.point() else null
}

@OptIn(ExperimentalForeignApi::class)
internal fun CLLocation.point(): LatLng = coordinate.useContents { LatLng(latitude, longitude) }

private val positions by lazy { PositionSource() }

@OptIn(ExperimentalForeignApi::class)
class RouteMapDelegate : NSObject(), MKMapViewDelegateProtocol {
    val styles = mutableMapOf<MKPolyline, MapLeg>()
    var drawn: List<MapLeg>? = null
    var framed: List<MapLeg>? = null
    var focused: LatLng? = null
    var recentred = 0
    var followed = false

    var dragged = false
    val rider = MKPointAnnotation()
    var riderShown = false

    override fun mapView(mapView: MKMapView, rendererForOverlay: MKOverlayProtocol): MKOverlayRenderer {
        val line = rendererForOverlay as? MKPolyline ?: return MKOverlayRenderer(rendererForOverlay)
        val leg = styles[line]
        return MKPolylineRenderer(line).apply {
            strokeColor = (leg?.color ?: Color.Gray).toUIColor()
            lineWidth = if (leg?.walking == true) 4.0 else 6.0
            if (leg?.walking == true) lineDashPattern = listOf(NSNumber(int = 2), NSNumber(int = 8))
        }
    }

    override fun mapView(mapView: MKMapView, viewForAnnotation: MKAnnotationProtocol): MKAnnotationView? {
        if (viewForAnnotation !== rider) return null
        return MKAnnotationView(viewForAnnotation, "rider").apply {
            setFrame(CGRectMake(0.0, 0.0, 22.0, 22.0))
            backgroundColor = UIColor.systemBlueColor
            layer.cornerRadius = 11.0
            layer.borderWidth = 3.0
            layer.borderColor = UIColor.whiteColor.CGColor
        }
    }

    override fun mapView(mapView: MKMapView, regionWillChangeAnimated: Boolean) {
        val gestures = (mapView.subviews.firstOrNull() as? UIView)?.gestureRecognizers.orEmpty()
        if (gestures.any { (it as? UIGestureRecognizer)?.state.let { s -> s == UIGestureRecognizerStateBegan || s == UIGestureRecognizerStateEnded } }) dragged = true
    }
}

private fun Color.toUIColor(): UIColor = UIColor.colorWithRed(red.toDouble(), green.toDouble(), blue.toDouble(), alpha.toDouble())

@OptIn(ExperimentalForeignApi::class)
private fun LatLng.coordinate() = CLLocationCoordinate2DMake(lat, lng)

@OptIn(ExperimentalForeignApi::class)
@Composable
private fun RouteMap(view: MapView, modifier: Modifier) {
    val step = view.progress?.let { it.legIndex to (it.alongMeters / 25).toInt() * 25.0 }
    val lines = remember(view.legs, step) { fadedBehind(view.legs, step) }
    UIKitView(
        factory = {
            val delegate = RouteMapDelegate()
            MKMapView().apply {
                this.delegate = delegate

                retainedDelegates[this] = delegate
                showsCompass = true
                setRegion(MKCoordinateRegionMakeWithDistance(SCHOOL.coordinate(), 4_000.0, 4_000.0), animated = false)
            }
        },
        update = { map ->
            val delegate = retainedDelegates[map] ?: return@UIKitView
            map.overrideUserInterfaceStyle = if (view.dark) UIUserInterfaceStyle.UIUserInterfaceStyleDark else UIUserInterfaceStyle.UIUserInterfaceStyleLight

            map.showsUserLocation = positions.granted() && view.rider == null
            view.rider?.let { delegate.rider.setCoordinate(it.coordinate()) }
            if ((view.rider != null) != delegate.riderShown) {
                delegate.riderShown = view.rider != null
                if (delegate.riderShown) map.addAnnotation(delegate.rider) else map.removeAnnotation(delegate.rider)
            }
            if (delegate.drawn != lines) {
                delegate.drawn = lines
                map.removeOverlays(delegate.styles.keys.toList())
                delegate.styles.clear()
                lines.forEach { leg ->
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
                }
            }
            val started = view.following && !delegate.followed
            val stopped = !view.following && delegate.followed
            delegate.followed = view.following
            if (started || view.recentre != delegate.recentred) delegate.dragged = false
            val asked = view.recentre != delegate.recentred
            delegate.recentred = view.recentre

            if (delegate.framed == null || stopped || (!view.following && delegate.framed != view.legs)) {
                delegate.framed = view.legs

                val bounds = delegate.styles.keys.map { it.boundingMapRect }.reduceOrNull { a, b -> MKMapRectUnion(a, b) }
                if (bounds != null) {
                    if (!view.following) dispatch_async(dispatch_get_main_queue()) {
                        map.setVisibleMapRect(bounds, edgePadding = UIEdgeInsetsMake(60.0, 40.0, 40.0, 40.0), animated = false)
                    }
                } else {
                    positions.last()?.let { map.setRegion(MKCoordinateRegionMakeWithDistance(it.coordinate(), 1_500.0, 1_500.0), animated = false) }
                }
            }
            val rider = view.rider ?: positions.last()
            when {
                view.following && !delegate.dragged && rider != null -> map.setCamera(
                    MKMapCamera.cameraLookingAtCenterCoordinate(
                        rider.coordinate(), fromDistance = 700.0, pitch = 45.0, heading = view.bearing?.toDouble() ?: map.camera.heading,
                    ),
                    animated = true,
                )
                asked && rider != null -> map.setRegion(MKCoordinateRegionMakeWithDistance(rider.coordinate(), 600.0, 600.0), animated = true)
            }
            val focus = view.focus
            if (focus != null && focus != delegate.focused) {
                delegate.focused = focus
                delegate.dragged = true
                map.setRegion(MKCoordinateRegionMakeWithDistance(focus.coordinate(), 600.0, 600.0), animated = true)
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
    TransportPlatform.map = { view, modifier -> RouteMap(view, modifier) }
    TransportPlatform.keepScreenOn = { UIApplication.sharedApplication.idleTimerDisabled = it }
    TransportPlatform.tripSettings = {
        WidgetTripChoice { CoroutineScope(Dispatchers.Main).launch { TransportSnapshot.write(IosContext) } }
    }
    TripFollow.host = IosTripHost
}
