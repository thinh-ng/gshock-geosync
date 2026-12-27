package com.thinh.gshockgeo

import android.Manifest
import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.text.format.DateUtils
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.time.Instant
import java.time.ZoneId

/** Asks for the permissions, then shows the last verdict, location, phone state and log. */
class MainActivity : Activity() {
    private val foreground = arrayOf(
        Manifest.permission.BLUETOOTH_CONNECT,
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
    )
    private val handler = Handler(Looper.getMainLooper())
    private val refresh = object : Runnable {
        override fun run() {
            show()
            handler.postDelayed(this, REFRESH_MILLIS)
        }
    }
    private lateinit var verdict: TextView
    private lateinit var details: TextView
    private lateinit var log: TextView
    private var shownLogSize = -1L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildScreen())
        // Opening the app also restarts the checks after a force stop.
        CheckAlarm.scheduleNext(this)
        if (savedInstanceState == null) askPermissions()
    }

    override fun onResume() {
        super.onResume()
        handler.post(refresh)
    }

    override fun onPause() {
        handler.removeCallbacks(refresh)
        super.onPause()
    }

    private fun buildScreen(): ScrollView {
        val padding = (16 * resources.displayMetrics.density).toInt()
        fun text(size: Float) = TextView(this).apply {
            textSize = size
            setTextIsSelectable(true)
            setPadding(0, padding / 2, 0, padding / 2)
        }
        verdict = text(20f)
        details = text(14f)
        log = text(11f).apply { typeface = Typeface.MONOSPACE }
        val buttons = LinearLayout(this).apply {
            addView(button("Check now") { SyncJob.request(this@MainActivity, full = true, reason = "button") }, buttonLayout())
            addView(button("Share log") { shareLog() }, buttonLayout())
        }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, padding, padding, padding)
            listOf(verdict, buttons, details, log).forEach { addView(it, MATCH_PARENT, WRAP_CONTENT) }
        }
        return ScrollView(this).apply {
            addView(column)
            setOnApplyWindowInsetsListener { view, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                WindowInsets.CONSUMED
            }
        }
    }

    private fun button(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        setOnClickListener { onClick() }
    }

    private fun buttonLayout() = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)

    private fun show() {
        val status = WatchSync.status(this)
        val now = System.currentTimeMillis()
        verdict.update(when {
            status.verdict == null -> "No check has run yet"
            now - status.verdictAt > STALE_MILLIS -> "Checks have stopped. The last one ran ${ago(status.verdictAt)}: ${status.verdict}"
            else -> "${status.verdict.replaceFirstChar { it.uppercase() }} (${ago(status.verdictAt)})"
        })
        val rows = listOf(
            "Watch station" to (status.station ?: "none sent yet"),
            "Watch last right" to if (status.syncedAt == 0L) "never" else ago(status.syncedAt),
            "Waiting to be sent" to if (status.needsSync) "yes" else "no",
            "Watch location" to (status.location ?: "none sent yet"),
            "Phone location" to (status.here?.let { "$it when checked, found ${ago(status.hereAt)}" } ?: "never found"),
            "Next check" to clock(CheckAlarm.nextAfter(now)),
        ) + PhoneState.describe(this).map { (name, value) -> name.replaceFirstChar { it.uppercase() } to value }
        details.update(rows.joinToString("\n") { (name, value) -> "$name: $value" })
        val logSize = FileLog.size()
        if (logSize != shownLogSize) log.text = FileLog.tail(LOG_LINES).joinToString("\n")
        shownLogSize = logSize
    }

    /** Setting the same text again would drop the user's selection. */
    private fun TextView.update(value: String) {
        if (text.toString() != value) text = value
    }

    private fun ago(millis: Long) = DateUtils.getRelativeTimeSpanString(millis, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)

    private fun clock(millis: Long) = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalTime().toString()

    /** Through Downloads: another app cannot open a file in this app's own folder. */
    private fun shareLog() {
        val file = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, "gshock-geosync-log.txt")
            put(MediaStore.Downloads.MIME_TYPE, "text/plain")
        }
        val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, file) ?: return
        contentResolver.openOutputStream(uri)?.use { it.write(FileLog.readAll().toByteArray()) }
        val share = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivity(Intent.createChooser(share, null))
    }

    private fun askPermissions() {
        when {
            foreground.any { !granted(it) } -> requestPermissions(foreground, FOREGROUND)
            // Android only offers "Allow all the time" as a separate, later request.
            !granted(Manifest.permission.ACCESS_BACKGROUND_LOCATION) ->
                requestPermissions(arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION), BACKGROUND)
            else -> SyncJob.request(this, full = false, reason = "app opened")
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (grantResults.isNotEmpty() && grantResults.all { it == PackageManager.PERMISSION_GRANTED }) askPermissions()
    }

    private fun granted(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private companion object {
        const val FOREGROUND = 1
        const val BACKGROUND = 2
        const val REFRESH_MILLIS = 2_000L
        const val LOG_LINES = 200
        // Two missed quarters.
        const val STALE_MILLIS = 35 * 60_000L
    }
}
