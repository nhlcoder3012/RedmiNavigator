package com.redminavigator.core.navigation

import com.redminavigator.core.model.GeoPoint
import com.redminavigator.core.model.LocationFix
import com.redminavigator.core.model.Maneuver
import com.redminavigator.core.model.ManeuverType
import com.redminavigator.core.model.Route

data class NavigationConfig(
    /** Minimum deviation from the route before counting as off-route (m). */
    val offRouteMinMeters: Double = 35.0,
    /** Upper bound on the off-route threshold when GPS accuracy is poor (m). */
    val offRouteMaxMeters: Double = 80.0,
    /** Number of consecutive deviating fixes before declaring off-route. */
    val offRouteConsecutiveFixes: Int = 3,
    /** Fixes with worse accuracy than this are not used to judge off-route. */
    val maxUsableAccuracyMeters: Float = 60f,
    /** Distance from the destination at which arrival is declared (m). */
    val arrivalMeters: Double = 25.0,
    /** "At the turn" distance (m). */
    val atTurnMeters: Double = 20.0,
    /** Snapping search window ahead of the last known position (m). */
    val searchAheadMeters: Double = 400.0,
    val searchBehindMeters: Double = 60.0,
    /** Heading opposite to the route by this many degrees = wrong way. */
    val wrongWayAngleDeg: Double = 135.0,
    val wrongWayMinSpeedMps: Float = 2.5f,
    /** Minimum gap between two alerts for the same maneuver (except the "at turn" alert). */
    val minAlertGapMillis: Long = 4_000,
    /** Maneuver types that never trigger an alert (still shown on screen). */
    val silentTypes: Set<ManeuverType> = setOf(ManeuverType.DEPART, ManeuverType.CONTINUE),
)

/** Alert milestones before a maneuver. */
enum class AlertBand(val meters: Int) {
    M500(500), M200(200), M50(50), NOW(0);
}

data class NavState(
    val route: Route,
    val fix: LocationFix,
    val snapped: GeoPoint,
    val distanceAlongMeters: Double,
    val remainingMeters: Double,
    val remainingSeconds: Double,
    /** Next maneuver (never DEPART); null when only the destination is left with nothing to show. */
    val nextManeuver: Maneuver?,
    /** Index of [nextManeuver] in route.maneuvers, -1 if none. */
    val nextManeuverIndex: Int,
    val distanceToManeuverMeters: Double,
    val currentStreet: String?,
    /** Display heading (degrees): GPS bearing if moving, otherwise the route bearing. */
    val headingDeg: Double,
    val crossTrackMeters: Double,
    val offRoute: Boolean,
    val arrived: Boolean,
)

sealed interface NavEvent {
    data class Alert(
        val maneuverIndex: Int,
        val maneuver: Maneuver,
        val band: AlertBand,
        val distanceMeters: Double,
    ) : NavEvent

    data object OffRoute : NavEvent
    data object BackOnRoute : NavEvent
    data object Arrived : NavEvent
}

data class NavUpdate(val state: NavState, val events: List<NavEvent>)

/**
 * Turn-by-turn navigation engine. Pure Kotlin, no dependency on Android, maps or the watch.
 * Not thread-safe: call [update] from a single thread/coroutine.
 */
class NavigationEngine(
    val route: Route,
    private val config: NavigationConfig = NavigationConfig(),
) {
    private val geometry = RouteGeometry(route.geometry)
    private val maneuverDistances = route.maneuvers.map {
        geometry.cumulative[it.geometryIndex.coerceIn(0, route.geometry.lastIndex)]
    }

    private var lastAlong = 0.0
    private var initialized = false
    private var offCount = 0
    private var wrongWayCount = 0
    private var offRoute = false
    private var arrived = false
    private val firedBands = HashMap<Int, MutableSet<AlertBand>>()
    private val lastAlertTime = HashMap<Int, Long>()

    fun update(fix: LocationFix): NavUpdate {
        val events = ArrayList<NavEvent>(2)
        val projection = projectWithWindow(fix.point)
        val along = projection.distanceAlong
        lastAlong = along
        initialized = true

        // ---- Off-route / wrong-way detection ----
        val usable = fix.accuracyMeters <= config.maxUsableAccuracyMeters
        // Suspected deviation (not yet confirmed as off-route): do not alert, to avoid misleading instructions.
        var suspectDeviation = false
        if (usable) {
            val threshold = (fix.accuracyMeters * 1.5)
                .coerceIn(config.offRouteMinMeters, config.offRouteMaxMeters)
            suspectDeviation = projection.crossTrack > threshold
            offCount = if (suspectDeviation) offCount + 1 else 0

            val bearing = fix.bearingDeg
            val speed = fix.speedMps
            wrongWayCount = if (bearing != null && speed != null && speed >= config.wrongWayMinSpeedMps &&
                Geo.angleDiff(bearing.toDouble(), projection.segmentBearing) > config.wrongWayAngleDeg
            ) wrongWayCount + 1 else 0
        }
        val nowOff = offCount >= config.offRouteConsecutiveFixes ||
            wrongWayCount >= config.offRouteConsecutiveFixes + 2
        if (nowOff && !offRoute) events += NavEvent.OffRoute
        if (!nowOff && offRoute) events += NavEvent.BackOnRoute
        offRoute = nowOff

        // ---- Next maneuver ----
        var nextIdx = -1
        for (i in route.maneuvers.indices) {
            val m = route.maneuvers[i]
            if (m.type == ManeuverType.DEPART) continue
            if (maneuverDistances[i] > along + 1.0) { nextIdx = i; break }
        }
        val next = route.maneuvers.getOrNull(nextIdx)
        val distToNext = if (nextIdx >= 0) maneuverDistances[nextIdx] - along else 0.0
        val remaining = (geometry.totalLength - along).coerceAtLeast(0.0)

        // ---- Arrival ----
        val distToDest = Geo.distance(fix.point, route.geometry.last())
        if (!arrived && !offRoute && (remaining <= config.arrivalMeters || distToDest <= config.arrivalMeters)) {
            arrived = true
            events += NavEvent.Arrived
        }

        // ---- Alerts ----
        if (!offRoute && !suspectDeviation && !arrived && next != null && next.type !in config.silentTypes) {
            alertFor(nextIdx, next, distToNext, fix.timeMillis)?.let { events += it }
        }

        // ---- Current street: the maneuver just passed ----
        var currentStreet: String? = null
        for (i in route.maneuvers.indices.reversed()) {
            if (maneuverDistances[i] <= along + 1.0) { currentStreet = route.maneuvers[i].streetName; break }
        }

        val moving = (fix.speedMps ?: 0f) > 1.5f && fix.bearingDeg != null
        val heading = if (moving) fix.bearingDeg!!.toDouble() else projection.segmentBearing

        val total = geometry.totalLength.coerceAtLeast(1.0)
        val state = NavState(
            route = route,
            fix = fix,
            snapped = projection.snapped,
            distanceAlongMeters = along,
            remainingMeters = remaining,
            remainingSeconds = route.durationSeconds * (remaining / total),
            nextManeuver = next,
            nextManeuverIndex = nextIdx,
            distanceToManeuverMeters = distToNext,
            currentStreet = currentStreet,
            headingDeg = heading,
            crossTrackMeters = projection.crossTrack,
            offRoute = offRoute,
            arrived = arrived,
        )
        return NavUpdate(state, events)
    }

    private fun projectWithWindow(p: GeoPoint): RouteProjection {
        if (!initialized) return geometry.project(p)
        val from = geometry.segmentAt(lastAlong - config.searchBehindMeters)
        val to = geometry.segmentAt(lastAlong + config.searchAheadMeters)
        val local = geometry.project(p, from, to)
        // Too far from the window (GPS jump / shortcut): search the whole route.
        if (local.crossTrack > config.offRouteMaxMeters) {
            val global = geometry.project(p)
            if (global.crossTrack + 10 < local.crossTrack) return global
        }
        return local
    }

    private fun alertFor(index: Int, m: Maneuver, distance: Double, now: Long): NavEvent.Alert? {
        val band = when {
            distance <= config.atTurnMeters -> AlertBand.NOW
            distance <= 50 -> AlertBand.M50
            distance <= 200 -> AlertBand.M200
            distance <= 500 -> AlertBand.M500
            else -> return null
        }
        // The destination has no "now" alert: arrival is a separate event.
        if (m.type == ManeuverType.ARRIVE && band == AlertBand.NOW) return null
        val fired = firedBands.getOrPut(index) { mutableSetOf() }
        if (band in fired) return null
        // A tighter band has already fired (GPS jitter going backwards): do not repeat the looser one.
        if (fired.any { it.ordinal > band.ordinal }) return null
        val last = lastAlertTime[index]
        if (band != AlertBand.NOW && last != null && now - last < config.minAlertGapMillis) return null
        // Mark this band and every looser band as fired.
        AlertBand.entries.filter { it.ordinal <= band.ordinal }.forEach { fired += it }
        lastAlertTime[index] = now
        return NavEvent.Alert(index, m, band, distance)
    }
}
