package com.thinh.gshockgeo

import android.Manifest
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.thinh.gshockgeo.ui.AppFrame
import com.thinh.gshockgeo.ui.WatchModel

/** Asks for the permissions and shows the app; the watch stays connected while this is on screen. */
class MainActivity : ComponentActivity() {
    private val foreground = arrayOf(
        Manifest.permission.BLUETOOTH_CONNECT,
        Manifest.permission.BLUETOOTH_SCAN,
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
    )
    private val model: WatchModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        setContent { AppFrame(model, openBluetooth = ::openBluetooth, shareLog = ::shareLog) }
        // Opening the app also restarts the checks after a force stop.
        CheckAlarm.scheduleNext(this)
        if (savedInstanceState == null) askPermissions()
    }

    override fun onStart() {
        super.onStart()
        model.onScreen()
    }

    override fun onStop() {
        model.offScreen()
        super.onStop()
    }

    private fun openBluetooth() = startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))

    /** Through Downloads: another app cannot open a file in this app's own folder. */
    private fun shareLog() {
        val file = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, "gshock-geosync-log.txt")
            put(MediaStore.Downloads.MIME_TYPE, "text/plain")
        }
        val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, file) ?: return
        contentResolver.openOutputStream(uri)?.use { it.write(FileLog.readAll().toByteArray()) }
        val share = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivity(Intent.createChooser(share, null))
    }

    private fun askPermissions() {
        when {
            foreground.any { !granted(it) } -> requestPermissions(foreground, FOREGROUND)

            // Android only offers "Allow all the time" as a separate, later request.
            !granted(Manifest.permission.ACCESS_BACKGROUND_LOCATION) ->
                requestPermissions(arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION), BACKGROUND)

            else -> if (AppSettings.autoSync(this)) SyncJob.request(this, full = false, reason = "app opened")
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (grantResults.isNotEmpty() && grantResults.all { it == PackageManager.PERMISSION_GRANTED }) askPermissions()
        model.connect()
    }

    private fun granted(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private companion object {
        const val FOREGROUND = 1
        const val BACKGROUND = 2
    }
}
