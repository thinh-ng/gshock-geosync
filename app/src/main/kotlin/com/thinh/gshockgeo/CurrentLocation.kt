package com.thinh.gshockgeo

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.LocationRequest
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/** Where the phone is now: a recent fix when there is one, else Wi-Fi and cell, else GPS. */
object CurrentLocation {
    private const val NETWORK_TIMEOUT_MILLIS = 20_000L

    /**
     * Android may answer a background request with a location it already had, so an answer older than
     * [maxAgeMillis] is used only when no source has a newer one.
     */
    suspend fun find(context: Context, maxAgeMillis: Long, gpsTimeoutMillis: Long): Location? {
        val manager = context.getSystemService(LocationManager::class.java)

        fun isFresh(location: Location) = location.elapsedRealtimeAgeMillis <= maxAgeMillis
        return try {
            val known = newestKnown(manager)
            if (known != null && isFresh(known)) return known
            val fromNetwork = request(context, manager, LocationManager.NETWORK_PROVIDER, NETWORK_TIMEOUT_MILLIS)
            if (fromNetwork != null && isFresh(fromNetwork)) return fromNetwork
            val fromGps = request(context, manager, LocationManager.GPS_PROVIDER, gpsTimeoutMillis)
            listOfNotNull(known, fromNetwork, fromGps).maxByOrNull { it.elapsedRealtimeNanos }
        } catch (e: SecurityException) {
            FileLog.i("no location permission: $e")
            null
        }
    }

    fun describe(location: Location) = String.format(
        Locale.ROOT,
        "%.4f,%.4f from %s, accurate to %.0f m, %d s old",
        location.latitude,
        location.longitude,
        location.provider,
        location.accuracy,
        location.elapsedRealtimeAgeMillis / 1000,
    )

    @SuppressLint("MissingPermission")
    private fun newestKnown(manager: LocationManager): Location? =
        manager.allProviders.mapNotNull { manager.getLastKnownLocation(it) }.maxByOrNull { it.elapsedRealtimeNanos }

    @SuppressLint("MissingPermission")
    private suspend fun request(
        context: Context,
        manager: LocationManager,
        provider: String,
        timeoutMillis: Long,
    ): Location? {
        if (!manager.hasProvider(provider) || !manager.isProviderEnabled(provider)) {
            FileLog.i("$provider location is off")
            return null
        }
        val location = withTimeoutOrNull(timeoutMillis) { awaitUpdate(context, manager, provider) }
        if (location == null) FileLog.i("$provider location gave no answer in ${timeoutMillis / 1000} s")
        return location
    }

    /** getCurrentLocation gives up after 30 s, too soon for a cold GPS start. */
    @SuppressLint("MissingPermission")
    private suspend fun awaitUpdate(context: Context, manager: LocationManager, provider: String): Location =
        suspendCancellableCoroutine { continuation ->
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
