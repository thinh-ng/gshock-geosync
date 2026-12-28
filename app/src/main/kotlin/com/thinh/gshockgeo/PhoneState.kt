package com.thinh.gshockgeo

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.PowerManager
import android.provider.Settings
import java.util.TimeZone

/** The phone settings that can stop a check from working. */
object PhoneState {
    fun describe(context: Context): List<Pair<String, String>> {
        val location = context.getSystemService(LocationManager::class.java)
        val power = context.getSystemService(PowerManager::class.java)
        val alarms = context.getSystemService(AlarmManager::class.java)
        fun granted(permission: String) = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
        fun state(provider: String) = if (location.hasProvider(provider) && location.isProviderEnabled(provider)) "on" else "off"
        val locationPermission = when {
            !granted(Manifest.permission.ACCESS_COARSE_LOCATION) -> "denied"
            !granted(Manifest.permission.ACCESS_BACKGROUND_LOCATION) -> "only while open"
            !granted(Manifest.permission.ACCESS_FINE_LOCATION) -> "approximate only"
            else -> "always"
        }
        val autoZone = if (Settings.Global.getInt(context.contentResolver, Settings.Global.AUTO_TIME_ZONE, 0) == 1) "automatic" else "manual"
        return listOf(
            "location permission" to locationPermission,
            "nearby devices" to if (granted(Manifest.permission.BLUETOOTH_CONNECT) && granted(Manifest.permission.BLUETOOTH_SCAN)) "allowed" else "denied",
            "Wi-Fi/cell location" to state(LocationManager.NETWORK_PROVIDER),
            "GPS" to state(LocationManager.GPS_PROVIDER),
            "battery" to if (power.isIgnoringBatteryOptimizations(context.packageName)) "unrestricted" else "restricted",
            "battery saver" to if (power.isPowerSaveMode) "on" else "off",
            "exact alarms" to if (alarms.canScheduleExactAlarms()) "allowed" else "denied",
            "internet" to internet(context),
            "time zone" to "${TimeZone.getDefault().id}, $autoZone",
        )
    }

    fun summary(context: Context) = describe(context).joinToString("; ") { (name, value) -> "$name $value" }

    private fun internet(context: Context): String {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val network = manager.getNetworkCapabilities(manager.activeNetwork) ?: return "none"
        return listOfNotNull(
            "Wi-Fi".takeIf { network.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) },
            "mobile".takeIf { network.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) },
            "VPN".takeIf { network.hasTransport(NetworkCapabilities.TRANSPORT_VPN) },
            "no access".takeIf { !network.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) },
        ).joinToString("+").ifEmpty { "other" }
    }
}
