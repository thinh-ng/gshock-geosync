package com.thinh.gshockgeo

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/**
 * Debug builds only. Test hooks driven over adb:
 *   am broadcast -n com.thinh.gshockgeo/.DebugReceiver --es cmd raw --es hex "'1d, 1e 00'"  (comma-separated reads share one session)
 *   am broadcast -n com.thinh.gshockgeo/.DebugReceiver --es cmd sun --ed lat 21.03 --ed lon 105.85
 *   am broadcast -n com.thinh.gshockgeo/.DebugReceiver --es cmd city --ed lat 21.03 --ed lon 105.85
 *   am broadcast -n com.thinh.gshockgeo/.DebugReceiver --es cmd custom --es name TEST --ed lat 21.0 --ed lon 105.9 --ei port 2503
 *   am broadcast -n com.thinh.gshockgeo/.DebugReceiver --es cmd sync  (a full check; "quarter" for a quarter check)
 *   am broadcast -n com.thinh.gshockgeo/.DebugReceiver --es cmd steps  (logs the raw step data and leaves it on the watch)
 *   am broadcast -n com.thinh.gshockgeo/.DebugReceiver --es cmd clock --ei ms -500  (the watch's minute, asked that long after the next minute starts)
 *   am broadcast -n com.thinh.gshockgeo/.DebugReceiver --es cmd lookout  (waits for the watch as after a missed check)
 *   am broadcast -n com.thinh.gshockgeo/.DebugReceiver --es cmd fix  (ignores recent fixes)
 */
class DebugReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Main).launch {
            try {
                // A background broadcast is killed as an ANR at 60 s; a BLE session can wait longer.
                withTimeout(50_000) { run(context, intent) }
            } catch (e: Exception) {
                Log.e(TAG, "debug command failed", e)
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun run(context: Context, intent: Intent) {
        when (intent.getStringExtra("cmd")) {
            "sync" -> SyncJob.request(context, full = true, reason = "debug")

            "quarter" -> SyncJob.request(context, full = false, reason = "debug quarter")

            "fix" -> Log.i(TAG, "fix: ${CurrentLocation.find(context, maxAgeMillis = 0, gpsTimeoutMillis = 25_000)}")

            "sun" -> {
                val lat = intent.getDoubleExtra("lat", 0.0)
                val lon = intent.getDoubleExtra("lon", 0.0)
                val (rise, set) = SunTimes.minutes(lat, lon) ?: return
                val local = { m: Double -> "%02d:%02d".format(((m + 420) / 60).toInt() % 24, ((m + 420) % 60).toInt()) }
                Log.i(TAG, "sun at $lat,$lon: rise ${local(rise)} set ${local(set)} (UTC+7)")
            }

            "city" -> {
                val lat = intent.getDoubleExtra("lat", 0.0)
                val lon = intent.getDoubleExtra("lon", 0.0)
                Log.i(TAG, "city at $lat,$lon: ${CityName.lookup(context, lat, lon)}")
            }

            "custom" -> {
                val lat = intent.getDoubleExtra("lat", 0.0)
                val lon = intent.getDoubleExtra("lon", 0.0)
                val name = intent.getStringExtra("name") ?: "TEST"
                val id = intent.getIntExtra("id", 9001)
                val base = intent.getIntExtra("port", 0)
                val station =
                    TidePorts.byId(context, base)?.relocated(id, name, lat, lon) ?: TidePort.flat(id, name, lat, lon)
                WatchSession.use(context) { link ->
                    Log.i(TAG, "custom upload ok=${TideTransfer.upload(link, station, ZoneRule.currentOffset())}")
                }
            }

            "rawwrite" -> {
                WatchSession.use(context) { link ->
                    for (frame in intent.getStringExtra("hex")!!.split(",")) {
                        link.write(frame.trim().split(" ").map { it.toInt(16).toByte() }.toByteArray())
                    }
                }
            }

            "lookout" -> Lookout.start(context)

            "steps" -> WatchSession.use(context) { link ->
                val hex = StepLog.peek(link)?.hex() ?: "nothing"
                hex.chunked(3000).forEach { Log.i(TAG, "steps: $it") }
            }

            "clock" -> WatchSession.use(context) { link ->
                val nextMinute = LocalTime.now().truncatedTo(ChronoUnit.MINUTES).plusMinutes(1)
                val askAt = nextMinute.plus(intent.getIntExtra("ms", 0).toLong(), ChronoUnit.MILLIS)
                delay(ChronoUnit.MILLIS.between(LocalTime.now(), askAt))
                val asked = LocalTime.now()
                val minute = StepLog.peek(link)?.getOrNull(6)?.toInt()?.inv()?.and(0xFF)
                Log.i(TAG, "clock: asked $asked, watch minute $minute")
            }

            "raw" -> {
                WatchSession.use(context) { link ->
                    for (frame in intent.getStringExtra("hex")!!.split(",")) {
                        link.read(frame.trim().split(" ").map { it.toInt(16).toByte() }.toByteArray())
                    }
                }
            }
        }
    }

    private companion object {
        const val TAG = "GShockGeo"
    }
}
