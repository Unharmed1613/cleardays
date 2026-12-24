package eu.cleardays.app.core

import java.time.LocalDate

fun date(text: String): LocalDate = LocalDate.parse(text)

/** [date] is year-month-day, or --month-day without a year. */
fun event(
    type: EventType,
    date: String,
    name: String = "Event",
    id: Long = 1,
    unit: CountUnit = CountUnit.DAYS,
    carryOn: Boolean = false,
    reminders: Set<Int> = setOf(0),
    pinned: Boolean = false,
    contact: ContactState? = null,
): Event {
    val (day, month) = date.split("-").takeLast(2).map { it.toInt() }.reversed()
    val year = if (date.startsWith("--")) null else date.take(4).toInt()
    return Event(
        id = id, type = type, name = name, date = EventDate(day, month, year), unit = unit, carryOn = carryOn,
        reminders = reminders, colorKey = "blue", symbolKey = "star", pinned = pinned,
        contact = contact?.let { ContactLink(id, "key$id", it) },
    )
}
