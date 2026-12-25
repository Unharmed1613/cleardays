package eu.cleardays.app.backup

import eu.cleardays.app.core.ContactState
import eu.cleardays.app.core.Event

enum class ImportMode {
    /** Leaves out what is there already. */
    ADD,

    /** Afterwards there is only what the file holds. */
    REPLACE,
}

data class EventChange(val write: List<Event>, val delete: Set<Long>)

/**
 * What an import of [incoming] does to the [stored] events, hidden ones included.
 * An event that is there already keeps its id, so that widgets go on showing it.
 */
fun planImport(stored: List<Event>, incoming: List<Event>, mode: ImportMode, contactsOn: Boolean): EventChange {
    val left = stored.toMutableList()
    val write = mutableListOf<Event>()
    for (event in incoming) {
        val known = left.firstOrNull { it.sameContactAs(event) } ?: left.firstOrNull { it.sameDayAs(event) }
        if (known != null) left -= known
        when {
            known == null -> write += event.settled(contactsOn).copy(id = 0)
            mode == ImportMode.REPLACE -> write += event.settled(contactsOn).copy(id = known.id)
        }
    }
    return EventChange(write, if (mode == ImportMode.REPLACE) left.map { it.id }.toSet() else emptySet())
}

private fun Event.sameContactAs(other: Event) = contact != null && contact.key == other.contact?.key

private fun Event.sameDayAs(other: Event) = type == other.type && date == other.date && name.trim() == other.name.trim()

/**
 * Whether birthdays follow their contacts is a matter of this phone, not of the file.
 * Where they do not, one entered by hand stays and only loses its link, as when the user switches them off.
 */
private fun Event.settled(contactsOn: Boolean): Event = when (contact?.state) {
    ContactState.FOLLOWING -> if (contactsOn) this
        else copy(contact = contact.takeUnless { it.own }?.copy(state = ContactState.OFF))
    ContactState.OFF -> if (contactsOn) copy(contact = contact.copy(state = ContactState.FOLLOWING)) else this
    else -> this
}
