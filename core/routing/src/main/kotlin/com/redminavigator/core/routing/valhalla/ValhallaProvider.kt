package com.redminavigator.core.routing.valhalla

import com.redminavigator.core.model.GeoPoint
import com.redminavigator.core.model.Maneuver
import com.redminavigator.core.model.ManeuverType
import com.redminavigator.core.model.Route
import com.redminavigator.core.model.RouteRequest
import com.redminavigator.core.model.TravelMode
import com.redminavigator.core.navigation.PolylineCodec
import com.redminavigator.core.routing.RoutingException
import com.redminavigator.core.routing.RoutingProvider
import com.redminavigator.core.routing.executeWithRetry
import com.redminavigator.core.routing.json
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Valhalla /route (https://valhalla.github.io/valhalla/api/turn-by-turn/api-reference).
 * Motorbike = costing "motor_scooter" (suits most motorbikes in Vietnam, avoids motorways).
 * Use a SELF-HOSTED server; do not use public demo servers for real use.
 */
class ValhallaProvider(
    baseUrl: String,
    private val client: OkHttpClient,
) : RoutingProvider {

    override val name = "Valhalla"
    private val url = baseUrl.trimEnd('/').toHttpUrl().newBuilder().addPathSegment("route").build()

    override suspend fun route(request: RouteRequest): Result<List<Route>> = runCatching {
        val costing = when (request.mode) {
            TravelMode.MOTORBIKE -> "motor_scooter"
            TravelMode.CAR -> "auto"
            TravelMode.WALK -> "pedestrian"
        }
        val body = buildJsonObject {
            putJsonArray("locations") {
                addJsonObject {
                    put("lat", request.origin.lat); put("lon", request.origin.lon)
                    request.headingDeg?.let { put("heading", it.toInt()); put("heading_tolerance", 60) }
                }
                addJsonObject { put("lat", request.destination.lat); put("lon", request.destination.lon) }
            }
            put("costing", costing)
            if (request.alternatives) put("alternates", 2)
            putJsonObject("directions_options") { put("units", "kilometers") }
        }.toString()
        val res = client.executeWithRetry(
            Request.Builder().url(url).post(body.toRequestBody("application/json".toMediaType())).build()
        )
        if (res.code != 200) {
            throw RoutingException("Valhalla HTTP ${res.code}: ${res.body.take(160)}")
        }
        parse(res.body, request.mode)
    }

    companion object {
        internal fun typeOf(t: Int): ManeuverType = when (t) {
            1, 2, 3 -> ManeuverType.DEPART
            4, 5, 6 -> ManeuverType.ARRIVE
            9, 18, 20 -> ManeuverType.SLIGHT_RIGHT
            10 -> ManeuverType.RIGHT
            11 -> ManeuverType.SHARP_RIGHT
            12 -> ManeuverType.UTURN_RIGHT
            13 -> ManeuverType.UTURN_LEFT
            14 -> ManeuverType.SHARP_LEFT
            15 -> ManeuverType.LEFT
            16, 19, 21 -> ManeuverType.SLIGHT_LEFT
            23 -> ManeuverType.KEEP_RIGHT
            24 -> ManeuverType.KEEP_LEFT
            26 -> ManeuverType.ROUNDABOUT
            27 -> ManeuverType.EXIT_ROUNDABOUT
            else -> ManeuverType.CONTINUE
        }

        internal fun parse(body: String, mode: TravelMode): List<Route> {
            val resp = json.decodeFromString(ValhallaResponse.serializer(), body)
            val trips = listOfNotNull(resp.trip) + resp.alternates.mapNotNull { it.trip }
            if (trips.isEmpty()) throw RoutingException("Không tìm thấy tuyến đường")
            return trips.mapIndexedNotNull { i, trip ->
                val geometry = ArrayList<GeoPoint>()
                val maneuvers = ArrayList<Maneuver>()
                for (leg in trip.legs) {
                    val offset = if (geometry.isEmpty()) 0 else geometry.size - 1
                    val pts = PolylineCodec.decode(leg.shape, 6)
                    if (geometry.isEmpty()) geometry += pts else geometry += pts.drop(1)
                    leg.maneuvers.forEach { m ->
                        maneuvers += Maneuver(
                            type = typeOf(m.type),
                            geometryIndex = offset + m.beginShapeIndex,
                            streetName = m.streetNames.firstOrNull(),
                            providerText = m.instruction,
                            roundaboutExit = m.roundaboutExitCount,
                        )
                    }
                }
                if (geometry.size < 2) return@mapIndexedNotNull null
                Route(
                    id = "valhalla-$i-${System.nanoTime()}",
                    geometry = geometry,
                    distanceMeters = trip.summary.length * 1000.0,
                    durationSeconds = trip.summary.time,
                    maneuvers = maneuvers,
                    travelMode = mode,
                    provider = "Valhalla",
                )
            }
        }
    }
}

@Serializable
internal data class ValhallaResponse(
    val trip: Trip? = null,
    val alternates: List<Alternate> = emptyList(),
)

@Serializable
internal data class Alternate(val trip: Trip? = null)

@Serializable
internal data class Trip(
    val legs: List<Leg> = emptyList(),
    val summary: Summary = Summary(),
)

@Serializable
internal data class Summary(val length: Double = 0.0, val time: Double = 0.0)

@Serializable
internal data class Leg(
    val shape: String = "",
    val maneuvers: List<ValhallaManeuver> = emptyList(),
)

@Serializable
internal data class ValhallaManeuver(
    val type: Int = 0,
    val instruction: String? = null,
    @SerialName("begin_shape_index") val beginShapeIndex: Int = 0,
    @SerialName("street_names") val streetNames: List<String> = emptyList(),
    @SerialName("roundabout_exit_count") val roundaboutExitCount: Int? = null,
)
