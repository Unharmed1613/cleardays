package eu.cleardays.app.contacts

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.provider.ContactsContract
import eu.cleardays.app.App
import kotlinx.coroutines.launch

private const val JOB = 1

/** Runs once a while after the phone's contacts have changed, also when the app is closed. */
class ContactsJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        val app = application as App
        app.scope.launch {
            try {
                app.contacts.refresh()
            } finally {
                // The job is good for one time only. The next one takes the place of finishing this one:
                // that way changes made meanwhile are not lost, and any earlier it would stop this one.
                if (app.contacts.isFollowing()) schedule(app) else jobFinished(params, false)
            }
        }
        return true
    }

    /** Stopped before it was done: once more, later. */
    override fun onStopJob(params: JobParameters): Boolean = true

    companion object {
        /** Waits for changes from now on, or no longer. A restart of the phone ends the waiting. */
        fun watch(context: Context, on: Boolean) {
            val scheduler = context.getSystemService(JobScheduler::class.java)
            when {
                !on -> scheduler.cancel(JOB)
                scheduler.getPendingJob(JOB) == null -> schedule(context)
            }
        }

        private fun schedule(context: Context) {
            val contacts = JobInfo.TriggerContentUri(
                ContactsContract.AUTHORITY_URI, JobInfo.TriggerContentUri.FLAG_NOTIFY_FOR_DESCENDANTS,
            )
            context.getSystemService(JobScheduler::class.java).schedule(
                JobInfo.Builder(JOB, ComponentName(context, ContactsJob::class.java))
                    .addTriggerContentUri(contacts)
                    .setTriggerContentUpdateDelay(10_000)
                    .setTriggerContentMaxDelay(120_000)
                    .build(),
            )
        }
    }
}
