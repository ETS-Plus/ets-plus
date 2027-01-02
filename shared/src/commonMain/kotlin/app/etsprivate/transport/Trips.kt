package app.etsprivate.transport

import app.etsprivate.json.JSONArray
import app.etsprivate.json.JSONNull
import app.etsprivate.json.JSONObject
import app.etsprivate.platform.Prefs
import app.etsprivate.res.R

data class SavedTrip(val origin: Place, val destination: Place, val name: String? = null) {
    val label: String get() = name?.takeIf { it.isNotBlank() } ?: "${origin.name} → ${destination.name}"

    fun sameEnds(other: SavedTrip) = origin.name == other.origin.name && destination.name == other.destination.name
}

data class TripTime(val at: Long? = null, val arriving: Boolean = false) {
    val isNow: Boolean get() = at == null
}

object SavedTrips {
    private fun prefs() = Prefs("transit_trips")
    private const val KEY = "saved"

    fun load(): List<SavedTrip> = runCatching {
        val raw = prefs().getString(KEY, null) ?: return listOf(toSchool())
        val array = JSONArray(raw)
        (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            SavedTrip(
                placeFromJson(o.getJSONObject("origin")),
                placeFromJson(o.getJSONObject("destination")),
                o.optString("name").ifBlank { null },
            )
        }
    }.getOrDefault(emptyList())

    fun inWidget(): SavedTrip? {
        val trips = load()
        val picked = Prefs("transit_widget").getString("trip", null)
        return trips.firstOrNull { it.label == picked } ?: trips.firstOrNull()
    }

    fun showInWidget(trip: SavedTrip) = Prefs("transit_widget").putString("trip", trip.label)

    private fun save(trips: List<SavedTrip>) {
        val array = JSONArray()
        trips.forEach { trip ->
            array.put(
                JSONObject()
                    .put("origin", placeToJson(trip.origin))
                    .put("destination", placeToJson(trip.destination))
                    .putOpt("name", trip.name),
            )
        }
        prefs().putString(KEY, array.toString())
    }

    fun add(trip: SavedTrip): List<SavedTrip> {
        val updated = listOf(trip) + load().filterNot { it.sameEnds(trip) }
        save(updated)
        return updated
    }

    fun remove(trip: SavedTrip): List<SavedTrip> {
        val updated = load().filterNot { it.sameEnds(trip) }
        save(updated)
        return updated
    }

    fun touch(from: String, to: String): List<SavedTrip> {
        val trips = load()
        val used = trips.firstOrNull { it.origin.name == from && it.destination.name == to } ?: return trips
        if (trips.first() === used) return trips
        val updated = listOf(used) + trips.filterNot { it === used }
        save(updated)
        return updated
    }

    private fun toSchool() = SavedTrip(
        Place(R.string.transit_my_position.text, lieuId = null, lat = null, lng = null),
        Place("ETS, Pavillon A, Rue William, Montréal, QC, Canada", lieuId = "ChIJU4_0wfIbyUwRz0kGq6rQtxs", lat = null, lng = null),
    )

    private fun placeToJson(p: Place) = JSONObject()
        .put("name", p.name)
        .put("lieuId", p.lieuId ?: JSONNull)
        .put("lat", p.lat ?: JSONNull)
        .put("lng", p.lng ?: JSONNull)
        .put("isTransitStop", p.isTransitStop)

    private fun placeFromJson(o: JSONObject) = Place(
        name = o.optString("name"),
        lieuId = o.optString("lieuId").takeIf { it.isNotBlank() && it != "null" },
        lat = if (o.isNull("lat")) null else o.optDouble("lat"),
        lng = if (o.isNull("lng")) null else o.optDouble("lng"),
        isTransitStop = o.optBoolean("isTransitStop", false),
    )
}

object Here {
    var granted: () -> Boolean = { false }

    var request: () -> Unit = {}

    var locate: suspend () -> LatLng? = { null }

    private val HERE_NAMES = setOf("Ma position", "My position")

    fun isHere(place: Place) = place.lieuId == null && place.name in HERE_NAMES

    suspend fun refreshed(place: Place): Place {
        if (!isHere(place)) return place
        val here = locate() ?: return place
        return Place(R.string.transit_my_position.text, null, here.lat, here.lng)
    }

    fun isLost(place: Place) = isHere(place) && place.lat == null
}
