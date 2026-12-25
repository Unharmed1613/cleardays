package eu.cleardays.app.core

import java.time.LocalDate
import java.time.Year
import java.time.YearMonth

enum class EventType { COUNTDOWN, DAYS_SINCE, BIRTHDAY, ANNIVERSARY }

/** [year] is null only for a [EventType.BIRTHDAY]. */
data class EventDate(val day: Int, val month: Int, val year: Int?)

fun LocalDate.toEventDate() = EventDate(dayOfMonth, monthValue, year)

enum class ContactState {
    /** Shows, and follows its contact. */
    FOLLOWING,

    /** The user does not want to see it. */
    HIDDEN,

    /** The contact or its birthday is gone: archived. */
    LOST,

    /** Birthdays from contacts are switched off. */
    OFF,
}

/**
 * Leads from a birthday to its contact. [id] and [key] are Android's contact id and lookup key; either can change.
 * [own]: entered by hand and linked later, so it stays when the contact goes.
 */
data class ContactLink(
    val id: Long,
    val key: String,
    val state: ContactState = ContactState.FOLLOWING,
    val own: Boolean = false,
)

data class Event(
    val id: Long = 0,
    val type: EventType,
    val name: String,
    /** The original date: every count and every repeat is computed from it. */
    val date: EventDate,
    val unit: CountUnit = CountUnit.DAYS,
    val countFirstDay: Boolean = false,
    /** A countdown's intention to go on as days since once its date is over. */
    val carryOn: Boolean = false,
    /** Days before; 0 is the day itself. */
    val reminders: Set<Int> = setOf(0),
    val colorKey: String,
    val symbolKey: String,
    val note: String = "",
    /** Stands in a section of its own above all others. */
    val pinned: Boolean = false,
    /** Only a birthday from the phone's contacts has one. */
    val contact: ContactLink? = null,
)

val REMINDER_CHOICES = listOf(0, 1, 3, 7, 14)

/** The original date in full; null for a birthday without its year. */
val Event.originalDate: LocalDate? get() = date.year?.let { LocalDate.of(it, date.month, date.day) }

/** A COUNTDOWN with carryOn is DAYS_SINCE from the day after its date. */
fun Event.typeOn(today: LocalDate): EventType =
    if (carryOn && isOver(today)) EventType.DAYS_SINCE else type

/** The event as it is on [today]: type changed if it carried on, with carryOn off. This is what the form edits and saves. */
fun Event.settledOn(today: LocalDate): Event =
    if (typeOn(today) == type) this
    else copy(type = EventType.DAYS_SINCE, carryOn = false, reminders = emptySet())

fun Event.isArchived(today: LocalDate): Boolean = isLost || isOver(today) && !carryOn

/** A birthday whose contact is gone. */
val Event.isLost: Boolean get() = contact?.state == ContactState.LOST

private fun Event.isOver(today: LocalDate) = type == EventType.COUNTDOWN && originalDate!! < today

/** Next date today or later; null for DAYS_SINCE and in the archive. */
fun Event.nextDate(today: LocalDate): LocalDate? = when {
    isLost || type == EventType.DAYS_SINCE -> null
    type == EventType.COUNTDOWN -> originalDate!!.takeIf { it >= today }
    else -> {
        val first = originalDate
        if (first != null && first > today) first
        else date.inYear(today.year).takeIf { it >= today } ?: date.inYear(today.year + 1)
    }
}

/** 29 February falls on 1 March in common years. */
private fun EventDate.inYear(year: Int): LocalDate =
    if (month == 2 && day == 29 && !Year.isLeap(year.toLong())) LocalDate.of(year, 3, 1)
    else LocalDate.of(year, month, day)

/** Age or number of years at [occurrence]; null without a year and for 0. */
fun Event.yearsAt(occurrence: LocalDate): Int? {
    if (type != EventType.BIRTHDAY && type != EventType.ANNIVERSARY) return null
    return date.year?.let { occurrence.year - it }?.takeIf { it > 0 }
}

/** Empty in the archive; screens say there why the event is in it instead of a number. */
fun Event.spanOn(today: LocalDate): Span = when (typeOn(today)) {
    EventType.DAYS_SINCE -> countSince(originalDate!!, today, unit, countFirstDay)
    else -> nextDate(today)?.let { countUntil(it, today, unit) } ?: Span()
}

enum class DateProblem { MISSING, IMPOSSIBLE, IS_PAST, IS_FUTURE }

/** A smaller year is one typed with two digits, not a birthday in the Middle Ages. */
private const val EARLIEST_YEAR = 1000
private const val LATEST_YEAR = 9999

/** [unchangedExpired]: an archived countdown keeps its old date. */
fun dateProblem(type: EventType, date: EventDate?, today: LocalDate, unchangedExpired: Boolean): DateProblem? {
    if (date == null || (date.year == null && type != EventType.BIRTHDAY)) return DateProblem.MISSING
    if (!date.exists()) return DateProblem.IMPOSSIBLE
    val full = LocalDate.of(date.year ?: return null, date.month, date.day)
    return when {
        type == EventType.COUNTDOWN -> DateProblem.IS_PAST.takeIf { full < today && !unchangedExpired }
        else -> DateProblem.IS_FUTURE.takeIf { full > today }
    }
}

fun EventDate.exists(): Boolean =
    month in 1..12 &&
        (year == null || year in EARLIEST_YEAR..LATEST_YEAR) &&
        // Without a year, 29 February is a day like any other.
        YearMonth.of(year ?: 2000, month).isValidDay(day)
