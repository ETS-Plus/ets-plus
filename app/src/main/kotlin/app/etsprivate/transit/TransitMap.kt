package app.etsprivate.transit

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.material3.rememberStandardBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.etsprivate.res.R
import app.etsprivate.res.stringResource
import app.etsprivate.settings.Settings
import app.etsprivate.transport.Itinerary
import app.etsprivate.transport.LatLng
import app.etsprivate.transport.MapLeg
import app.etsprivate.transport.SavedTrips
import app.etsprivate.transport.favoriteStar
import app.etsprivate.transport.isRail
import app.etsprivate.transport.plannedTrip
import app.etsprivate.transport.serverColor
import app.etsprivate.ui.AppFeedback
import app.etsprivate.ui.FullScreenLoading
import app.etsprivate.ui.Immersive
import app.etsprivate.ui.groupColor
import app.etsprivate.ui.rememberTimesResumed
import app.etsprivate.ui.theme.AppShapes
import app.etsprivate.ui.theme.Spacing
import app.etsprivate.widget.WidgetData
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng as MapLatLng
import org.maplibre.android.maps.MapLibreMap

private val MONTREAL = LatLng(45.5019, -73.5674)

@SuppressLint("MissingPermission")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransitMapScreen(
    itinerary: Itinerary?,
    onBack: (() -> Unit)?,
    visible: Boolean = true,

    overlay: (@Composable BoxScope.() -> Unit)?,
) {
    val context = LocalContext.current
    val ridePlaceholder = MaterialTheme.colorScheme.primary
    val walkColor = MaterialTheme.colorScheme.outline
    val dark = mapIsDark(visible)

    val trackedLegs = remember(itinerary) { trackLegs(itinerary) { it.isRail() } }
    val legs = remember(trackedLegs, ridePlaceholder, walkColor) {
        trackedLegs.map { tracked ->
            val milestone = tracked.milestone
            MapLeg(milestone, tracked.points, milestone.serverColor() ?: if (milestone.isTransit) ridePlaceholder else walkColor)
        }
    }

    val localTracker = remember(trackedLegs) { TripTracker(trackedLegs) }
    val currentLocalTracker by rememberUpdatedState(localTracker)
    var localFixes by remember { mutableIntStateOf(0) }
    val whereabouts = remember { Whereabouts(context) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { whereabouts.readPermission() }

    LaunchedEffect(Unit) { if (!whereabouts.granted) permission.launch(CurrentPosition.PERMISSIONS) }
    LaunchedEffect(whereabouts.granted) {
        whereabouts.follow { fix ->
            currentLocalTracker.onFix(fix, System.currentTimeMillis())
            localFixes++
        }
    }
    LaunchedEffect(Unit) { whereabouts.followCompass() }
    val position = whereabouts.position
    val bearing = whereabouts.bearing

    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var styleReady by remember { mutableStateOf(false) }

    var centredOnUser by remember { mutableStateOf(itinerary != null) }

    val following = TripFollow.active && itinerary != null

    var cameraFollows by remember { mutableStateOf(true) }

    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(following) {
        while (following) {
            delay(1_000)
            tick++
        }
    }

    val localState = remember(localTracker, localFixes) { localTracker.state }
    val followedHere = following && itinerary != null && TripFollow.isSameTrip(itinerary)
    val tracked = if (followedHere) TripFollow.state else localState
    val progress = tracked?.point

    val nextClass = remember(itinerary) { itinerary?.takeIf { it.endsAtSchool() }?.let { WidgetData.classAfter(context, if (it.arrivalTime > 0) it.arrivalTime * 1000 else System.currentTimeMillis()) } }
    val waitingFor = remember(legs, progress, position, tick) { waitedLeg(legs, progress, position, System.currentTimeMillis() / 1000) }
    val departures = nextDepartures(waitingFor?.takeIf { following }, tick)
    TakeEarlierDeparture(itinerary.takeIf { following }, waitingFor, departures)

    LaunchedEffect(map, styleReady, legs, progress) { if (styleReady) map?.style?.showTrip(legs, progress) }

    val offRoute = tracked?.mode == TrackMode.OFF_ROUTE && progress?.let { trackedLegs.getOrNull(it.legIndex)?.isRail } != true
    val onTransitLeg = !offRoute && progress?.legIndex?.let { legs.getOrNull(it)?.milestone?.isTransit } == true

    val snapped = remember(progress, position, onTransitLeg) {
        if (onTransitLeg) {
            progress?.let { p -> pointAtMeters(legs[p.legIndex].points, p.alongMeters) }
        } else {
            position
        }
    }
    val smoothLat by animateFloatAsState(
        targetValue = (snapped?.lat ?: 0.0).toFloat(),
        animationSpec = if (onTransitLeg) tween(900) else snap(),
        label = "lat",
    )
    val smoothLng by animateFloatAsState(
        targetValue = (snapped?.lng ?: 0.0).toFloat(),
        animationSpec = if (onTransitLeg) tween(900) else snap(),
        label = "lng",
    )

    val effectiveBearing = if (onTransitLeg) {
        progress?.let { p -> bearingAtMeters(legs[p.legIndex].points, p.alongMeters) } ?: bearing
    } else {
        bearing
    }

    val resumed = rememberTimesResumed()

    fun followPose(map: MapLibreMap, at: LatLng) =
        map.pose(at, map.cameraPosition.zoom.coerceAtLeast(17.0), effectiveBearing?.toDouble() ?: map.cameraPosition.bearing, tilt = 45.0)

    LaunchedEffect(following, map, styleReady, visible, position != null, resumed) {
        val ready = map ?: return@LaunchedEffect
        if (!visible || !following || !styleReady) return@LaunchedEffect

        val here = snapped ?: position ?: return@LaunchedEffect
        cameraFollows = true
        ready.animateCamera(CameraUpdateFactory.newCameraPosition(followPose(ready, here)), 600)
    }

    val ridden = progress?.takeIf { following && onTransitLeg && it.alongMeters > 25 }
        ?.let { legs.getOrNull(it.legIndex)?.milestone?.riddenVehicle() }
    LaunchedEffect(map, styleReady, smoothLat, smoothLng, following, effectiveBearing, ridden) {
        val ready = map ?: return@LaunchedEffect
        if (snapped == null) return@LaunchedEffect
        val here = LatLng(smoothLat.toDouble(), smoothLng.toDouble())
        if (!styleReady) return@LaunchedEffect
        ready.style?.showPosition(here, effectiveBearing, ridden)

        val zoom = if (following && cameraFollows) maxOf(ready.cameraPosition.zoom, 17.0) else ready.cameraPosition.zoom
        val close = zoom >= 16.0
        when {
            cameraFollows && (following || close) -> ready.animateCamera(
                CameraUpdateFactory.newCameraPosition(
                    ready.pose(
                        here,
                        zoom,
                        bearing = effectiveBearing?.toDouble()?.takeIf { close } ?: ready.cameraPosition.bearing,
                        tilt = if (following && close) 45.0 else 0.0,
                    ),
                ),
            )
            !centredOnUser && cameraFollows -> {
                centredOnUser = true
                ready.animateCamera(CameraUpdateFactory.newLatLngZoom(MapLatLng(here.lat, here.lng), 16.0))
            }
        }
    }

    LaunchedEffect(map, styleReady, legs, progress?.legIndex) {
        if (styleReady) map?.style?.showStopsAlong(legs, progress?.legIndex)
    }

    val immersive = itinerary != null && onBack != null

    DisposableEffect(visible, dark) {
        val owner = Any()
        if (visible) Immersive.claimStatusBar(owner, light = !dark)
        onDispose { Immersive.releaseStatusBar(owner) }
    }
    val statusTopPx = WindowInsets.statusBars.getTop(LocalDensity.current)

    val density = LocalDensity.current
    var headPx by remember(following) { mutableIntStateOf(0) }
    val navInset = if (immersive) {
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    } else {
        0.dp
    }
    val peek = when {
        itinerary == null -> 0.dp
        headPx == 0 -> (if (following) 112.dp else 236.dp) + navInset

        else -> 48.dp + with(density) { headPx.toDp() } + navInset
    }

    var endsPx by remember { mutableIntStateOf(0) }
    val fitPadding = with(density) {
        val margin = 40.dp.roundToPx()
        intArrayOf(margin, statusTopPx + endsPx + 12.dp.roundToPx() + margin, margin, peek.roundToPx() + margin)
    }
    val currentFit by rememberUpdatedState(fitPadding)

    SideEffect {
        Immersive.snackbarLift = if (immersive && visible) (peek - navInset).coerceAtLeast(0.dp) else 0.dp
    }

    var wasFollowing by remember { mutableStateOf(following) }
    LaunchedEffect(following) {
        val stopped = wasFollowing && !following
        wasFollowing = following
        if (!stopped) return@LaunchedEffect

        delay(280)
        map?.frame(legs.flatMap { it.points }, currentFit, 700, upright = true)
    }

    LaunchedEffect(fitPadding.toList(), styleReady) {
        if (following || itinerary == null || !styleReady) return@LaunchedEffect
        map?.frame(legs.flatMap { it.points }, fitPadding, 300)
    }

    LaunchedEffect(legs, dark) {
        if (legs.isEmpty()) return@LaunchedEffect
        if (!Settings.getPrepareTripsOnWifi(context)) return@LaunchedEffect
        if (!NetworkCost.free(context)) return@LaunchedEffect
        val points = legs.flatMap { it.points }
        MapDownload.downloadTrip(context, points, dark)
    }

    if (following) KeepScreenOn()

    BackHandler(enabled = visible && onBack != null) {
        onBack?.invoke()
    }

    DisposableEffect(immersive, visible) {
        Immersive.hideBottomBar = immersive && visible
        onDispose {
            Immersive.hideBottomBar = false
            Immersive.snackbarLift = 0.dp
        }
    }
    val sheet = rememberBottomSheetScaffoldState(
        bottomSheetState = rememberStandardBottomSheetState(skipHiddenState = true),
    )

    var layoutPx by remember { mutableIntStateOf(0) }
    val peekPx = with(density) { peek.toPx() }
    val revealPx = with(density) { 64.dp.toPx() }
    val stepsShown: () -> Float = {
        val offset = runCatching { sheet.bottomSheetState.requireOffset() }.getOrNull()
        if (offset == null || layoutPx == 0) 0f else ((layoutPx - peekPx - offset) / revealPx).coerceIn(0f, 1f)
    }
    val sheetScope = rememberCoroutineScope()

    val sheetScroll = rememberScrollState()
    LaunchedEffect(sheet) {
        snapshotFlow { sheet.bottomSheetState.targetValue }.collect { target ->
            if (target == SheetValue.PartiallyExpanded && sheetScroll.value > 0) {
                sheetScroll.animateScrollTo(0)
            }
        }
    }

    val toastLift by animateDpAsState(
        if (AppFeedback.hostState.currentSnackbarData != null) 72.dp else 0.dp,
        label = "map-fab-lift",
    )

    var favorites by remember { mutableStateOf(SavedTrips.load()) }
    val star = favoriteStar(plannedTrip(), favorites, visible) { favorites = it }
    val focusOn: (LatLng) -> Unit = { point -> map?.animateCamera(CameraUpdateFactory.newLatLngZoom(MapLatLng(point.lat, point.lng), 16.0)) }
    BottomSheetScaffold(
        modifier = Modifier.layout { measurable, constraints ->
            val extra = statusTopPx
            val tall = if (constraints.hasBoundedHeight) constraints.maxHeight + extra else constraints.maxHeight
            val placeable = measurable.measure(constraints.copy(minHeight = tall, maxHeight = tall))
            layout(placeable.width, constraints.maxHeight) { placeable.place(0, -extra) }
        },
        scaffoldState = sheet,
        sheetPeekHeight = peek,
        sheetContainerColor = groupColor,
        sheetShape = AppShapes.sheet,
        sheetShadowElevation = 8.dp,
        sheetDragHandle = if (itinerary == null) null else ({ BottomSheetDefaults.DragHandle() }),
        containerColor = MaterialTheme.colorScheme.surface,
        sheetContent = {
            val sheetRoom = with(density) { (layoutPx - statusTopPx).coerceAtLeast(0).toDp() } - 48.dp
            if (itinerary != null) Box(modifier = if (layoutPx > 0) Modifier.heightIn(max = sheetRoom) else Modifier) {
                if (following) {
                    FollowSheet(
                        itinerary = itinerary,
                        legs = legs,
                        activeLeg = progress?.legIndex,

                        arrivalTime = itinerary.arrivalTime.takeIf { it > 0 }
                            ?: legs.lastOrNull { it.milestone.arrivalTime > 0 }?.milestone?.arrivalTime
                            ?: 0,
                        remaining = remainingMeters(legs, progress),
                        onStop = {
                            TripFollow.stop(context)
                            cameraFollows = true

                            sheetScope.launch { sheet.bottomSheetState.partialExpand() }
                        },
                        onFocus = focusOn,
                        onHeadHeight = { headPx = it },
                        stepsShown = stepsShown,
                        scroll = sheetScroll,
                        onSteps = { sheetScope.launch { sheet.bottomSheetState.expand() } },
                        nextClass = nextClass,
                    )
                } else {
                    RoutePanel(
                        itinerary = itinerary,
                        legs = legs,
                        onStart = { TripFollow.start(context, itinerary) },
                        onClose = onBack,
                        star = star,
                        onFocus = focusOn,
                        onHeadHeight = { headPx = it },
                        stepsShown = stepsShown,
                        scroll = sheetScroll,
                        nextClass = nextClass,
                    )
                }
            }
        },
    ) {
        Box(modifier = Modifier.fillMaxSize().onSizeChanged { layoutPx = it.height }) {
            MapLibreView(
                dark = dark,
                visible = visible,
                loadColor = MaterialTheme.colorScheme.surface.toArgb(),
                onRelease = {
                    map = null
                    styleReady = false
                },
                onMap = { ready, style ->
                    map = ready

                    ready.uiSettings.isAttributionEnabled = false
                    ready.uiSettings.isLogoEnabled = false

                    ready.uiSettings.isCompassEnabled = false
                    style.addTripLayers(legs, progress)
                    styleReady = true

                    val here = position

                    val followAt = here ?: snapped ?: legs.firstOrNull()?.points?.firstOrNull()
                    if (following && followAt != null) {
                        ready.cameraPosition = ready.pose(followAt, 17.0, tilt = 45.0)
                        centredOnUser = true
                    } else {
                        if (!ready.frame(legs.flatMap { it.points }, currentFit)) {
                            ready.cameraPosition = ready.pose(here ?: MONTREAL, if (here != null) 15.0 else 13.0)
                            if (here != null) centredOnUser = true
                        }
                    }
                    ready.addOnCameraMoveStartedListener { reason ->
                        if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) {
                            cameraFollows = false
                        }
                    }
                },
            )

            val activeLeg = progress?.legIndex?.let { legs.getOrNull(it) }
            if (following) {
                Column(
                    modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(Spacing.default),
                    verticalArrangement = Arrangement.spacedBy(Spacing.half),
                ) {
                    NavigationBanner(
                        leg = activeLeg?.milestone ?: waitingFor?.milestone,
                        departures = departures,
                        onStop = {
                            TripFollow.stop(context)
                            cameraFollows = true
                        },
                    )
                    if (activeLeg != null && progress.legIndex == TripFollow.getOffLeg) GetOffCard(activeLeg.milestone)

                    if (progress?.legIndex == legs.lastIndex && activeLeg?.milestone?.isTransit == false) NextClassCard(nextClass)
                }
            } else if (itinerary != null) {
                RouteEnds(
                    itinerary,
                    onBack,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(Spacing.default)
                        .onSizeChanged { endsPx = it.height },
                )
            } else if (overlay != null) {
                overlay()
            } else if (onBack != null) {
                FilledTonalIconButton(
                    onClick = onBack,
                    modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(Spacing.default).size(48.dp),
                ) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.action_back))
                }
            }

            if (!styleReady) {
                FullScreenLoading(modifier = Modifier.background(MaterialTheme.colorScheme.surface))
            }

            MapCredit(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = Spacing.half, bottom = peek + Spacing.half)
                    .offset(y = -toastLift),
            )
            FloatingActionButton(
                onClick = {
                    val here = position
                    val ready = map
                    cameraFollows = true
                    if (here != null) {
                        ready?.animateCamera(
                            if (following) {
                                CameraUpdateFactory.newCameraPosition(followPose(ready, here))
                            } else {
                                CameraUpdateFactory.newLatLngZoom(MapLatLng(here.lat, here.lng), ready.cameraPosition.zoom.coerceAtLeast(17.0))
                            },
                        )
                    } else if (!whereabouts.granted) {
                        permission.launch(CurrentPosition.PERMISSIONS)
                    }
                },
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = Spacing.oneHalf, bottom = peek + Spacing.oneHalf).offset(y = -toastLift),
            ) {
                Icon(Icons.Outlined.MyLocation, contentDescription = stringResource(R.string.transit_my_position))
            }
        }
    }
}

@Composable
private fun KeepScreenOn() {
    val context = LocalContext.current
    DisposableEffect(Unit) {
        val activity = context as? Activity
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        if (Settings.getMapOnLockScreen(context) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) activity?.setShowWhenLocked(true)
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) activity?.setShowWhenLocked(false)
        }
    }
}
