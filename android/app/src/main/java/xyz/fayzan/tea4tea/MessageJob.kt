package xyz.fayzan.tea4tea

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context

/**
 * While the app is closed: every ~15 minutes (Android's shortest period) look for unread messages newer than the
 * last notification and notify, one per person.
 * ponytail: up to 15 min late (more in Doze); instant closed-app delivery needs FCM push from the server.
 */
class MessageJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        Auth.init(applicationContext)
        if (Auth.user == null) return false
        Thread {
            runCatching { check(applicationContext) }
            jobFinished(params, false)
        }.start()
        return true
    }

    override fun onStopJob(params: JobParameters) = true

    companion object {
        private const val ID = 2

        fun check(c: Context) {
            val since = Notify.since(c)
            val msgs = Db.unreadSince(since)
            if (since == null) { // first run: start from now, don't replay old messages
                Notify.seen(c, msgs.maxOfOrNull { it.at } ?: java.time.Instant.now().toString())
                return
            }
            msgs.groupBy { it.from }.forEach { (from, list) ->
                Notify.post(c, from, Db.person(from).name, list.last().preview, list.size)
            }
            msgs.maxOfOrNull { it.at }?.let { Notify.seen(c, it) }
        }

        fun ensureScheduled(c: Context) {
            val s = c.getSystemService(JobScheduler::class.java)
            if (s.getPendingJob(ID) != null) return
            s.schedule(
                JobInfo.Builder(ID, ComponentName(c, MessageJob::class.java))
                    .setPeriodic(15 * 60 * 1000L)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPersisted(true)
                    .build(),
            )
        }
    }
}
