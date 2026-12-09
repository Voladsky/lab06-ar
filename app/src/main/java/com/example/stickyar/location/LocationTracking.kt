package com.example.stickyar.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.os.Looper
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

class LocationTracking(context: Context) {
    private val client = LocationServices.getFusedLocationProviderClient(context.applicationContext)

    /** Emits a cached fix first, then balanced-power fixes about every five seconds. */
    @SuppressLint("MissingPermission")
    fun locations(): Flow<Location> = callbackFlow {
        try {
            client.lastLocation.addOnSuccessListener { cached ->
                if (cached != null) trySend(cached)
            }

            val request = LocationRequest.Builder(
                Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                5_000L
            )
                .setMinUpdateIntervalMillis(2_500L)
                .setMinUpdateDistanceMeters(3f)
                .build()

            val callback = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    result.lastLocation?.let { trySend(it) }
                }
            }

            client.requestLocationUpdates(request, callback, Looper.getMainLooper())
                .addOnFailureListener { close(it) }

            awaitClose { client.removeLocationUpdates(callback) }
        } catch (security: SecurityException) {
            close(security)
        }
    }
}

fun distanceMeters(from: Location, latitude: Double, longitude: Double): Float {
    val result = FloatArray(1)
    Location.distanceBetween(
        from.latitude, from.longitude,
        latitude, longitude,
        result
    )
    return result[0]
}

fun bearingFrom(from: Location, latitude: Double, longitude: Double): Float {
    val destination = Location("sticky-note-target").apply {
        this.latitude = latitude
        this.longitude = longitude
    }
    return from.bearingTo(destination)
}
