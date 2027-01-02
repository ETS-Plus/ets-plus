package app.etsprivate.transit

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.etsprivate.transport.Here
import app.etsprivate.transport.TransportScreen
import app.etsprivate.ui.Immersive
import app.etsprivate.ui.theme.Spacing

@Composable
fun TransitScreen(
    visible: Boolean = true,
) {
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}
    Here.request = { permission.launch(CurrentPosition.PERMISSIONS) }
    TransportScreen(
        visible = visible,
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
                onBack = {
                    Immersive.hideBottomBar = false
                    onBack()
                },
                overlay = null,
            )
        },
    )
}
