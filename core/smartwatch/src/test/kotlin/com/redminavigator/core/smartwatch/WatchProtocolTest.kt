package com.redminavigator.core.smartwatch

import com.redminavigator.core.model.GeoPoint
import com.redminavigator.core.model.LocationFix
import com.redminavigator.core.model.Maneuver
import com.redminavigator.core.model.ManeuverType
import com.redminavigator.core.model.Route
import com.redminavigator.core.model.TravelMode
import com.redminavigator.core.navigation.Geo
import com.redminavigator.core.navigation.NavigationEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchProtocolTest {

    private val origin = GeoPoint(10.7769, 106.7009)

    private fun route(): Route {
        // 2 km straight east, sampled every 10 m (201 points), then turn north
        val pts = (0..2000 step 10).map { Geo.offset(origin, it.toDouble(), 0.0) } +
            (10..500 step 10).map { Geo.offset(origin, 2000.0, it.toDouble()) }
        return Route(
            "r1", pts, 2500.0, 300.0,
            listOf(Maneuver(ManeuverType.DEPART, 0), Maneuver(ManeuverType.RIGHT, 200, "Hàm Nghi"), Maneuver(ManeuverType.ARRIVE, pts.lastIndex)),
            TravelMode.MOTORBIKE, "test",
        )
    }

    @Test
    fun `simplification keeps the corner and drops collinear points`() {
        val r = route()
        val payload = buildRoutePayload(r)
        assertEquals(3, payload.pointCount) // start, corner, end
        assertTrue("route message ${payload.bytes} bytes", payload.bytes < 200)
    }

    @Test
    fun `STATE message is short and contains the main fields`() {
        val engine = NavigationEngine(route())
        val s = engine.update(LocationFix(Geo.offset(origin, 1800.0, 0.0), 5f, 90f, 8f, 0)).state
        val msg = WatchProtocol.state(7, s, "N")
        assertTrue(msg, msg.contains("\"m\":\"R\""))
        assertTrue(msg, msg.contains("\"md\":200"))
        assertTrue(msg, msg.contains("\"st\":\"Hàm Nghi\""))
        assertTrue("STATE ${msg.toByteArray().size} bytes", msg.toByteArray().size < 200)
    }

    @Test
    fun `throttler does not send when nothing has changed`() {
        val engine = NavigationEngine(route())
        val t = WatchStateThrottler()
        // Positions chosen so the distance to the turn stays in the same "bucket" (1401–1499 m)
        val s0 = engine.update(LocationFix(Geo.offset(origin, 510.0, 0.0), 5f, 90f, 8f, 0)).state
        assertTrue(t.shouldSend(s0, "N", 0))
        // Same position 500 ms later: do not send
        assertFalse(t.shouldSend(s0, "N", 500))
        // Moved 2 m after 1.5 s: still not worth sending
        val s1 = engine.update(LocationFix(Geo.offset(origin, 512.0, 0.0), 5f, 90f, 8f, 1500)).state
        assertFalse(t.shouldSend(s1, "N", 1500))
        // Moved 20 m: send
        val s2 = engine.update(LocationFix(Geo.offset(origin, 530.0, 0.0), 5f, 90f, 8f, 3000)).state
        assertTrue(t.shouldSend(s2, "N", 3000))
        // Status changes (rerouting): send immediately
        assertTrue(t.shouldSend(s2, "RR", 3100))
    }
}
