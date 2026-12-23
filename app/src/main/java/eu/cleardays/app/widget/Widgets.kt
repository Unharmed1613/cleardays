package eu.cleardays.app.widget

import eu.cleardays.app.core.Event
import eu.cleardays.app.data.EventRepository
import eu.cleardays.app.data.Settings
import eu.cleardays.app.reminders.AlarmSetter
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The widgets on the home screen; tests bring their own. */
interface WidgetHost {
    fun widgetIds(): Set<Int>

    /** [event] is null when none is chosen or it was deleted. */
    fun show(widgetId: Int, event: Event?, today: LocalDate)
}

/** Brings the widgets in line with the stored events and the day. */
class Widgets(
    private val repository: EventRepository,
    private val settings: Settings,
    private val host: WidgetHost,
    private val nextDay: AlarmSetter,
    private val clock: () -> ZonedDateTime,
) {
    // Without it, an older state could overtake a newer one.
    private val mutex = Mutex()

    suspend fun refresh(): Unit = mutex.withLock {
        val now = clock()
        val today = now.toLocalDate()
        val ids = host.widgetIds()

        // First, so that a failure further down does not leave the widgets without the next day.
        nextDay.set(if (ids.isEmpty()) null else today.plusDays(1).atStartOfDay(now.zone).toInstant())
        if (ids.isEmpty()) return@withLock

        val chosen = settings.widgetEvents.first()
        val events = repository.events.first().associateBy { it.id }
        for (id in ids) host.show(id, chosen[id]?.let { events[it] }, today)
    }
}
