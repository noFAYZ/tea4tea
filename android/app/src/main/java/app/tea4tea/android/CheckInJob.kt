package app.tea4tea.android

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context

/**
 * Background check-in about twice a day (platform JobScheduler, no WorkManager). Survives reboots (persisted).
 * The server restarts a tester's 14 days after a 48h gap, so 12h leaves room for Doze delays and a missed run.
 */
class CheckInJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        Api.init(applicationContext)
        if (!Api.verifying) {
            cancel(this)
            return false
        }
        Thread {
            val error = runCatching { Api.checkIn(applicationContext) }.exceptionOrNull()
            // Retry network errors with backoff; a phone removed on the web stops for good.
            jobFinished(params, error != null && (error as? HttpError)?.status != 401)
        }.start()
        return true
    }

    override fun onStopJob(params: JobParameters) = true

    companion object {
        private const val ID = 1
        private const val EVERY_MS = 12 * 60 * 60 * 1000L

        private fun scheduler(c: Context) = c.getSystemService(JobScheduler::class.java)

        /** Schedule unless already pending (re-scheduling would reset the 12h timer). */
        fun ensureScheduled(c: Context) {
            if (scheduler(c).getPendingJob(ID) != null) return
            val job = JobInfo.Builder(ID, ComponentName(c, CheckInJob::class.java))
                .setPeriodic(EVERY_MS)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPersisted(true)
                .build()
            scheduler(c).schedule(job)
        }

        fun cancel(c: Context) = scheduler(c).cancel(ID)
    }
}
