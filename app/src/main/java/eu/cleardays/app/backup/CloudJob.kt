package eu.cleardays.app.backup

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import eu.cleardays.app.App
import java.time.Duration
import kotlinx.coroutines.launch

/** 1 is the one that waits for the contacts. */
private const val JOB = 2

/** Backs up to the cloud once there is a network, also when the app is closed and after a restart of the phone. */
class CloudJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        val app = application as App
        app.scope.launch {
            var again = true
            try {
                again = app.cloud.runDue()
            } finally {
                jobFinished(params, again)
            }
        }
        return true
    }

    /** The network has gone, for instance. */
    override fun onStopJob(params: JobParameters): Boolean = true

    companion object {
        fun schedule(context: Context, wait: Duration?) {
            val scheduler = context.getSystemService(JobScheduler::class.java)
            when {
                wait == null -> scheduler.cancel(JOB)
                scheduler.getPendingJob(JOB) == null -> scheduler.schedule(
                    JobInfo.Builder(JOB, ComponentName(context, CloudJob::class.java))
                        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                        .setMinimumLatency(wait.toMillis())
                        .setPersisted(true)
                        .build(),
                )
            }
        }
    }
}
