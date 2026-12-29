package app.etsprivate.transport

import app.etsprivate.json.JSONArray
import app.etsprivate.json.JSONObject
import app.etsprivate.platform.Prefs
import app.etsprivate.platform.debugLog
import app.etsprivate.platform.httpClient
import app.etsprivate.time.nowMillis
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.readRawBytes
import io.ktor.http.encodeURLParameter
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import app.etsprivate.cache.mapObjects
import app.etsprivate.platform.isFrench
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.request
import io.ktor.http.HttpMethod
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val BASE = "https://svcchronomobile.artm.quebec"
private const val TOKEN = "/ws/profils/token"

data class Place(val name: String, val lieuId: String?, val lat: Double?, val lng: Double?, val isTransitStop: Boolean = false)

data class LatLng(val lat: Double, val lng: Double)

data class Milestone(
    val summary: String,
    val isTransit: Boolean,
    val mode: String?,
    val routeShortName: String?,

    val title: String?,

    val vehicleType: String?,
    val color: String?,
    val directionTransit: String?,
    val departureStop: String?,
    val arrivalStop: String?,

    val departureTime: Long,
    val arrivalTime: Long,
    val durationSeconds: Double,
    val distanceMeters: Double,

    val polyline: String?,
    val departPoint: LatLng?,
    val arrivePoint: LatLng?,

    val agencyCode: String?,

    val stopCount: Int?,

    val routeId: String? = null,

    val departureStopId: String? = null,
)

data class Vehicle(val tripId: String, val point: LatLng)

data class TripStop(
    val stopId: String,

    val plannedSecond: Int,

    val passing: String?,

    val countdown: String?,
)

data class Itinerary(
    val departureTime: Long,
    val arrivalTime: Long,
    val milestones: List<Milestone>,
)

private fun JSONObject.point(latKey: String, lngKey: String): LatLng? {
    val lat = optDouble(latKey, Double.NaN)
    val lng = optDouble(lngKey, Double.NaN)
    return if (lat.isNaN() || lng.isNaN()) null else LatLng(lat, lng)
}

private fun JSONObject.optText(key: String): String? =
    if (!has(key) || isNull(key)) null else optString(key, "").ifBlank { null }

object Chrono {
    internal val language get() = if (isFrench()) "fr" else "en"

    var onAnswer: ((method: String, path: String, status: Int, sent: Int, received: Int, millis: Long) -> Unit)? = null

    private var accessToken: String? = null
    private val signIn = Mutex()
    private val prefs get() = Prefs("chrono_client")

    private suspend fun authenticate(refused: String? = null) = signIn.withLock {
        if (accessToken != refused) return@withLock
        prefs.getString("refreshToken", null)?.let { stored ->
            val (status, body) = send("POST", TOKEN, """{"refreshToken":"$stored"}""")
            if (status == 200 && runCatching { storeTokens(body) }.isSuccess) return@withLock
            accessToken = null
            check(refused == null || status in 400..404) { "refresh failed: $status" }
        }
        val (signedUp, profile) = send(
            "POST",
            "/ws/profils",
            """{"organisation":"RTM","langue":"$language","abonnementCourrielARTM":false,"abonnementCourrielRTL":false,"abonnementCourrielRTM":false,"abonnementCourrielSTL":false,"version":"1"}""",
        )
        check(signedUp == 201) { "signup failed: $signedUp" }
        val anonymous = JSONObject(profile).getJSONObject("reponse").getString("jetonAnonyme")
        val login = ask("POST", "/ws/profils/authentifier") { setBody("""{"jetonAnonyme":"$anonymous"}""") }
        check(login.status.value == 200) { "login failed: ${login.status.value}" }
        val session = login.headers.getAll("Set-Cookie").orEmpty()
            .flatMap { it.split(',') }
            .map { it.trim() }
            .firstOrNull { it.startsWith("ss-id=") }
            ?.substringAfter("ss-id=")?.substringBefore(";")
        val token = ask("GET", TOKEN) { if (session != null) header("Cookie", "ss-id=$session") }
        check(token.status.value == 200) { "token fetch failed: ${token.status.value}" }
        storeTokens(token.text())
    }

    private fun storeTokens(body: String) {
        val reponse = JSONObject(body).getJSONObject("reponse")
        val access = reponse.getString("accessToken")
        prefs.putString("refreshToken", reponse.getString("refreshToken"))
        accessToken = access
    }

    private suspend fun get(path: String): Pair<Int, String> {
        if (accessToken == null) authenticate()
        val token = accessToken
        val answer = send("GET", path, token = token)
        if (answer.first != 401 || runCatching { authenticate(refused = token) }.isFailure) return answer
        return send("GET", path, token = accessToken)
    }

    private suspend fun send(method: String, path: String, json: String? = null, token: String? = null): Pair<Int, String> {
        val started = nowMillis()
        val response = ask(method, path) {
            if (token != null) header("Authorization", "Bearer $token")
            if (json != null) setBody(json)
        }
        val body = response.text()
        debugLog("Chrono", "$method ${path.substringBefore('?')} -> ${response.status.value}")
        onAnswer?.invoke(method, path, response.status.value, json?.length ?: 0, body.length, nowMillis() - started)
        return response.status.value to body
    }

    private suspend fun ask(method: String, path: String, block: HttpRequestBuilder.() -> Unit): HttpResponse =
        httpClient.request(BASE + path) {
            this.method = HttpMethod.parse(method)
            header("Accept", "application/json")
            if (method == "POST") header("Content-Type", "application/json; charset=utf-8")
            timeout {
                connectTimeoutMillis = 15_000
                socketTimeoutMillis = 15_000
            }
            block()
        }

    suspend fun suggestPlaces(term: String): List<Place> {
        if (term.isBlank()) return emptyList()
        val (status, body) = get("/ws/planificateur/lieux/suggestions?TermeRecherche=${term.encodeURLParameter()}&Langue=$language")
        if (status != 200) return emptyList()
        val array = JSONObject(body).optJSONArray("reponse") ?: JSONArray()
        return (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            Place(o.getString("nom"), o.optText("lieuId"), null, null, o.optBoolean("estTransit", false))
        }
    }

    suspend fun itineraries(origin: Place, destination: Place, departAt: Long? = null, arriveBy: Long? = null): List<Itinerary> {
        val params = StringBuilder("/ws/planificateur/trajets?")
        fun addPlace(prefix: String, p: Place) {
            if (p.lieuId != null) {
                params.append("${prefix}LieuId=${p.lieuId.encodeURLParameter()}&")
            } else if (p.lat != null && p.lng != null) {
                params.append("${prefix}Latitude=${p.lat}&${prefix}Longitude=${p.lng}&")
            }
        }
        addPlace("Origine", origin)
        addPlace("Destination", destination)
        when {
            arriveBy != null -> params.append("HeureArriveeUTC=$arriveBy&")
            departAt != null -> params.append("HeureDepartUTC=$departAt&")
        }
        params.append("UtiliserMetro=true&UtiliserBus=true&UtiliserTrain=true&UtiliserVelo=false&Langue=$language")
        val (status, body) = get(params.toString())
        check(status == 200) { "itinerary request failed: $status" }
        return withContext(Dispatchers.Default) { parseItineraries(body) }
    }

    suspend fun nextDepartures(leg: Milestone, limit: Int = 3): List<Long> {
        val from = leg.departPoint ?: return emptyList()
        val to = leg.arrivePoint ?: return emptyList()
        val route = leg.routeShortName?.trim().orEmpty()
        val found = runCatching {
            itineraries(
                Place(leg.departureStop.orEmpty(), null, from.lat, from.lng),
                Place(leg.arrivalStop.orEmpty(), null, to.lat, to.lng),
                departAt = nowMillis() / 1000,
            )
        }.getOrNull().orEmpty()
        return found.flatMap { it.milestones }
            .filter { it.isTransit && it.departureTime > 0 }
            .filter { route.isEmpty() || it.routeShortName?.trim() == route }
            .map { it.departureTime }
            .distinct()
            .sorted()
            .take(limit)
    }

    suspend fun vehiclePositions(agency: String, routeId: String): List<Vehicle> =
        realtime("/ws/realtime/positions/${agency.encodeURLParameter()}/${routeId.encodeURLParameter()}").mapNotNull { v ->
            val trip = v.optText("voyageID") ?: return@mapNotNull null
            v.point("latitude", "longitude")?.let { Vehicle(trip, it) }
        }

    suspend fun tripStops(agency: String, routeId: String, tripId: String): List<TripStop> =
        realtime("/ws/realtime/infosvoyages/${agency.encodeURLParameter()}/${routeId.encodeURLParameter()}?Voyage=${tripId.encodeURLParameter()}").map { stop ->
            TripStop(
                stopId = stop.optString("arretID"),
                plannedSecond = stop.optInt("heurePlanifieSec", -1),
                passing = stop.optText("heurePassage"),
                countdown = stop.optText("decompte"),
            )
        }

    private suspend fun realtime(path: String): List<JSONObject> {
        val (status, body) = get(path)
        check(status == 200) { "realtime failed: $status" }
        return JSONObject(body).optJSONObject("reponse")?.optJSONArray("data")?.mapObjects { it }.orEmpty()
    }
}

internal fun parseItineraries(body: String): List<Itinerary> {
    val reponse = JSONObject(body).getJSONObject("reponse")
    check(reponse.getString("statut") == "OK") { "planner status: ${reponse.getString("statut")}" }
    val array = reponse.optJSONArray("itineraires") ?: JSONArray()
    return (0 until array.length()).map { i ->
        val it = array.getJSONObject(i)
        val legs = it.optJSONArray("jalons") ?: JSONArray()
        Itinerary(
            departureTime = it.optLong("heureDepart", 0),
            arrivalTime = it.optLong("heureArrivee", 0),
            milestones = (0 until legs.length()).map { j ->
                val m = legs.getJSONObject(j)
                Milestone(
                    summary = m.optString("sommaire", ""),
                    isTransit = m.optBoolean("estTransit", false),
                    mode = m.optText("mode"),
                    routeShortName = m.optText("routeNomCourt"),
                    title = m.optText("titre"),
                    vehicleType = m.optText("typeVehicule"),
                    color = m.optText("couleur"),
                    directionTransit = m.optText("directionTransit"),
                    departureStop = m.optText("arretDepart"),
                    arrivalStop = m.optText("arretArrivee"),
                    departureTime = m.optLong("heureDepart", 0),
                    arrivalTime = m.optLong("heureArrivee", 0),
                    durationSeconds = m.optDouble("dureeSecondes", 0.0),
                    distanceMeters = m.optDouble("distanceMetres", 0.0),
                    polyline = m.optText("pointsPolyligne"),
                    departPoint = m.point("departLatitude", "departLongitude"),
                    arrivePoint = m.point("arriveeLatitude", "arriveeLongitude"),
                    agencyCode = m.optText("agenceCode"),
                    stopCount = m.optInt("nbArrets", 0).takeIf { n -> n > 0 },
                    routeId = m.optText("routeID"),
                    departureStopId = m.optText("arretDepartID"),
                )
            },
        )
    }
}

private suspend fun HttpResponse.text(): String = decodeBody(readRawBytes())

internal fun decodeBody(bytes: ByteArray): String {
    val utf8 = bytes.decodeToString()
    val decoded = if (utf8.contains('�')) latin1(bytes) else utf8
    return repairMojibake(decoded)
}

private fun latin1(bytes: ByteArray): String = buildString(bytes.size) { bytes.forEach { append((it.toInt() and 0xFF).toChar()) } }

internal fun repairMojibake(text: String): String {
    if (!text.contains('Ã') && !text.contains('Â')) return text
    if (text.any { it.code > 0xFF }) return text
    val repaired = ByteArray(text.length) { text[it].code.toByte() }.decodeToString()
    if (repaired.contains('�')) return text
    val before = text.count { it == 'Ã' || it == 'Â' }
    val after = repaired.count { it == 'Ã' || it == 'Â' }
    return if (after < before) repaired else text
}

fun decodePolyline(encoded: String): List<LatLng> {
    val points = mutableListOf<LatLng>()
    var index = 0
    var lat = 0
    var lng = 0
    while (index < encoded.length) {
        fun nextValue(): Int {
            var result = 0
            var shift = 0
            var byte: Int
            do {
                byte = encoded[index++].code - 63
                result = result or ((byte and 0x1f) shl shift)
                shift += 5
            } while (byte >= 0x20 && index < encoded.length)
            return if (result and 1 != 0) (result shr 1).inv() else result shr 1
        }
        lat += nextValue()
        if (index >= encoded.length && points.isEmpty()) break
        lng += nextValue()
        points.add(LatLng(lat / 1e5, lng / 1e5))
    }
    return points
}
