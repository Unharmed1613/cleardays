package eu.cleardays.app.core

/** 1967-02-13, 19670213 or without a year --02-13; some apps add a time. */
private val DATE = Regex("""(?:(\d{4})-?|--)(\d{2})-?(\d{2})(?:T.*)?""")

/** Google and Android give the year 1604 to a birthday without one, other apps 0000. */
private val NO_YEAR = setOf(1604, 0)

/** Null when [text] is no date. The years 1604 and 0 stand for an unknown one. */
fun parseBirthday(text: String): EventDate? {
    val (year, month, day) = DATE.matchEntire(text.trim())?.destructured ?: return null
    return EventDate(day.toInt(), month.toInt(), year.toIntOrNull()?.takeIf { it !in NO_YEAR }).takeIf { it.exists() }
}

/** The birthday of one contact. [contactId] and [key] are Android's contact id and lookup key. */
data class ContactBirthday(val contactId: Long, val key: String, val name: String, val date: EventDate)

/**
 * The events to write so that they match [contacts]; new ones have id 0. Never deletes.
 * [moved]: event id to contact id, for links whose key has changed.
 */
fun followContacts(
    stored: List<Event>,
    contacts: List<ContactBirthday>,
    moved: Map<Long, Long>,
    newEvent: (ContactBirthday) -> Event,
): List<Event> {
    // Where several could take a contact, one that shows comes first, then the oldest.
    val free = stored.filter { it.type == EventType.BIRTHDAY }
        .sortedWith(compareBy({ it.contact?.state != ContactState.FOLLOWING }, { it.id }))
        .toMutableList()
    val left = contacts.toMutableList()
    val written = mutableListOf<Event>()

    fun match(fits: (Event, ContactBirthday) -> Boolean) = left.removeAll { contact ->
        val event = free.firstOrNull { fits(it, contact) } ?: return@removeAll false
        free.remove(event)
        written += event.following(contact)
        true
    }
    // From the surest sign to the weakest.
    match { event, contact -> event.contact?.key == contact.key }
    match { event, contact -> moved[event.id] == contact.contactId }
    match { event, contact -> event.contact != null && event.name == contact.name && event.date == contact.date }
    match { event, contact -> event.contact == null && event.isSamePerson(contact) }

    written += free.map { it.withoutContact() }
    written += left.map(newEvent)
    val before = stored.associateBy { it.id }
    return written.filter { it != before[it.id] }
}

/** The events to write when birthdays from contacts are switched off. What the user added stays with them. */
fun switchedOff(stored: List<Event>): List<Event> =
    stored.filter { it.contact?.state == ContactState.FOLLOWING }.map { it.leaving(ContactState.OFF) }

private fun Event.following(birthday: ContactBirthday): Event {
    val state = if (contact?.state == ContactState.HIDDEN) ContactState.HIDDEN else ContactState.FOLLOWING
    // Without a link so far, it was entered by hand.
    val link = ContactLink(birthday.contactId, birthday.key, state, own = contact?.own ?: true)
    return copy(name = birthday.name, date = birthday.date, contact = link)
}

private fun Event.withoutContact(): Event = when (contact?.state) {
    ContactState.FOLLOWING, ContactState.OFF -> leaving(ContactState.LOST)
    ContactState.HIDDEN, ContactState.LOST, null -> this
}

/** The user's own birthday stays as it is and only loses its link. */
private fun Event.leaving(state: ContactState): Event =
    copy(contact = contact!!.takeUnless { it.own }?.copy(state = state))

/** For a birthday entered by hand. A year that the contact does not have must not get lost. */
private fun Event.isSamePerson(birthday: ContactBirthday): Boolean =
    name.equals(birthday.name, ignoreCase = true) &&
        date.copy(year = null) == birthday.date.copy(year = null) &&
        (date.year == null || date.year == birthday.date.year)
