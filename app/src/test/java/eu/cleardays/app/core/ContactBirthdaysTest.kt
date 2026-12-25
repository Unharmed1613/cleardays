package eu.cleardays.app.core

import eu.cleardays.app.core.ContactState.FOLLOWING
import eu.cleardays.app.core.ContactState.HIDDEN
import eu.cleardays.app.core.ContactState.LOST
import eu.cleardays.app.core.ContactState.OFF
import eu.cleardays.app.core.EventType.BIRTHDAY
import eu.cleardays.app.core.EventType.COUNTDOWN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ContactBirthdaysTest {
    private val february13 = EventDate(13, 2, 1967)

    private fun contact(
        name: String = "Mama",
        id: Long = 5,
        key: String = "key5",
        date: EventDate = february13,
    ) = ContactBirthday(id, key, name, date)

    private fun new(contact: ContactBirthday) = Event(
        type = BIRTHDAY, name = contact.name, date = contact.date, colorKey = "pink", symbolKey = "cake",
        contact = ContactLink(contact.contactId, contact.key),
    )

    /** A birthday that has got everything the user can add. */
    private fun followed(state: ContactState = FOLLOWING, id: Long = 1, contactId: Long = 5, name: String = "Mama") = Event(
        id = id, type = BIRTHDAY, name = name, date = february13, unit = CountUnit.WEEKS, reminders = setOf(1, 7),
        colorKey = "green", symbolKey = "park", note = "Blumen", pinned = true,
        contact = ContactLink(contactId, "key$contactId", state),
    )

    private fun follow(stored: List<Event>, vararg contacts: ContactBirthday, moved: Map<Long, Long> = emptyMap()) =
        followContacts(stored, contacts.toList(), moved, ::new)

    /** [stored] after the changes, as the database would hold it. */
    private fun apply(stored: List<Event>, changes: List<Event>): List<Event> {
        var id = stored.maxOfOrNull { it.id } ?: 0
        val written = changes.map { if (it.id == 0L) it.copy(id = ++id) else it }.associateBy { it.id }
        return (stored.associateBy { it.id } + written).values.sortedBy { it.id }
    }

    @Test
    fun datesOfAllKindsAreRead() {
        for (text in listOf("1967-02-13", "19670213", "1967-02-13T00:00:00.000Z", " 1967-02-13 ")) {
            assertEquals(text, february13, parseBirthday(text))
        }
        for (text in listOf("--02-13", "--0213", "1604-02-13", "0000-02-13")) {
            assertEquals(text, EventDate(13, 2, null), parseBirthday(text))
        }
        for (text in listOf("--02-29", "1604-02-29")) {
            assertEquals(text, EventDate(29, 2, null), parseBirthday(text))
        }
        for (text in listOf("2023-02-29", "1967-13-01", "0067-02-13", "13.2.1967", "")) {
            assertNull(text, parseBirthday(text))
        }
    }

    @Test
    fun newContactsBecomeEvents() {
        val zoe = contact("Zoe", 6, "key6", EventDate(29, 2, null))
        assertEquals(listOf(new(contact()), new(zoe)), follow(emptyList(), contact(), zoe))
    }

    @Test
    fun nothingChangesTheSecondTime() {
        val contacts = arrayOf(contact(), contact("Zoe", 6, "key6"), contact("Mama", 7, "key7"))
        val stored = apply(emptyList(), follow(emptyList(), *contacts))
        assertEquals(3, stored.size)
        assertEquals(emptyList<Event>(), follow(stored, *contacts))
    }

    @Test
    fun nameAndDateFollowTheRestStays() {
        val date = EventDate(14, 2, 1968)
        assertEquals(
            listOf(followed().copy(name = "Mutti", date = date)),
            follow(listOf(followed()), contact("Mutti", date = date)),
        )
    }

    @Test
    fun aNewKeyIsStillTheSameContact() {
        val link = ContactLink(9, "new")
        assertEquals(
            listOf(followed().copy(name = "Mutti", contact = link)),
            follow(listOf(followed()), contact("Mutti", 9, "new"), moved = mapOf(1L to 9L)),
        )
        assertEquals(
            listOf(followed().copy(contact = link)),
            follow(listOf(followed()), contact("Mama", 9, "new")),
        )
    }

    @Test
    fun twoContactsLinkedIntoOne() {
        val first = followed(id = 1, contactId = 5)
        val second = followed(id = 2, contactId = 6, name = "Mami")
        val both = contact("Mama", 5, "key5.key6")
        assertEquals(
            listOf(
                first.copy(contact = ContactLink(5, "key5.key6")),
                second.copy(contact = second.contact!!.copy(state = LOST)),
            ),
            follow(listOf(first, second), both, moved = mapOf(1L to 5L, 2L to 5L)).sortedBy { it.id },
        )
    }

    @Test
    fun theVisibleOneWinsOverTheHidden() {
        val hidden = followed(HIDDEN, id = 1, contactId = 5)
        val visible = followed(id = 2, contactId = 6)
        assertEquals(
            listOf(visible.copy(contact = ContactLink(5, "key5.key6"))),
            follow(listOf(hidden, visible), contact(key = "key5.key6"), moved = mapOf(1L to 5L, 2L to 5L)),
        )
    }

    @Test
    fun hiddenStaysHidden() {
        val hidden = followed(HIDDEN)
        assertEquals(listOf(hidden.copy(name = "Mutti")), follow(listOf(hidden), contact("Mutti")))
        assertEquals(emptyList<Event>(), follow(listOf(hidden)))
    }

    @Test
    fun aLostContactIsArchivedAndComesBack() {
        assertEquals(listOf(followed(LOST)), follow(listOf(followed())))
        assertEquals(emptyList<Event>(), follow(listOf(followed(LOST))))
        assertEquals(listOf(followed()), follow(listOf(followed(LOST)), contact()))
    }

    @Test
    fun ownBirthdaysAreAdopted() {
        fun own(year: Int?) = followed(name = "mama").copy(date = EventDate(13, 2, year), contact = null)
        val adopted = listOf(ownLinked())
        assertEquals(adopted, follow(listOf(own(null)), contact()))
        assertEquals(adopted, follow(listOf(own(1967)), contact()))

        val withoutYear = contact(date = EventDate(13, 2, null))
        assertEquals(listOf(new(withoutYear)), follow(listOf(own(1967)), withoutYear))
        val another = contact(date = EventDate(13, 2, 1968))
        assertEquals(listOf(new(another)), follow(listOf(own(1967)), another))
    }

    private fun ownLinked(state: ContactState = FOLLOWING) =
        followed(state).run { copy(contact = contact!!.copy(own = true)) }

    @Test
    fun ownBirthdaysStayWithoutTheirContact() {
        val own = ownLinked().copy(contact = null)
        assertEquals(listOf(own), switchedOff(listOf(ownLinked())))
        assertEquals(listOf(own), follow(listOf(ownLinked())))
        assertEquals(listOf(ownLinked()), follow(listOf(own), contact()))
    }

    @Test
    fun ownBirthdaysStayOwn() {
        assertEquals(
            listOf(ownLinked().copy(name = "Mutti", contact = ContactLink(9, "new", own = true))),
            follow(listOf(ownLinked()), contact("Mutti", 9, "new"), moved = mapOf(1L to 9L)),
        )
        assertEquals(listOf(ownLinked(HIDDEN).copy(name = "Mutti")), follow(listOf(ownLinked(HIDDEN)), contact("Mutti")))
        assertEquals(emptyList<Event>(), follow(listOf(ownLinked(HIDDEN))))
        assertEquals(emptyList<Event>(), switchedOff(listOf(ownLinked(HIDDEN))))
    }

    @Test
    fun aCountdownOfTheSameNameIsNotAdopted() {
        val countdown = event(COUNTDOWN, "2027-02-13", "Mama")
        assertEquals(listOf(new(contact())), follow(listOf(countdown), contact()))
    }

    @Test
    fun switchingOffAndOn() {
        val own = followed(id = 4).copy(contact = null, name = "Papa")
        val stored = listOf(followed(id = 1), followed(HIDDEN, 2, 6, "Zoe"), followed(LOST, 3, 7, "Opa"), own)

        val off = switchedOff(stored)
        assertEquals(listOf(followed(OFF, id = 1)), off)

        assertEquals(
            listOf(stored[0]),
            follow(apply(stored, off), contact(), contact("Zoe", 6, "key6")),
        )
        assertEquals(listOf(followed(LOST, id = 1)), follow(listOf(followed(OFF, id = 1))))
    }
}
