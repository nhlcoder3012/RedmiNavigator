package com.redminavigator.core.navigation

import com.redminavigator.core.model.GeoPoint
import com.redminavigator.core.model.LocationFix
import com.redminavigator.core.model.Route
import com.redminavigator.core.model.RouteRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class SessionStatus { IDLE, WAITING_GPS, NAVIGATING, OFF_ROUTE, REROUTING, GPS_LOST, ARRIVED }

data class SessionState(
    val status: SessionStatus = SessionStatus.IDLE,
    val route: Route? = null,
    val destination: GeoPoint? = null,
    val nav: NavState? = null,
    val rerouteCount: Int = 0,
) {
    val active: Boolean get() = status != SessionStatus.IDLE
}

sealed interface SessionEvent {
    data class Alert(val alert: NavEvent.Alert, val text: String) : SessionEvent
    data object OffRoute : SessionEvent
    data object RerouteStarted : SessionEvent
    data class Rerouted(val route: Route) : SessionEvent
    data class RerouteFailed(val message: String) : SessionEvent
    data object Arrived : SessionEvent
    data object GpsLost : SessionEvent
    data object GpsRecovered : SessionEvent
}

data class SessionConfig(
    val rerouteCooldownMillis: Long = 8_000,
    val rerouteAttempts: Int = 3,
    val rerouteBackoffMillis: Long = 2_000,
    val gpsLostAfterMillis: Long = 10_000,
    val gpsCheckIntervalMillis: Long = 2_000,
)

/**
 * Orchestrates one navigation trip: feeds GPS into [NavigationEngine], reroutes automatically
 * when off-route, and detects GPS loss. Works with no watch connected.
 *
 * All methods must be called from the [scope]'s (single) thread.
 */
class NavigationSession(
    private val scope: CoroutineScope,
    private val router: suspend (RouteRequest) -> Result<List<Route>>,
    private val config: SessionConfig = SessionConfig(),
    private val engineConfig: NavigationConfig = NavigationConfig(),
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val _state = MutableStateFlow(SessionState())
    val state: StateFlow<SessionState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<SessionEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<SessionEvent> = _events.asSharedFlow()

    private var engine: NavigationEngine? = null
    private var destination: GeoPoint? = null
    private var lastFix: LocationFix? = null
    private var lastFixClock = 0L
    private var gpsLost = false
    private var rerouteJob: Job? = null
    private var lastRerouteAt = Long.MIN_VALUE / 2
    private var watchdog: Job? = null

    fun start(route: Route, destination: GeoPoint = route.geometry.last()) {
        stop()
        engine = NavigationEngine(route, engineConfig)
        this.destination = destination
        lastFixClock = clock()
        gpsLost = false
        _state.value = SessionState(SessionStatus.WAITING_GPS, route, destination, null, 0)
        watchdog = scope.launch {
            while (isActive) {
                delay(config.gpsCheckIntervalMillis)
                checkGps()
            }
        }
    }

    fun stop() {
        watchdog?.cancel(); watchdog = null
        rerouteJob?.cancel(); rerouteJob = null
        engine = null
        lastFix = null
        _state.value = SessionState()
    }

    fun onLocation(fix: LocationFix) {
        val eng = engine ?: return
        if (_state.value.status == SessionStatus.ARRIVED) return
        lastFix = fix
        lastFixClock = clock()
        if (gpsLost) {
            gpsLost = false
            _events.tryEmit(SessionEvent.GpsRecovered)
        }
        process(eng, fix)
    }

    private fun process(eng: NavigationEngine, fix: LocationFix) {
        val update = eng.update(fix)
        for (e in update.events) {
            when (e) {
                is NavEvent.Alert -> _events.tryEmit(
                    SessionEvent.Alert(e, ViText.alert(e.maneuver, e.band, e.distanceMeters))
                )
                NavEvent.OffRoute -> _events.tryEmit(SessionEvent.OffRoute)
                NavEvent.Arrived -> _events.tryEmit(SessionEvent.Arrived)
                NavEvent.BackOnRoute -> Unit
            }
        }
        val rerouting = rerouteJob?.isActive == true
        val status = when {
            update.state.arrived -> SessionStatus.ARRIVED
            rerouting -> SessionStatus.REROUTING
            update.state.offRoute -> SessionStatus.OFF_ROUTE
            else -> SessionStatus.NAVIGATING
        }
        _state.value = _state.value.copy(status = status, route = eng.route, nav = update.state)

        if (status == SessionStatus.ARRIVED) {
            watchdog?.cancel()
            return
        }
        if (update.state.offRoute && !rerouting && clock() - lastRerouteAt >= config.rerouteCooldownMillis) {
            reroute(fix)
        }
    }

    private fun reroute(fix: LocationFix) {
        val dest = destination ?: return
        val mode = engine?.route?.travelMode ?: return
        lastRerouteAt = clock()
        _events.tryEmit(SessionEvent.RerouteStarted)
        _state.value = _state.value.copy(status = SessionStatus.REROUTING)
        rerouteJob = scope.launch {
            val request = RouteRequest(
                origin = fix.point,
                destination = dest,
                mode = mode,
                headingDeg = fix.bearingDeg,
                alternatives = false,
            )
            var error: Throwable? = null
            var newRoute: Route? = null
            for (attempt in 0 until config.rerouteAttempts) {
                try {
                    newRoute = router(request).getOrThrow().firstOrNull()
                        ?: throw IllegalStateException("Không tìm thấy tuyến đường")
                    break
                } catch (c: CancellationException) {
                    throw c
                } catch (t: Throwable) {
                    error = t
                    if (attempt < config.rerouteAttempts - 1) delay(config.rerouteBackoffMillis * (attempt + 1))
                }
            }
            if (newRoute != null) {
                val eng = NavigationEngine(newRoute, engineConfig)
                engine = eng
                _state.value = _state.value.copy(
                    route = newRoute,
                    rerouteCount = _state.value.rerouteCount + 1,
                    status = SessionStatus.NAVIGATING,
                )
                _events.tryEmit(SessionEvent.Rerouted(newRoute))
                rerouteJob = null
                lastFix?.let { process(eng, it) }
            } else {
                lastRerouteAt = clock()
                rerouteJob = null
                _state.value = _state.value.copy(status = SessionStatus.OFF_ROUTE)
                _events.tryEmit(SessionEvent.RerouteFailed(error?.message ?: "Lỗi không xác định"))
            }
        }
    }

    private fun checkGps() {
        if (engine == null || gpsLost) return
        val status = _state.value.status
        if (status == SessionStatus.ARRIVED) return
        if (clock() - lastFixClock >= config.gpsLostAfterMillis) {
            gpsLost = true
            _state.value = _state.value.copy(status = SessionStatus.GPS_LOST)
            _events.tryEmit(SessionEvent.GpsLost)
        }
    }
}
