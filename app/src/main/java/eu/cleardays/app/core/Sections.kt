package eu.cleardays.app.core

import java.time.LocalDate

/** The headings of the list, in their order. */
enum class Section { PINNED, TODAY, THIS_WEEK, LATER, DAYS_SINCE }

/** Only sections that hold something. [byName] orders events of the same date. */
fun sections(
    events: List<Event>,
    today: LocalDate,
    byName: Comparator<String>,
): List<Pair<Section, List<Event>>> {
    val inSections = events.filterNot { it.isArchived(today) }.groupBy { it.section(today) }
    val names = Comparator<Event> { a, b -> byName.compare(a.name, b.name) }
    return Section.entries.mapNotNull { section ->
        inSections[section]?.let { section to it.sortedWith(nearestFirst(today).then(names)) }
    }
}

/** What is still to come by its next date, then days since with the latest start first. */
private fun nearestFirst(today: LocalDate): Comparator<Event> =
    compareBy<Event, LocalDate?>(nullsLast()) { it.nextDate(today) }
        .thenByDescending { event -> event.originalDate.takeIf { event.nextDate(today) == null } }

private const val NEAR_DAYS = 30L

/** A birthday from the contacts that would crowd out the user's own events if it always showed. */
fun Event.isDistantBirthday(today: LocalDate): Boolean =
    contact != null && !pinned && nextDate(today).let { it != null && it > today.plusDays(NEAR_DAYS) }

private fun Event.section(today: LocalDate): Section {
    if (pinned) return Section.PINNED
    val next = nextDate(today) ?: return Section.DAYS_SINCE
    return when {
        next == today -> Section.TODAY
        next <= today.plusDays(7) -> Section.THIS_WEEK
        else -> Section.LATER
    }
}

/** Expired countdowns, the last expired first, then birthdays whose contact is gone, by name. */
fun archive(events: List<Event>, today: LocalDate): List<Event> {
    val (lost, expired) = events.filter { it.isArchived(today) }.partition { it.isLost }
    return expired.sortedByDescending { it.originalDate } + lost.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
}
