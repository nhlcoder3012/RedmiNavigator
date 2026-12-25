package com.redminavigator.core.navigation

import com.redminavigator.core.model.LocationFix
import com.redminavigator.core.model.LocationSource
import com.redminavigator.core.model.Route
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Simulated GPS moving along the current route, for testing on a phone/emulator without
 * going outside. It is NOT real GPS: the UI must clearly show that it is in simulation mode.
 *
 * @param currentRoute returns the route currently being navigated. After a reroute the
 *   simulator switches to the new route, continuing from the current position.
 * @param detourAtMeters if set, the first time this distance is reached the simulated
 *   user drifts 120 m sideways off the route, to test off-route detection and rerouting.
 */
class RouteSimulator(
    private val currentRoute: () -> Route?,
    private val speedMps: Double = 8.3, // ~30 km/h, a typical urban motorbike speed
    private val intervalMillis: Long = 1_000,
    private val noiseMeters: Double = 3.0,
    private val detourAtMeters: Double? = null,
    private val clock: () -> Long = System::currentTimeMillis,
    private val random: Random = Random(42),
) : LocationSource {

    override fun updates(): Flow<LocationFix> = flow {
        var routeId: String? = null
        var geometry: RouteGeometry? = null
        var along = 0.0
        var detourOffset = 0.0
        var detourDone = false
        var lastPoint = currentRoute()?.geometry?.firstOrNull()
        while (true) {
            val route = currentRoute() ?: break
            if (route.id != routeId) {
                routeId = route.id
                val g = RouteGeometry(route.geometry)
                geometry = g
                along = lastPoint?.let { g.project(it).distanceAlong } ?: 0.0
                if (detourOffset > 0) { detourOffset = 0.0; detourDone = true }
            }
            val g = geometry ?: break
            if (along > g.totalLength) {
                emit(LocationFix(route.geometry.last(), 5f, null, 0f, clock()))
                delay(intervalMillis)
                continue
            }
            val onRoute = g.pointAt(along)
            val bearing = g.bearingAt(along)
            if (detourAtMeters != null && !detourDone && along >= detourAtMeters) {
                detourOffset = (detourOffset + 25).coerceAtMost(120.0)
            }
            val perp = Math.toRadians(bearing + 90)
            val east = detourOffset * sin(perp) + random.nextDouble(-noiseMeters, noiseMeters)
            val north = detourOffset * cos(perp) + random.nextDouble(-noiseMeters, noiseMeters)
            val p = Geo.offset(onRoute, east, north)
            lastPoint = p
            emit(LocationFix(p, 5f, bearing.toFloat(), speedMps.toFloat(), clock()))
            delay(intervalMillis)
            along += speedMps * intervalMillis / 1000.0
        }
    }
}
