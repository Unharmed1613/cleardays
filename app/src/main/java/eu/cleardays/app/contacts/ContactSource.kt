package eu.cleardays.app.contacts

import eu.cleardays.app.core.ContactBirthday
import eu.cleardays.app.core.ContactLink
import eu.cleardays.app.core.parseBirthday
import eu.cleardays.app.ui.edit.cleaned

/** One birthday as the phone stores it. */
data class ContactRow(val rowId: Long, val contactId: Long, val key: String, val name: String?, val date: String?)

data class ReadBirthdays(val birthdays: List<ContactBirthday>, val unreadable: Int)

/** The phone's contacts; tests bring their own. Only ever read. */
interface ContactSource {
    val allowed: Boolean

    /** Throws when the contacts cannot be read; never an empty list instead. */
    suspend fun rows(): List<ContactRow>

    /** The contact that [link] leads to by now; null when there is none. */
    suspend fun find(link: ContactLink): Long?
}

/** One birthday per contact, a date with its year first, then the one stored first. Unreadable is a contact without any. */
fun birthdaysOf(rows: List<ContactRow>): ReadBirthdays {
    val contacts = rows.groupBy { it.contactId }.values
    val birthdays = contacts.mapNotNull { ofOneContact ->
        ofOneContact.sortedBy { it.rowId }.mapNotNull { it.toBirthday() }.let { all ->
            all.firstOrNull { it.date.year != null } ?: all.firstOrNull()
        }
    }
    return ReadBirthdays(birthdays, unreadable = contacts.size - birthdays.size)
}

private fun ContactRow.toBirthday(): ContactBirthday? {
    val name = cleaned(name.orEmpty()).ifEmpty { return null }
    return ContactBirthday(contactId, key, name, parseBirthday(date.orEmpty()) ?: return null)
}
