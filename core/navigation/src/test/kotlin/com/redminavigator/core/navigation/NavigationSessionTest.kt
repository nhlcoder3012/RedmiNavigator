package com.redminavigator.core.navigation

import com.redminavigator.core.model.Route
import com.redminavigator.core.model.RouteRequest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NavigationSessionTest {

    private val origin = TestRoutes.ORIGIN

    private fun TestScope.session(router: suspend (RouteRequest) -> Result<List<Route>>) =
        NavigationSession(
            scope = backgroundScope,
            router = router,
            clock = { testScheduler.currentTime },
        )

    private fun TestScope.collectEvents(s: NavigationSession): MutableList<SessionEvent> {
        val list = mutableListOf<SessionEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { s.events.toList(list) }
        return list
    }

    @Test
    fun `off-route triggers reroute and switches to the new route`() = runTest {
        val requests = mutableListOf<RouteRequest>()
        val s = session { req -> requests += req; Result.success(listOf(TestRoutes.straight(req.origin, id = "R1"))) }
        val events = collectEvents(s)
        s.start(TestRoutes.lShape())

        s.onLocation(TestRoutes.fix(Geo.offset(origin, 100.0, 0.0), testScheduler.currentTime))
        repeat(3) { i ->
            advanceTimeBy(1000)
            s.onLocation(TestRoutes.fix(Geo.offset(origin, 150.0 + i * 10, 120.0), testScheduler.currentTime))
        }
        runCurrent()

        assertEquals(1, requests.size)
        assertTrue(events.contains(SessionEvent.OffRoute))
        assertTrue(events.contains(SessionEvent.RerouteStarted))
        assertTrue(events.any { it is SessionEvent.Rerouted })
        assertEquals("R1", s.state.value.route?.id)
        assertEquals(1, s.state.value.rerouteCount)
    }

    @Test
    fun `reroute failure retries with backoff then reports failure`() = runTest {
        var calls = 0
        val s = session { calls++; Result.failure(RuntimeException("mạng lỗi")) }
        val events = collectEvents(s)
        s.start(TestRoutes.lShape())
        s.onLocation(TestRoutes.fix(Geo.offset(origin, 100.0, 0.0), 0))
        repeat(3) { i ->
            advanceTimeBy(1000)
            s.onLocation(TestRoutes.fix(Geo.offset(origin, 150.0 + i * 10, 120.0), testScheduler.currentTime))
        }
        advanceTimeBy(10_000)
        runCurrent()
        assertEquals(3, calls)
        assertNotNull(events.firstOrNull { it is SessionEvent.RerouteFailed })
        assertEquals(SessionStatus.OFF_ROUTE, s.state.value.status)
    }

    @Test
    fun `reroute respects the cooldown`() = runTest {
        var calls = 0
        val s = session { calls++; Result.failure(RuntimeException("x")) }
        s.start(TestRoutes.lShape())
        // Keep sending off-route fixes every second for 5 s (less than cooldown + retry time)
        repeat(5) { i ->
            s.onLocation(TestRoutes.fix(Geo.offset(origin, 150.0 + i * 10, 120.0), testScheduler.currentTime))
            advanceTimeBy(1000)
        }
        // Only the first reroute (up to 3 attempts) has run, no second reroute yet
        assertTrue(calls <= 3)
    }

    @Test
    fun `GPS loss is reported after the timeout and recovery after the next fix`() = runTest {
        val s = session { Result.success(emptyList()) }
        val events = collectEvents(s)
        s.start(TestRoutes.lShape())
        s.onLocation(TestRoutes.fix(Geo.offset(origin, 100.0, 0.0), 0))
        advanceTimeBy(12_100)
        runCurrent()
        assertEquals(SessionStatus.GPS_LOST, s.state.value.status)
        assertTrue(events.contains(SessionEvent.GpsLost))
        s.onLocation(TestRoutes.fix(Geo.offset(origin, 110.0, 0.0), testScheduler.currentTime))
        assertTrue(events.contains(SessionEvent.GpsRecovered))
        assertEquals(SessionStatus.NAVIGATING, s.state.value.status)
    }

    @Test
    fun `full drive emits Vietnamese alerts and arrives`() = runTest {
        val s = session { Result.success(emptyList()) }
        val events = collectEvents(s)
        s.start(TestRoutes.lShape())
        for (f in TestRoutes.drive(stepM = 10)) {
            s.onLocation(f.copy(timeMillis = testScheduler.currentTime))
            advanceTimeBy(1200)
        }
        val texts = events.filterIsInstance<SessionEvent.Alert>().map { it.text }
        assertTrue(texts.toString(), texts.contains("Rẽ trái sau 500 m vào Nguyễn Huệ"))
        assertTrue(texts.toString(), texts.contains("Rẽ trái vào Nguyễn Huệ"))
        assertTrue(events.contains(SessionEvent.Arrived))
        assertEquals(SessionStatus.ARRIVED, s.state.value.status)
    }
}
