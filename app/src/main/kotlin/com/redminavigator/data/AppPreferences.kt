package com.redminavigator.data

import android.content.Context
import com.redminavigator.core.model.GeoPoint
import com.redminavigator.core.model.Place
import com.redminavigator.core.model.TravelMode

/** The trip in progress, saved so it can be resumed if the system kills the process. */
data class SavedTrip(val destination: Place, val mode: TravelMode)

/**
 * Small settings + the trip in progress. Only the destination is stored (no location history).
 * Favourites/history will move to Room in a later step.
 */
class AppPreferences(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("redmi_navigator", Context.MODE_PRIVATE)

    var alertsEnabled: Boolean
        get() = sp.getBoolean("alerts_enabled", true)
        set(v) = sp.edit().putBoolean("alerts_enabled", v).apply()

    var travelMode: TravelMode
        get() = runCatching { TravelMode.valueOf(sp.getString("travel_mode", null) ?: "") }.getOrDefault(TravelMode.MOTORBIKE)
        set(v) = sp.edit().putString("travel_mode", v.name).apply()

    fun saveTrip(trip: SavedTrip) {
        sp.edit()
            .putString("trip_name", trip.destination.name)
            .putString("trip_address", trip.destination.address)
            .putString("trip_lat", trip.destination.location.lat.toString())
            .putString("trip_lon", trip.destination.location.lon.toString())
            .putString("trip_mode", trip.mode.name)
            .apply()
    }

    fun loadTrip(): SavedTrip? {
        val lat = sp.getString("trip_lat", null)?.toDoubleOrNull() ?: return null
        val lon = sp.getString("trip_lon", null)?.toDoubleOrNull() ?: return null
        val mode = runCatching { TravelMode.valueOf(sp.getString("trip_mode", "") ?: "") }.getOrDefault(TravelMode.MOTORBIKE)
        return SavedTrip(
            Place(sp.getString("trip_name", "") ?: "", sp.getString("trip_address", "") ?: "", GeoPoint(lat, lon)),
            mode,
        )
    }

    fun clearTrip() {
        sp.edit().remove("trip_name").remove("trip_address").remove("trip_lat").remove("trip_lon").remove("trip_mode").apply()
    }
}
