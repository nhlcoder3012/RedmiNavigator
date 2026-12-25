package com.redminavigator.core.routing.vietmap

import com.redminavigator.core.model.GeoPoint
import com.redminavigator.core.model.Maneuver
import com.redminavigator.core.model.ManeuverType
import com.redminavigator.core.model.Place
import com.redminavigator.core.model.PlaceSuggestion
import com.redminavigator.core.model.Route
import com.redminavigator.core.model.RouteRequest
import com.redminavigator.core.model.TravelMode
import com.redminavigator.core.navigation.PolylineCodec
import com.redminavigator.core.routing.PlaceSearchProvider
import com.redminavigator.core.routing.RoutingException
import com.redminavigator.core.routing.RoutingProvider
import com.redminavigator.core.routing.executeWithRetry
import com.redminavigator.core.routing.json
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale

/**
 * Vietmap Maps API v4 (https://maps.vietmap.vn/docs/map-api/overview/).
 * - Route v4: vehicle=motorcycle|car. There is no walking profile.
 * - Autocomplete v4 (no coordinates) -> Place v4 (has lat/lng).
 */
class VietmapProvider(
    baseUrl: String,
    private val apiKey: String,
    private val client: OkHttpClient,
) : RoutingProvider, PlaceSearchProvider {

    override val name = "Vietmap"
    private val base: HttpUrl = baseUrl.trimEnd('/').toHttpUrl()

    override suspend fun route(request: RouteRequest): Result<List<Route>> = runCatching {
        val vehicle = when (request.mode) {
            TravelMode.MOTORBIKE -> "motorcycle"
            TravelMode.CAR -> "car"
            TravelMode.WALK -> throw RoutingException(
                "Vietmap chưa hỗ trợ đi bộ. Hãy cấu hình Valhalla (ROUTING_PROVIDER=valhalla) để đi bộ."
            )
        }
        val url = base.newBuilder()
            .addPathSegments("api/route/v4")
            .addQueryParameter("apikey", apiKey)
            .addQueryParameter("point", latLng(request.origin))
            .addQueryParameter("point", latLng(request.destination))
            .addQueryParameter("vehicle", vehicle)
            .addQueryParameter("points_encoded", "true")
            .addQueryParameter("alternative", request.alternatives.toString())
            .apply { request.headingDeg?.let { addQueryParameter("heading", it.toInt().toString()) } }
            .build()
        val res = client.executeWithRetry(Request.Builder().url(url).get().build())
        checkHttp(res.code, res.body)
        parseRoute(res.body, request.mode)
    }

    override suspend fun autocomplete(text: String, focus: GeoPoint?): Result<List<PlaceSuggestion>> = runCatching {
        if (text.trim().length < 2) return@runCatching emptyList()
        val url = base.newBuilder()
            .addPathSegments("api/autocomplete/v4")
            .addQueryParameter("apikey", apiKey)
            .addQueryParameter("text", text.trim())
            .addQueryParameter("display_type", "5")
            .apply { focus?.let { addQueryParameter("focus", latLng(it)) } }
            .build()
        val res = client.executeWithRetry(Request.Builder().url(url).get().build(), attempts = 2)
        checkHttp(res.code, res.body)
        parseAutocomplete(res.body)
    }

    override suspend fun details(suggestion: PlaceSuggestion): Result<Place> = runCatching {
        val url = base.newBuilder()
            .addPathSegments("api/place/v4")
            .addQueryParameter("apikey", apiKey)
            .addQueryParameter("refid", suggestion.id)
            .build()
        val res = client.executeWithRetry(Request.Builder().url(url).get().build())
        checkHttp(res.code, res.body)
        parsePlace(res.body, suggestion)
    }

    companion object {
        private fun latLng(p: GeoPoint) = String.format(Locale.US, "%.6f,%.6f", p.lat, p.lon)

        internal fun checkHttp(code: Int, body: String) {
            when (code) {
                200 -> return
                401 -> throw RoutingException("Vietmap từ chối truy cập (401). Kiểm tra API key.")
                423 -> throw RoutingException(
                    "Vietmap: key hết hạn mức, chưa bật API hoặc đang dùng nhầm tilemap key (423). ${body.take(120)}"
                )
                400 -> throw RoutingException("Yêu cầu không hợp lệ (400): ${body.take(160)}")
                else -> throw RoutingException("Lỗi Vietmap HTTP $code")
            }
        }

        /** GraphHopper-compatible sign (Vietmap only shows samples 0/2/4; verify on real data). */
        internal fun signToType(sign: Int): ManeuverType = when (sign) {
            -98, -8 -> ManeuverType.UTURN_LEFT
            8 -> ManeuverType.UTURN_RIGHT
            -7 -> ManeuverType.KEEP_LEFT
            7 -> ManeuverType.KEEP_RIGHT
            -6 -> ManeuverType.EXIT_ROUNDABOUT
            6 -> ManeuverType.ROUNDABOUT
            -3 -> ManeuverType.SHARP_LEFT
            -2 -> ManeuverType.LEFT
            -1 -> ManeuverType.SLIGHT_LEFT
            1 -> ManeuverType.SLIGHT_RIGHT
            2 -> ManeuverType.RIGHT
            3 -> ManeuverType.SHARP_RIGHT
            4 -> ManeuverType.ARRIVE
            5 -> ManeuverType.VIA
            else -> ManeuverType.CONTINUE
        }

        internal fun parseRoute(body: String, mode: TravelMode): List<Route> {
            val resp = json.decodeFromString(RouteResponse.serializer(), body)
            if (resp.code != null && resp.code != "OK") {
                throw RoutingException(
                    when (resp.code) {
                        "ZERO_RESULTS" -> "Không tìm thấy đường đi phù hợp cho ${mode.labelVi.lowercase()}"
                        "OVER_DAILY_LIMIT" -> "Vietmap: đã vượt hạn mức trong ngày"
                        else -> "Vietmap trả lỗi ${resp.code}"
                    }
                )
            }
            if (resp.paths.isEmpty()) throw RoutingException("Không tìm thấy tuyến đường")
            return resp.paths.mapIndexedNotNull { i, path ->
                val pts = path.points?.let { PolylineCodec.decode(it, 5) } ?: return@mapIndexedNotNull null
                if (pts.size < 2) return@mapIndexedNotNull null
                val maneuvers = path.instructions.mapIndexed { idx, ins ->
                    val type = if (idx == 0) ManeuverType.DEPART else signToType(ins.sign)
                    Maneuver(
                        type = type,
                        geometryIndex = (ins.interval.firstOrNull() ?: 0).coerceIn(0, pts.lastIndex),
                        streetName = ins.streetName?.takeIf { it.isNotBlank() },
                        providerText = ins.text?.takeIf { it.isNotBlank() },
                    )
                }.let { list ->
                    if (list.none { it.type == ManeuverType.ARRIVE }) list + Maneuver(ManeuverType.ARRIVE, pts.lastIndex) else list
                }
                Route(
                    id = "vietmap-$i-${System.nanoTime()}",
                    geometry = pts,
                    distanceMeters = path.distance,
                    durationSeconds = path.time / 1000.0,
                    maneuvers = maneuvers,
                    travelMode = mode,
                    provider = "Vietmap",
                )
            }
        }

        internal fun parseAutocomplete(body: String): List<PlaceSuggestion> =
            json.decodeFromString(kotlinx.serialization.builtins.ListSerializer(AutocompleteItem.serializer()), body)
                .filter { !it.refId.isNullOrBlank() }
                .map {
                    PlaceSuggestion(
                        id = it.refId!!,
                        title = it.name?.takeIf { n -> n.isNotBlank() } ?: it.display.orEmpty(),
                        subtitle = it.address ?: it.display.orEmpty(),
                    )
                }

        internal fun parsePlace(body: String, s: PlaceSuggestion): Place {
            val p = json.decodeFromString(PlaceResponse.serializer(), body)
            val lat = p.lat ?: throw RoutingException("Địa điểm không có tọa độ")
            val lng = p.lng ?: throw RoutingException("Địa điểm không có tọa độ")
            return Place(
                name = p.name?.takeIf { it.isNotBlank() } ?: s.title,
                address = p.display ?: s.subtitle,
                location = GeoPoint(lat, lng),
            )
        }
    }
}

@Serializable
internal data class RouteResponse(
    val code: String? = null,
    val messages: JsonElement? = null,
    val paths: List<RoutePath> = emptyList(),
)

@Serializable
internal data class RoutePath(
    val distance: Double = 0.0,
    val time: Long = 0,
    val points: String? = null,
    val instructions: List<RouteInstruction> = emptyList(),
)

@Serializable
internal data class RouteInstruction(
    val distance: Double = 0.0,
    val sign: Int = 0,
    val interval: List<Int> = emptyList(),
    val text: String? = null,
    val time: Long = 0,
    @SerialName("street_name") val streetName: String? = null,
)

@Serializable
internal data class AutocompleteItem(
    @SerialName("ref_id") val refId: String? = null,
    val name: String? = null,
    val address: String? = null,
    val display: String? = null,
)

@Serializable
internal data class PlaceResponse(
    val display: String? = null,
    val name: String? = null,
    val address: String? = null,
    val lat: Double? = null,
    val lng: Double? = null,
)
