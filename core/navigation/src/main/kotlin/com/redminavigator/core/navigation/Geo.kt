package com.redminavigator.core.navigation

import com.redminavigator.core.model.GeoPoint
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object Geo {
    const val EARTH_RADIUS_M = 6_371_008.8

    private fun rad(d: Double) = Math.toRadians(d)

    /** Haversine distance in meters. */
    fun distance(a: GeoPoint, b: GeoPoint): Double {
        val dLat = rad(b.lat - a.lat)
        val dLon = rad(b.lon - a.lon)
        val h = sin(dLat / 2).let { it * it } +
            cos(rad(a.lat)) * cos(rad(b.lat)) * sin(dLon / 2).let { it * it }
        return 2 * EARTH_RADIUS_M * atan2(sqrt(h), sqrt(1 - h))
    }

    /** Initial bearing a -> b in degrees [0, 360). */
    fun bearing(a: GeoPoint, b: GeoPoint): Double {
        val y = sin(rad(b.lon - a.lon)) * cos(rad(b.lat))
        val x = cos(rad(a.lat)) * sin(rad(b.lat)) -
            sin(rad(a.lat)) * cos(rad(b.lat)) * cos(rad(b.lon - a.lon))
        return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    }

    /** Smallest absolute difference between two bearings, in [0, 180]. */
    fun angleDiff(a: Double, b: Double): Double {
        val d = abs(((a - b) % 360.0 + 360.0) % 360.0)
        return if (d > 180) 360 - d else d
    }

    /** Point offset by [eastM] / [northM] meters (local approximation, good up to a few km). */
    fun offset(origin: GeoPoint, eastM: Double, northM: Double): GeoPoint {
        val dLat = Math.toDegrees(northM / EARTH_RADIUS_M)
        val dLon = Math.toDegrees(eastM / (EARTH_RADIUS_M * cos(rad(origin.lat))))
        return GeoPoint(origin.lat + dLat, origin.lon + dLon)
    }

    /** Linear interpolation between two points (fine for short segments). */
    fun lerp(a: GeoPoint, b: GeoPoint, t: Double) =
        GeoPoint(a.lat + (b.lat - a.lat) * t, a.lon + (b.lon - a.lon) * t)
}
