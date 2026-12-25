package com.redminavigator.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.redminavigator.AppConfig
import com.redminavigator.container
import com.redminavigator.core.location.GpsLocationSource
import com.redminavigator.core.map.CameraMode
import com.redminavigator.core.model.GeoPoint
import com.redminavigator.core.model.LocationFix
import com.redminavigator.core.model.Place
import com.redminavigator.core.model.PlaceSuggestion
import com.redminavigator.core.model.Route
import com.redminavigator.core.model.RouteRequest
import com.redminavigator.core.model.TravelMode
import com.redminavigator.core.navigation.SessionState
import com.redminavigator.core.smartwatch.WatchStatus
import com.redminavigator.data.SavedTrip
import com.redminavigator.navigation.SimulationOptions
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

data class UiState(
    val query: String = "",
    val suggestions: List<PlaceSuggestion> = emptyList(),
    val searching: Boolean = false,
    val destination: Place? = null,
    val mode: TravelMode = TravelMode.MOTORBIKE,
    val routes: List<Route> = emptyList(),
    val selectedRoute: Int = 0,
    val routing: Boolean = false,
    val myLocation: LocationFix? = null,
    val camera: CameraMode = CameraMode.Free,
    val following: Boolean = true,
    val message: String? = null,
    val simulation: SimulationOptions = SimulationOptions(),
    val alertsEnabled: Boolean = true,
    val savedTrip: SavedTrip? = null,
    val warnings: List<String> = AppConfig.warnings(),
)

@OptIn(FlowPreview::class)
class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val c = app.container
    private val _ui = MutableStateFlow(
        UiState(mode = c.prefs.travelMode, alertsEnabled = c.prefs.alertsEnabled, savedTrip = c.navigation.savedTrip())
    )
    val ui: StateFlow<UiState> = _ui.asStateFlow()
    val nav: StateFlow<SessionState> = c.navigation.state
    val watchStatus: StateFlow<WatchStatus> = c.watchBridge.status
    val styleUrl = AppConfig.styleUrl
    val mapSource = AppConfig.mapSource

    private val queryFlow = MutableStateFlow("")
    private var locationJob: Job? = null
    private var routeJob: Job? = null
    private var centeredOnce = false

    init {
        viewModelScope.launch {
            queryFlow.debounce(350).distinctUntilChanged().collect { q -> search(q) }
        }
    }

    // ---------------- Location while browsing the map ----------------

    fun startBrowsingLocation() {
        if (locationJob?.isActive == true) return
        val gps = GpsLocationSource(getApplication(), navigationMode = false)
        if (!gps.hasPermission()) return
        locationJob = viewModelScope.launch {
            gps.lastKnown()?.let { onMyLocation(it) }
            gps.updates()
                .catch { e -> Log.w(TAG, "location", e) }
                .collect { onMyLocation(it) }
        }
    }

    fun stopBrowsingLocation() {
        locationJob?.cancel()
        locationJob = null
    }

    private fun onMyLocation(fix: LocationFix) {
        _ui.update { it.copy(myLocation = fix) }
        if (!centeredOnce && _ui.value.destination == null) {
            centeredOnce = true
            _ui.update { it.copy(camera = CameraMode.Center(fix.point, 15.0, key = 1)) }
        }
    }

    // ---------------- Search ----------------

    fun onQueryChange(q: String) {
        _ui.update { it.copy(query = q, suggestions = if (q.isBlank()) emptyList() else it.suggestions) }
        queryFlow.value = q
    }

    private suspend fun search(q: String) {
        if (q.trim().length < 2) {
            _ui.update { it.copy(suggestions = emptyList(), searching = false) }
            return
        }
        _ui.update { it.copy(searching = true) }
        val result = c.search.autocomplete(q, _ui.value.myLocation?.point)
        _ui.update { s ->
            result.fold(
                onSuccess = { s.copy(suggestions = it, searching = false) },
                onFailure = { s.copy(suggestions = emptyList(), searching = false, message = it.message) },
            )
        }
    }

    fun onSuggestion(s: PlaceSuggestion) {
        _ui.update { it.copy(suggestions = emptyList(), query = s.title, searching = true) }
        viewModelScope.launch {
            c.search.details(s).fold(
                onSuccess = { place -> setDestination(place) },
                onFailure = { e -> _ui.update { it.copy(searching = false, message = e.message) } },
            )
        }
    }

    fun onMapLongPress(p: GeoPoint) {
        if (nav.value.active) return
        val label = String.format(Locale.US, "%.5f, %.5f", p.lat, p.lon)
        setDestination(Place("Điểm đã chọn trên bản đồ", label, p))
    }

    private fun setDestination(place: Place) {
        _ui.update { it.copy(destination = place, searching = false, suggestions = emptyList(), query = place.name) }
        computeRoutes()
    }

    fun clearDestination() {
        routeJob?.cancel()
        _ui.update { it.copy(destination = null, routes = emptyList(), query = "", routing = false) }
    }

    // ---------------- Routing ----------------

    fun setMode(mode: TravelMode) {
        c.prefs.travelMode = mode
        _ui.update { it.copy(mode = mode) }
        if (_ui.value.destination != null) computeRoutes()
    }

    fun selectRoute(i: Int) {
        _ui.update { s -> s.copy(selectedRoute = i, camera = s.routes.getOrNull(i)?.let { CameraMode.FitRoute(it.id) } ?: s.camera) }
    }

    fun computeRoutes() {
        val dest = _ui.value.destination ?: return
        val origin = _ui.value.myLocation
        if (origin == null) {
            _ui.update { it.copy(message = "Đang chờ vị trí GPS hiện tại…") }
            return
        }
        routeJob?.cancel()
        _ui.update { it.copy(routing = true, routes = emptyList()) }
        routeJob = viewModelScope.launch {
            val req = RouteRequest(origin.point, dest.location, _ui.value.mode, origin.bearingDeg, alternatives = true)
            c.routing.route(req).fold(
                onSuccess = { routes ->
                    _ui.update {
                        it.copy(
                            routes = routes, selectedRoute = 0, routing = false,
                            camera = routes.firstOrNull()?.let { r -> CameraMode.FitRoute(r.id) } ?: it.camera,
                        )
                    }
                },
                onFailure = { e -> _ui.update { it.copy(routing = false, message = e.message ?: "Không tìm được đường") } },
            )
        }
    }

    // ---------------- Navigation ----------------

    fun setSimulation(enabled: Boolean, detour: Boolean) =
        _ui.update { it.copy(simulation = SimulationOptions(enabled, detour && enabled)) }

    fun startNavigation() {
        val s = _ui.value
        val route = s.routes.getOrNull(s.selectedRoute) ?: return
        val dest = s.destination ?: return
        c.navigation.start(route, dest, s.simulation)
        _ui.update { it.copy(following = true, savedTrip = null) }
    }

    fun stopNavigation() {
        c.navigation.stop()
        _ui.update { it.copy(routes = emptyList(), destination = null, query = "", camera = CameraMode.Free) }
    }

    fun onUserGesture() {
        if (nav.value.active) _ui.update { it.copy(following = false) }
    }

    fun recenter() {
        if (nav.value.active) {
            _ui.update { it.copy(following = true) }
        } else {
            val p = _ui.value.myLocation?.point ?: run { _ui.update { it.copy(message = "Chưa có vị trí GPS") }; return }
            _ui.update { it.copy(camera = CameraMode.Center(p, 16.0, key = (it.camera as? CameraMode.Center)?.key?.plus(1) ?: 2)) }
        }
    }

    fun setAlertsEnabled(v: Boolean) {
        c.prefs.alertsEnabled = v
        _ui.update { it.copy(alertsEnabled = v) }
    }

    fun resumeSavedTrip() {
        viewModelScope.launch {
            val err = c.navigation.resumeSavedTrip()
            _ui.update { it.copy(savedTrip = null, message = err, following = true) }
        }
    }

    fun discardSavedTrip() {
        c.navigation.discardSavedTrip()
        _ui.update { it.copy(savedTrip = null) }
    }

    fun consumeMessage() = _ui.update { it.copy(message = null) }

    private companion object {
        const val TAG = "MainViewModel"
    }
}
