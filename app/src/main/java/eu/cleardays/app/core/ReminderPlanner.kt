package eu.cleardays.app.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** What was planned last, and who has been shown on [shownOn]. Local times, so 9:00 stays 9:00 in every zone. */
data class ReminderState(
    val plannedAt: LocalDateTime? = null,
    val plannedIds: Set<Long> = emptySet(),
    val shownOn: LocalDate? = null,
    val shownIds: Set<Long> = emptySet(),
)

data class DueReminder(val event: Event, val daysBefore: Int)

/** What to show now, when to look again, and what to hand in then as the last state. */
data class ReminderPlan(val show: List<DueReminder>, val nextAt: LocalDateTime?, val state: ReminderState)

/**
 * Shows only what an earlier call has planned, so that nothing a person changes brings a reminder
 * for a time that has already passed today.
 */
fun planReminders(
    events: List<Event>,
    time: LocalTime,
    birthdays: Boolean,
    now: LocalDateTime,
    last: ReminderState,
): ReminderPlan {
    val today = now.toLocalDate()
    val reminding = events.filter { birthdays || it.type != EventType.BIRTHDAY }

    val planned = last.plannedAt?.takeIf { it.toLocalDate() == today && it <= now }
        ?.let { last.plannedIds - last.shownIdsOn(today) }
        .orEmpty()
    val show = reminding.filter { it.id in planned }.mapNotNull { event ->
        event.daysBeforeOn(today)?.let { DueReminder(event, it) }
    }
    val shown = when {
        show.isNotEmpty() ->
            last.copy(shownOn = today, shownIds = last.shownIdsOn(today) + show.map { it.event.id })
        // A later day than today is kept: after a flight back over midnight it comes a second time.
        last.shownOn != null && last.shownOn >= today -> last
        else -> ReminderState()
    }

    val from = if (now.toLocalTime() < time) today else today.plusDays(1)
    val nextDays = reminding.mapNotNull { event ->
        val next = event.nextReminder(from)
        val repeated = next != null && event.id in shown.shownIdsOn(next)
        (if (repeated) event.nextReminder(next.plusDays(1)) else next)?.let { event.id to it }
    }
    val nextDay = nextDays.minOfOrNull { it.second }
    val nextAt = nextDay?.atTime(time)
    return ReminderPlan(
        show = show,
        nextAt = nextAt,
        state = shown.copy(
            plannedAt = nextAt,
            plannedIds = nextDays.filter { it.second == nextDay }.map { it.first }.toSet(),
        ),
    )
}

private fun ReminderState.shownIdsOn(day: LocalDate): Set<Long> = if (shownOn == day) shownIds else emptySet()

/** Which of its reminders falls on [day]; null when none does. */
private fun Event.daysBeforeOn(day: LocalDate): Int? =
    reminders.sorted().firstOrNull { before -> day.plusDays(before.toLong()).let { nextDate(it) == it } }

/** The first day from [from] on with a reminder. */
private fun Event.nextReminder(from: LocalDate): LocalDate? =
    reminders.mapNotNull { nextDate(from.plusDays(it.toLong()))?.minusDays(it.toLong()) }.minOrNull()
