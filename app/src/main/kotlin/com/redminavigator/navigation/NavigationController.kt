package com.redminavigator.navigation

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import com.redminavigator.core.location.GpsLocationSource
import com.redminavigator.core.model.LocationSource
import com.redminavigator.core.model.Place
import com.redminavigator.core.model.Route
import com.redminavigator.core.model.RouteRequest
import com.redminavigator.core.navigation.NavigationSession
import com.redminavigator.core.navigation.RouteSimulator
import com.redminavigator.core.navigation.SessionEvent
import com.redminavigator.core.navigation.SessionState
import com.redminavigator.core.routing.RoutingProvider
import com.redminavigator.data.AppPreferences
import com.redminavigator.data.SavedTrip
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Simulation mode (for testing without going outside). */
data class SimulationOptions(val enabled: Boolean = false, val detour: Boolean = false)

/**
 * One navigation session per process. The UI and the Foreground Service both use this object.
 * Does not depend on the watch.
 */
class NavigationController(
    context: Context,
    private val routing: RoutingProvider,
    private val prefs: AppPreferences,
) {
    private val ctx = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val session = NavigationSession(scope, router = { req -> routing.route(req) })

    val state: StateFlow<SessionState> = session.state
    val events: SharedFlow<SessionEvent> = session.events

    private val _simulation = MutableStateFlow(SimulationOptions())
    val simulation: StateFlow<SimulationOptions> = _simulation.asStateFlow()

    var destination: Place? = null
        private set

    fun start(route: Route, place: Place, simulation: SimulationOptions) {
        destination = place
        _simulation.value = simulation
        session.start(route, place.location)
        // Do not save simulated trips: no need to resume them after the process dies.
        if (!simulation.enabled) prefs.saveTrip(SavedTrip(place, route.travelMode)) else prefs.clearTrip()
        ContextCompat.startForegroundService(
            ctx, Intent(ctx, NavigationService::class.java).setAction(NavigationService.ACTION_START)
        )
    }

    /** Called by the service or the UI. */
    fun onLocation(fix: com.redminavigator.core.model.LocationFix) = session.onLocation(fix)

    fun stop() {
        session.stop()
        prefs.clearTrip()
        destination = null
        _simulation.value = SimulationOptions()
    }

    fun locationSource(): LocationSource {
        val sim = _simulation.value
        return if (sim.enabled) {
            RouteSimulator(
                currentRoute = { state.value.route },
                detourAtMeters = if (sim.detour) 300.0 else null,
            )
        } else {
            GpsLocationSource(ctx, navigationMode = true)
        }
    }

    /** The saved trip (if any) after the process was killed. */
    fun savedTrip(): SavedTrip? = if (state.value.active) null else prefs.loadTrip()

    fun discardSavedTrip() = prefs.clearTrip()

    /**
     * Resume the saved trip: get the current position and compute a new route.
     * @return null on success, or an error message.
     */
    suspend fun resumeSavedTrip(): String? {
        val trip = prefs.loadTrip() ?: return "Không có hành trình đã lưu"
        val gps = GpsLocationSource(ctx, navigationMode = true)
        val here = gps.lastKnown() ?: return "Chưa có vị trí GPS để tính lại đường"
        val result = routing.route(RouteRequest(here.point, trip.destination.location, trip.mode, here.bearingDeg, false))
        val route = result.getOrElse {
            Log.w(TAG, "resume failed", it)
            return it.message ?: "Không tìm được đường"
        }.firstOrNull() ?: return "Không tìm được đường"
        start(route, trip.destination, SimulationOptions())
        return null
    }

    private companion object {
        const val TAG = "NavigationController"
    }
}
