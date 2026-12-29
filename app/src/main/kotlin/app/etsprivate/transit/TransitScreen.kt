package app.etsprivate.transit

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import app.etsprivate.transport.Here
import app.etsprivate.transport.TransportScreen
import app.etsprivate.ui.Immersive
import app.etsprivate.ui.theme.Spacing

@Composable
fun TransitScreen(
    rootPage: String? = null,

    visible: Boolean = true,
) {
    val context = LocalContext.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}
    Here.request = { permission.launch(CurrentPosition.PERMISSIONS) }
    TransportScreen(
        visible = visible,
        following = TripFollow.trip.takeIf { TripFollow.active },
        onOpen = { trip ->
            val resumed = TripFollow.trip.takeIf { TripFollow.active && TripFollow.isSameTrip(trip) }
            if (TripFollow.active && resumed == null) TripFollow.stop(context)

            Immersive.hideBottomBar = true
            resumed ?: trip
        },
        home = { search ->
            TransitMapScreen(
                itinerary = null,
                onBack = null,
                visible = visible,

                overlay = { Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = Spacing.half)) { search() } },
            )
        },
        route = { trip, onBack ->
            TransitMapScreen(
                itinerary = if (TripFollow.active) TripFollow.trip else trip,
                visible = visible,

                onBack = if (rootPage != null) null else ({
                    Immersive.hideBottomBar = false
                    onBack()
                }),
                overlay = null,
            )
        },
    )
}
