package eu.cleardays.app.reminders

import eu.cleardays.app.core.EventType
import eu.cleardays.app.core.planReminders
import eu.cleardays.app.core.reminderOn
import eu.cleardays.app.data.EventRepository
import eu.cleardays.app.data.Settings
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Brings notifications and the alarm in line with the stored events and settings. */
class Reminders(
    private val repository: EventRepository,
    private val settings: Settings,
    private val notifier: Notifier,
    private val alarm: AlarmSetter,
    private val clock: () -> ZonedDateTime,
) {
    // An alarm and a start of the app can come at once; each would show the same reminder.
    private val mutex = Mutex()

    /** Changes nothing that would call the repository's onChanged, which leads here. */
    suspend fun refresh(): Unit = mutex.withLock {
        val now = clock()
        val today = now.toLocalDate()
        val events = repository.events.first()
        val birthdays = settings.birthdayReminders.first()
        val plan = planReminders(
            events, settings.reminderTime.first(), birthdays, now.toLocalDateTime(), settings.reminderState.first(),
        )

        // First, so that a failure further down does not leave the app without an alarm.
        alarm.set(plan.nextAt?.atZone(now.zone)?.toInstant())
        plan.show.forEach { notifier.show(it, now) }
        settings.setReminderState(plan.state)

        val stillDue = events.filter { birthdays || it.type != EventType.BIRTHDAY }.mapNotNull { it.reminderOn(today) }
        notifier.keepOnly(stillDue, now)
    }
}
