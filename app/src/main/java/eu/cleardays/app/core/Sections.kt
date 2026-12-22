package eu.cleardays.app.core

import java.time.LocalDate

/** The headings of the list, in their order. */
enum class Section { TODAY, THIS_WEEK, LATER, DAYS_SINCE }

/** Only sections that hold something. [byName] orders events of the same date. */
fun sections(
    events: List<Event>,
    today: LocalDate,
    byName: Comparator<String>,
): List<Pair<Section, List<Event>>> {
    val inSections = events.filterNot { it.isArchived(today) }.groupBy { it.section(today) }
    val names = Comparator<Event> { a, b -> byName.compare(a.name, b.name) }
    return Section.entries.mapNotNull { section ->
        val order =
            if (section == Section.DAYS_SINCE) compareByDescending<Event> { it.originalDate }
            else compareBy { it.nextDate(today) }
        inSections[section]?.let { section to it.sortedWith(order.then(names)) }
    }
}

private fun Event.section(today: LocalDate): Section {
    val next = nextDate(today) ?: return Section.DAYS_SINCE
    return when {
        next == today -> Section.TODAY
        next <= today.plusDays(7) -> Section.THIS_WEEK
        else -> Section.LATER
    }
}

/** Expired countdowns, the last expired first. */
fun archive(events: List<Event>, today: LocalDate): List<Event> =
    events.filter { it.isArchived(today) }.sortedByDescending { it.originalDate }
