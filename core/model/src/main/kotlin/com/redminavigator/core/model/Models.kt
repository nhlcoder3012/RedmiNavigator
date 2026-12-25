package com.redminavigator.core.model

import kotlinx.coroutines.flow.Flow

/** A WGS84 coordinate. */
data class GeoPoint(val lat: Double, val lon: Double) {
    override fun toString(): String = "%.6f,%.6f".format(java.util.Locale.US, lat, lon)
}

enum class TravelMode(val labelVi: String) {
    MOTORBIKE("Xe máy"),
    CAR("Ô tô"),
    WALK("Đi bộ"),
}

enum class ManeuverType {
    DEPART,
    CONTINUE,
    SLIGHT_LEFT,
    LEFT,
    SHARP_LEFT,
    SLIGHT_RIGHT,
    RIGHT,
    SHARP_RIGHT,
    KEEP_LEFT,
    KEEP_RIGHT,
    UTURN_LEFT,
    UTURN_RIGHT,
    ROUNDABOUT,
    EXIT_ROUNDABOUT,
    VIA,
    ARRIVE,
}

/**
 * A maneuver at a point on the route.
 * @param geometryIndex index into [Route.geometry] of the point where the maneuver happens.
 * @param streetName the street the user is on AFTER the maneuver (if known).
 */
data class Maneuver(
    val type: ManeuverType,
    val geometryIndex: Int,
    val streetName: String? = null,
    val providerText: String? = null,
    val roundaboutExit: Int? = null,
)

data class Route(
    val id: String,
    val geometry: List<GeoPoint>,
    val distanceMeters: Double,
    val durationSeconds: Double,
    val maneuvers: List<Maneuver>,
    val travelMode: TravelMode,
    val provider: String,
)

data class RouteRequest(
    val origin: GeoPoint,
    val destination: GeoPoint,
    val mode: TravelMode,
    val headingDeg: Float? = null,
    val alternatives: Boolean = true,
)

data class PlaceSuggestion(val id: String, val title: String, val subtitle: String)

data class Place(val name: String, val address: String, val location: GeoPoint)

/** One GPS fix. [bearingDeg] and [speedMps] are null when the device does not report them. */
data class LocationFix(
    val point: GeoPoint,
    val accuracyMeters: Float,
    val bearingDeg: Float?,
    val speedMps: Float?,
    val timeMillis: Long,
)

/** A source of location fixes: real GPS or simulation. */
fun interface LocationSource {
    fun updates(): Flow<LocationFix>
}
