package com.redminavigator.core.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.redminavigator.core.model.GeoPoint
import com.redminavigator.core.model.LocationFix
import com.redminavigator.core.model.LocationSource
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * Real GPS through the Fused Location Provider.
 * @param navigationMode true: high accuracy, 1 s (while navigating); false: balanced, 3 s (browsing the map).
 */
class GpsLocationSource(
    context: Context,
    private val navigationMode: Boolean,
) : LocationSource {

    private val appContext = context.applicationContext
    private val client = LocationServices.getFusedLocationProviderClient(appContext)

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    override fun updates(): Flow<LocationFix> = callbackFlow {
        if (!hasPermission()) {
            close(SecurityException("Chưa có quyền vị trí"))
            return@callbackFlow
        }
        val request = if (navigationMode) {
            LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1_000)
                .setMinUpdateIntervalMillis(500)
                .setWaitForAccurateLocation(false)
                .build()
        } else {
            LocationRequest.Builder(Priority.PRIORITY_BALANCED_POWER_ACCURACY, 3_000)
                .setMinUpdateIntervalMillis(1_000)
                .build()
        }
        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.locations.forEach { trySend(it.toFix()) }
            }
        }
        client.requestLocationUpdates(request, callback, Looper.getMainLooper())
            .addOnFailureListener { e ->
                Log.e(TAG, "requestLocationUpdates failed", e)
                close(e)
            }
        awaitClose { client.removeLocationUpdates(callback) }
    }

    @SuppressLint("MissingPermission")
    suspend fun lastKnown(): LocationFix? =
        if (!hasPermission()) null
        else runCatching { client.lastLocation.await()?.toFix() }.getOrNull()

    private companion object {
        const val TAG = "GpsLocationSource"
    }
}

fun Location.toFix() = LocationFix(
    point = GeoPoint(latitude, longitude),
    accuracyMeters = if (hasAccuracy()) accuracy else 999f,
    bearingDeg = if (hasBearing()) bearing else null,
    speedMps = if (hasSpeed()) speed else null,
    timeMillis = time,
)
