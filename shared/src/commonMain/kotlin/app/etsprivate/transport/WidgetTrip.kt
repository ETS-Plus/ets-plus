package app.etsprivate.transport

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.etsprivate.res.R
import app.etsprivate.res.stringResource
import app.etsprivate.ui.SettingsGroup
import app.etsprivate.ui.SettingsItem
import app.etsprivate.ui.Trailing

@Composable
fun WidgetTripChoice(onPicked: () -> Unit = {}) {
    val trips = remember { SavedTrips.load() }
    if (trips.isEmpty()) return
    var picked by remember { mutableStateOf(SavedTrips.inWidget()?.label) }
    SettingsGroup(header = stringResource(R.string.widget_trip)) {
        trips.forEach { trip ->
            row {
                SettingsItem(
                    it, title = trip.label, trailing = Trailing.Radio(picked == trip.label),
                    onClick = {
                        picked = trip.label
                        SavedTrips.showInWidget(trip)
                        onPicked()
                    },
                )
            }
        }
    }
}
