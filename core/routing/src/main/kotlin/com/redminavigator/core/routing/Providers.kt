package com.redminavigator.core.routing

import com.redminavigator.core.model.GeoPoint
import com.redminavigator.core.model.Place
import com.redminavigator.core.model.PlaceSuggestion
import com.redminavigator.core.model.Route
import com.redminavigator.core.model.RouteRequest

/** Computes routes. Swappable implementation (Vietmap, Valhalla, ...). */
interface RoutingProvider {
    val name: String
    suspend fun route(request: RouteRequest): Result<List<Route>>
}

/** Searches for places. */
interface PlaceSearchProvider {
    val name: String
    suspend fun autocomplete(text: String, focus: GeoPoint?): Result<List<PlaceSuggestion>>
    suspend fun details(suggestion: PlaceSuggestion): Result<Place>
}

/** Error with a message the user can read (Vietnamese). */
class RoutingException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Used when a service is not configured: returns a clear error instead of crashing. */
class UnconfiguredProvider(private val reason: String) : RoutingProvider, PlaceSearchProvider {
    override val name = "unconfigured"
    override suspend fun route(request: RouteRequest): Result<List<Route>> =
        Result.failure(RoutingException(reason))
    override suspend fun autocomplete(text: String, focus: GeoPoint?): Result<List<PlaceSuggestion>> =
        Result.failure(RoutingException(reason))
    override suspend fun details(suggestion: PlaceSuggestion): Result<Place> =
        Result.failure(RoutingException(reason))
}
