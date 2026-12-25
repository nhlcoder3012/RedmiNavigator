package com.redminavigator.core.navigation

import com.redminavigator.core.model.GeoPoint
import kotlin.math.cos
import kotlin.math.hypot

/** Projection of a point onto a route segment. */
data class RouteProjection(
    val segmentIndex: Int,
    /** Position within the segment, 0..1. */
    val t: Double,
    val snapped: GeoPoint,
    /** Distance from the route start to the snapped point. */
    val distanceAlong: Double,
    /** Distance from the actual point to the route (meters). */
    val crossTrack: Double,
    /** Bearing of the segment (degrees). */
    val segmentBearing: Double,
)

/** A route polyline with precomputed cumulative distances, for fast projection. */
class RouteGeometry(val points: List<GeoPoint>) {

    init {
        require(points.size >= 2) { "Route must have at least 2 points" }
    }

    /** cumulative[i] = distance from start to points[i]. */
    val cumulative: DoubleArray = DoubleArray(points.size).also { c ->
        for (i in 1 until points.size) c[i] = c[i - 1] + Geo.distance(points[i - 1], points[i])
    }

    val totalLength: Double get() = cumulative.last()

    val segmentCount: Int get() = points.size - 1

    /** Index of the segment containing [distance] along the route. */
    fun segmentAt(distance: Double): Int {
        if (distance <= 0) return 0
        if (distance >= totalLength) return segmentCount - 1
        var lo = 0
        var hi = points.size - 1
        while (lo < hi - 1) {
            val mid = (lo + hi) ushr 1
            if (cumulative[mid] <= distance) lo = mid else hi = mid
        }
        return lo
    }

    /** Project [p] onto segments [fromSeg]..[toSeg] (inclusive) and return the nearest projection. */
    fun project(p: GeoPoint, fromSeg: Int = 0, toSeg: Int = segmentCount - 1): RouteProjection {
        val from = fromSeg.coerceIn(0, segmentCount - 1)
        val to = toSeg.coerceIn(from, segmentCount - 1)
        var best: RouteProjection? = null
        val cosLat = cos(Math.toRadians(p.lat))
        val mPerDegLat = Math.toRadians(1.0) * Geo.EARTH_RADIUS_M
        val mPerDegLon = mPerDegLat * cosLat
        for (i in from..to) {
            val a = points[i]
            val b = points[i + 1]
            // Local equirectangular projection centred on p
            val ax = (a.lon - p.lon) * mPerDegLon
            val ay = (a.lat - p.lat) * mPerDegLat
            val bx = (b.lon - p.lon) * mPerDegLon
            val by = (b.lat - p.lat) * mPerDegLat
            val dx = bx - ax
            val dy = by - ay
            val len2 = dx * dx + dy * dy
            val t = if (len2 == 0.0) 0.0 else (-(ax * dx + ay * dy) / len2).coerceIn(0.0, 1.0)
            val cx = ax + t * dx
            val cy = ay + t * dy
            val d = hypot(cx, cy)
            if (best == null || d < best.crossTrack) {
                val segLen = cumulative[i + 1] - cumulative[i]
                best = RouteProjection(
                    segmentIndex = i,
                    t = t,
                    snapped = Geo.lerp(a, b, t),
                    distanceAlong = cumulative[i] + segLen * t,
                    crossTrack = d,
                    segmentBearing = Geo.bearing(a, b),
                )
            }
        }
        return best!!
    }

    /** The point at [distance] along the route. */
    fun pointAt(distance: Double): GeoPoint {
        val seg = segmentAt(distance)
        val segLen = cumulative[seg + 1] - cumulative[seg]
        val t = if (segLen == 0.0) 0.0 else ((distance - cumulative[seg]) / segLen).coerceIn(0.0, 1.0)
        return Geo.lerp(points[seg], points[seg + 1], t)
    }

    /** Bearing of the route at [distance] along it. */
    fun bearingAt(distance: Double): Double {
        val seg = segmentAt(distance)
        return Geo.bearing(points[seg], points[seg + 1])
    }
}
