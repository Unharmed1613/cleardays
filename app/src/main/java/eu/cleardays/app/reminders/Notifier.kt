package eu.cleardays.app.reminders

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import eu.cleardays.app.MainActivity
import eu.cleardays.app.R
import eu.cleardays.app.core.DueReminder
import eu.cleardays.app.ui.reminderText
import java.time.Duration
import java.time.ZonedDateTime

/** The action of the intent that opens [MainActivity] on the event in [EXTRA_EVENT_ID]. */
const val ACTION_OPEN_EVENT = "eu.cleardays.app.OPEN_EVENT"
const val EXTRA_EVENT_ID = "eu.cleardays.app.EVENT_ID"

private const val CHANNEL = "reminders"
private const val TAG = "event"

/** Shows and removes notifications; does nothing while they are not allowed. */
open class Notifier(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    open fun show(due: DueReminder, now: ZonedDateTime) = post(due, now, silently = false)

    /** Removes the notifications of all events that are not in [due], and corrects the others where they changed. */
    fun keepOnly(due: List<DueReminder>, now: ZonedDateTime) {
        for (active in manager.activeNotifications.filter { it.tag == TAG }) {
            val current = due.firstOrNull { it.event.id.toInt() == active.id }
            val shown = active.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
            when {
                current == null -> manager.cancel(TAG, active.id)
                shown != title(current, now) -> post(current, now, silently = true)
            }
        }
    }

    private fun title(due: DueReminder, now: ZonedDateTime) =
        reminderText(context.resources, due, now.toLocalDate())

    // Lint does not know that areNotificationsEnabled() covers the permission.
    @SuppressLint("MissingPermission")
    private fun post(due: DueReminder, now: ZonedDateTime, silently: Boolean) {
        if (!manager.areNotificationsEnabled()) return
        // Again each time, so that the name follows the language.
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.reminders), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val midnight = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
        val hidden = builder(context.getString(R.string.reminder_hidden)).build()
        val notification = builder(title(due, now))
            .setContentIntent(openEvent(due.event.id))
            .setAutoCancel(true)
            .setOnlyAlertOnce(silently)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(hidden)
            // Tomorrow "today" is no longer true.
            .setTimeoutAfter(Duration.between(now, midnight).toMillis())
            .build()
        manager.notify(TAG, due.event.id.toInt(), notification)
    }

    private fun builder(title: String) = Notification.Builder(context, CHANNEL)
        .setSmallIcon(R.drawable.ic_notification)
        .setCategory(Notification.CATEGORY_REMINDER)
        .setContentTitle(title)

    /** The id also tells the intents of two events apart, which extras alone do not. */
    private fun openEvent(id: Long): PendingIntent = PendingIntent.getActivity(
        context,
        id.toInt(),
        Intent(context, MainActivity::class.java)
            .setAction(ACTION_OPEN_EVENT)
            .putExtra(EXTRA_EVENT_ID, id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
