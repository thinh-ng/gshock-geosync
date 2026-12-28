package com.thinh.gshockgeo

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.PersistableBundle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Runs the checks, one at a time; a location request or tide upload takes longer than a broadcast may run. */
class SyncJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val request = Request.from(params.extras)
        synchronized(lock) { running = true }
        work = scope.launch {
            try {
                // Reading the city list takes seconds; on the main thread Android kills the app as not responding.
                withContext(Dispatchers.Default) { WatchSync.check(this@SyncJob, request.full, request.reason) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                WatchSync.onFailure(this@SyncJob, request.reason, e)
            } finally {
                // A check can end without using the connection made for it. A queued one still needs it.
                val last = synchronized(lock) { queued == null }
                if (last) withContext(NonCancellable) { WatchSession.closeIdle() }
            }
            // WatchSync asks for its own retry; the next quarter's check covers the rest.
            jobFinished(params, false)
            synchronized(lock) {
                running = false
                queued?.let { schedule(this@SyncJob, it) }
                queued = null
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        // Scheduling the queued check also "stops" the one that has just finished.
        if (work?.isActive != true) return false
        val dropped = queued?.let { ", ${it.reason} check dropped" }.orEmpty()
        FileLog.i("check stopped by Android, reason ${params.stopReason}$dropped")
        synchronized(lock) {
            running = false
            queued = null
        }
        work?.cancel()
        return false
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    enum class Action { SCHEDULE, QUEUE, SKIP }

    class Request(val full: Boolean, val reason: String, val notBefore: Long) {
        /** This request, held back as long as [other] was: that delay is G-SHOCK MOVE's time to finish. */
        fun after(other: Request?): Request {
            if (other == null) return this
            return Request(full, reason, maxOf(notBefore, other.notBefore))
        }

        fun toBundle() = PersistableBundle().apply {
            putBoolean("full", full)
            putString("reason", reason)
            putLong("notBefore", notBefore)
        }

        companion object {
            fun from(bundle: PersistableBundle) =
                Request(bundle.getBoolean("full"), bundle.getString("reason") ?: "unknown", bundle.getLong("notBefore"))
        }
    }

    companion object {
        private const val JOB_ID = 1

        // How long Android may hold a due check back.
        private const val SLACK_MILLIS = 60_000L

        // Bounds the wait when the phone's clock is set back.
        private const val MAX_DELAY_MILLIS = 5 * 60_000L
        private val lock = Any()
        private var running = false
        private var queued: Request? = null

        /**
         * Scheduling under a running job's id would stop it mid-upload, so a full check requested during a
         * check waits for it to finish. A job past its time may be starting right now, so it counts as running.
         * A quarter check is dropped when any other check is running or due.
         */
        fun decide(running: Boolean, pending: Request?, request: Request, now: Long): Action {
            val busy = running || (pending != null && pending.notBefore <= now)
            return when {
                busy && request.full -> Action.QUEUE
                busy || (pending != null && !request.full) -> Action.SKIP
                else -> Action.SCHEDULE
            }
        }

        fun request(context: Context, full: Boolean, reason: String, delayMillis: Long = 0) {
            synchronized(lock) {
                val now = System.currentTimeMillis()
                val request = Request(full, reason, now + delayMillis)
                val pending = scheduler(context).getPendingJob(JOB_ID)?.let { Request.from(it.extras) }
                when (decide(running, pending, request, now)) {
                    Action.QUEUE -> {
                        FileLog.i("$reason check waits for the one running or due")
                        queued = request.after(queued)
                        // The queue dies with the process; this survives it.
                        WatchSync.requireSync(context)
                    }

                    Action.SKIP -> FileLog.i("$reason check skipped, another is running or due")

                    Action.SCHEDULE -> schedule(context, request.after(pending))
                }
            }
        }

        /** Drops what is waiting. A running check finishes: cut off midway it leaves the city names blank. */
        fun cancel(context: Context) {
            synchronized(lock) {
                queued = null
                if (!running) scheduler(context).cancel(JOB_ID)
            }
        }

        private fun schedule(context: Context, request: Request) {
            val delayMillis = (request.notBefore - System.currentTimeMillis()).coerceIn(0, MAX_DELAY_MILLIS)
            val job = JobInfo.Builder(JOB_ID, ComponentName(context, SyncJob::class.java))
                .setMinimumLatency(delayMillis)
                .setOverrideDeadline(delayMillis + SLACK_MILLIS)
                .setExtras(request.toBundle())
                .setPersisted(true)
                .build()
            scheduler(context).schedule(job)
        }

        private fun scheduler(context: Context) = context.getSystemService(JobScheduler::class.java)
    }
}
