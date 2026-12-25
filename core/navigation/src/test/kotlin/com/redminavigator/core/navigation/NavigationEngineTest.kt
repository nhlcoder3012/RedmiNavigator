package com.redminavigator.core.navigation

import com.redminavigator.core.model.ManeuverType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationEngineTest {

    private val route = TestRoutes.lShape()
    private val origin = TestRoutes.ORIGIN

    @Test
    fun `geometry length is correct`() {
        val g = RouteGeometry(route.geometry)
        assertEquals(1600.0, g.totalLength, 2.0)
    }

    @Test
    fun `distance to next turn decreases along the east leg`() {
        val engine = NavigationEngine(route)
        val s1 = engine.update(TestRoutes.fix(Geo.offset(origin, 100.0, 0.0), 0)).state
        val s2 = engine.update(TestRoutes.fix(Geo.offset(origin, 700.0, 0.0), 1000)).state
        assertEquals(ManeuverType.LEFT, s1.nextManeuver?.type)
        assertEquals(900.0, s1.distanceToManeuverMeters, 3.0)
        assertEquals(300.0, s2.distanceToManeuverMeters, 3.0)
        assertEquals(900.0, s2.remainingMeters, 3.0)
        assertEquals("Lê Lợi", s2.currentStreet)
    }

    @Test
    fun `snaps a point that is slightly off the route`() {
        val engine = NavigationEngine(route)
        val s = engine.update(TestRoutes.fix(Geo.offset(origin, 400.0, 12.0), 0)).state
        assertEquals(400.0, s.distanceAlongMeters, 2.0)
        assertEquals(12.0, s.crossTrackMeters, 1.0)
        assertFalse(s.offRoute)
    }

    @Test
    fun `each alert milestone fires exactly once in order`() {
        val engine = NavigationEngine(route)
        val alerts = TestRoutes.drive().flatMap { engine.update(it).events }
            .filterIsInstance<NavEvent.Alert>()
            .filter { it.maneuver.type == ManeuverType.LEFT }
        assertEquals(listOf(AlertBand.M500, AlertBand.M200, AlertBand.M50, AlertBand.NOW), alerts.map { it.band })
    }

    @Test
    fun `GPS jitter around a milestone does not repeat the alert`() {
        val engine = NavigationEngine(route)
        val fixes = listOf(480, 520, 490, 510, 495, 505, 500).mapIndexed { i, e ->
            TestRoutes.fix(Geo.offset(origin, e.toDouble(), 0.0), i * 1000L)
        }
        val alerts = fixes.flatMap { engine.update(it).events }.filterIsInstance<NavEvent.Alert>()
        assertEquals(1, alerts.size)
        assertEquals(AlertBand.M500, alerts.single().band)
    }

    @Test
    fun `destination gets 200 and 50 alerts and exactly one Arrived event`() {
        val engine = NavigationEngine(route)
        val events = TestRoutes.drive().flatMap { engine.update(it).events }
        val arriveAlerts = events.filterIsInstance<NavEvent.Alert>().filter { it.maneuver.type == ManeuverType.ARRIVE }
        assertTrue(arriveAlerts.map { it.band }.containsAll(listOf(AlertBand.M200, AlertBand.M50)))
        assertTrue(arriveAlerts.none { it.band == AlertBand.NOW })
        assertEquals(1, events.count { it == NavEvent.Arrived })
    }

    @Test
    fun `off-route requires several consecutive deviating fixes`() {
        val engine = NavigationEngine(route)
        engine.update(TestRoutes.fix(Geo.offset(origin, 100.0, 0.0), 0))
        // A single 100 m outlier: not off-route yet
        assertFalse(engine.update(TestRoutes.fix(Geo.offset(origin, 120.0, 100.0), 1000)).state.offRoute)
        assertFalse(engine.update(TestRoutes.fix(Geo.offset(origin, 140.0, 0.0), 2000)).state.offRoute)
        // 3 consecutive fixes 100 m off: off-route
        val events = (1..3).flatMap { i ->
            engine.update(TestRoutes.fix(Geo.offset(origin, 150.0 + i * 10, 100.0), 3000L + i * 1000)).events
        }
        assertEquals(1, events.count { it == NavEvent.OffRoute })
    }

    @Test
    fun `poor accuracy fixes are not used to judge off-route`() {
        val engine = NavigationEngine(route)
        repeat(6) { i ->
            val s = engine.update(TestRoutes.fix(Geo.offset(origin, 100.0 + i * 10, 90.0), i * 1000L, accuracy = 120f)).state
            assertFalse(s.offRoute)
        }
    }

    @Test
    fun `driving the wrong way is detected as off-route`() {
        val engine = NavigationEngine(route)
        var off = false
        for (i in 0..8) {
            val s = engine.update(
                TestRoutes.fix(Geo.offset(origin, 600.0 - i * 10, 0.0), i * 1000L, bearing = 270f, speed = 8f)
            ).state
            off = off || s.offRoute
        }
        assertTrue(off)
    }

    @Test
    fun `no alerts while off-route`() {
        val engine = NavigationEngine(route)
        engine.update(TestRoutes.fix(Geo.offset(origin, 300.0, 0.0), 0))
        val events = (1..5).flatMap { i ->
            engine.update(TestRoutes.fix(Geo.offset(origin, 500.0 + i * 20, 150.0), i * 1000L)).events
        }
        assertTrue(events.none { it is NavEvent.Alert })
    }
}
