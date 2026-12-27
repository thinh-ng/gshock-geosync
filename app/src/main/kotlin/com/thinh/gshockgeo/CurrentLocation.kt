package com.thinh.gshockgeo

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.LocationRequest
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/** Where the phone is now: a recent fix when there is one, else Wi-Fi and cell, else GPS. */
object CurrentLocation {
    private const val RECENT_MILLIS = 60 * 60_000L
    private const val NETWORK_TIMEOUT_MILLIS = 20_000L
    // A cold GPS start far from the last fix can take over a minute.
    private const val GPS_TIMEOUT_MILLIS = 120_000L

    @SuppressLint("MissingPermission")
    suspend fun find(context: Context, maxAgeMillis: Long = RECENT_MILLIS): Location? {
        val manager = context.getSystemService(LocationManager::class.java)
        return try {
            recent(manager, maxAgeMillis)
                ?: request(context, manager, LocationManager.NETWORK_PROVIDER, NETWORK_TIMEOUT_MILLIS)
                ?: request(context, manager, LocationManager.GPS_PROVIDER, GPS_TIMEOUT_MILLIS)
        } catch (e: SecurityException) {
            FileLog.i(context, "no location permission: $e")
            null
        }
    }

    @SuppressLint("MissingPermission")
    private fun recent(manager: LocationManager, maxAgeMillis: Long): Location? =
        manager.allProviders.mapNotNull { manager.getLastKnownLocation(it) }
            .maxByOrNull { it.elapsedRealtimeNanos }
            ?.takeIf { it.elapsedRealtimeAgeMillis <= maxAgeMillis }

    @SuppressLint("MissingPermission")
    private suspend fun request(context: Context, manager: LocationManager, provider: String, timeoutMillis: Long): Location? {
        if (!manager.hasProvider(provider) || !manager.isProviderEnabled(provider)) return null
        val location = withTimeoutOrNull(timeoutMillis) {
            suspendCancellableCoroutine<Location> { continuation ->
                // getCurrentLocation gives up after 30 s, too soon for a cold GPS start.
                val listener = object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        manager.removeUpdates(this)
                        if (continuation.isActive) continuation.resume(location)
                    }
                }
                continuation.invokeOnCancellation { manager.removeUpdates(listener) }
                val request = LocationRequest.Builder(1_000).setQuality(LocationRequest.QUALITY_HIGH_ACCURACY).build()
                manager.requestLocationUpdates(provider, request, context.mainExecutor, listener)
            }
        }
        FileLog.i(context, "$provider fix: ${location?.let { "${it.latitude},${it.longitude}" } ?: "none"}")
        return location
    }
}
