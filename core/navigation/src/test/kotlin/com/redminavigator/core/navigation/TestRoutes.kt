package com.redminavigator.core.navigation

import com.redminavigator.core.model.GeoPoint
import com.redminavigator.core.model.LocationFix
import com.redminavigator.core.model.Maneuver
import com.redminavigator.core.model.ManeuverType
import com.redminavigator.core.model.Route
import com.redminavigator.core.model.TravelMode

/** Synthetic route: from ORIGIN go east 1000 m, turn LEFT (north) and go 600 m to the destination. */
object TestRoutes {
    val ORIGIN = GeoPoint(10.7769, 106.7009) // near Bến Thành, HCMC

    fun lShape(id: String = "L"): Route {
        val pts = ArrayList<GeoPoint>()
        for (e in 0..1000 step 50) pts += Geo.offset(ORIGIN, e.toDouble(), 0.0)
        val corner = pts.lastIndex
        for (n in 50..600 step 50) pts += Geo.offset(ORIGIN, 1000.0, n.toDouble())
        return Route(
            id = id,
            geometry = pts,
            distanceMeters = 1600.0,
            durationSeconds = 192.0,
            maneuvers = listOf(
                Maneuver(ManeuverType.DEPART, 0, "Lê Lợi"),
                Maneuver(ManeuverType.LEFT, corner, "Nguyễn Huệ"),
                Maneuver(ManeuverType.ARRIVE, pts.lastIndex),
            ),
            travelMode = TravelMode.MOTORBIKE,
            provider = "test",
        )
    }

    /** Straight route going north from [from], for reroute responses. */
    fun straight(from: GeoPoint, lengthM: Int = 500, id: String = "S"): Route {
        val pts = (0..lengthM step 50).map { Geo.offset(from, 0.0, it.toDouble()) }
        return Route(
            id, pts, lengthM.toDouble(), lengthM / 8.3,
            listOf(Maneuver(ManeuverType.DEPART, 0), Maneuver(ManeuverType.ARRIVE, pts.lastIndex)),
            TravelMode.MOTORBIKE, "test",
        )
    }

    fun fix(
        p: GeoPoint,
        t: Long,
        accuracy: Float = 5f,
        bearing: Float? = null,
        speed: Float? = null,
    ) = LocationFix(p, accuracy, bearing, speed, t)

    /** Fixes every [stepM] meters along the route on the L-shape (east leg, then north leg). */
    fun drive(stepM: Int = 10, startT: Long = 0): List<LocationFix> {
        val out = ArrayList<LocationFix>()
        var t = startT
        for (e in 0..1000 step stepM) { out += fix(Geo.offset(ORIGIN, e.toDouble(), 0.0), t, bearing = 90f, speed = 8f); t += 1200 }
        for (n in stepM..600 step stepM) { out += fix(Geo.offset(ORIGIN, 1000.0, n.toDouble()), t, bearing = 0f, speed = 8f); t += 1200 }
        return out
    }
}
