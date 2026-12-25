package eu.cleardays.app.backup

import eu.cleardays.app.core.ContactState
import eu.cleardays.app.core.EventType
import eu.cleardays.app.core.event
import org.junit.Assert.assertEquals
import org.junit.Test

class ImportTest {
    private val trip = event(EventType.COUNTDOWN, "2027-02-14", "Urlaub", id = 7)
    private val mum = event(EventType.BIRTHDAY, "1967-02-13", "Mama", id = 8)

    @Test
    fun addingSkipsWhatIsThere() {
        val plan = planImport(listOf(trip), listOf(trip.copy(id = 0, note = "alt"), mum.copy(id = 0)), ImportMode.ADD, contactsOn = false)
        assertEquals(EventChange(listOf(mum.copy(id = 0)), emptySet()), plan)
    }

    @Test
    fun replacingKeepsTheIdsOfWhatStays() {
        val incoming = listOf(trip.copy(id = 0, note = "neu"))
        val plan = planImport(listOf(trip, mum), incoming, ImportMode.REPLACE, contactsOn = false)
        assertEquals(EventChange(listOf(trip.copy(note = "neu")), setOf(8L)), plan)
    }

    @Test
    fun twoAlikeInTheFileStayTwo() {
        val twice = listOf(trip.copy(id = 0), trip.copy(id = 0))
        assertEquals(1, planImport(listOf(trip), twice, ImportMode.ADD, contactsOn = false).write.size)
        assertEquals(listOf(7L, 0L), planImport(listOf(trip), twice, ImportMode.REPLACE, contactsOn = false).write.map { it.id })
    }

    @Test
    fun aRenamedContactIsStillTheSame() {
        val linked = event(EventType.BIRTHDAY, "1967-02-13", "Mama", id = 8, contact = ContactState.FOLLOWING)
        val renamed = linked.copy(id = 0, name = "Mutti")
        assertEquals(EventChange(emptyList(), emptySet()), planImport(listOf(linked), listOf(renamed), ImportMode.ADD, contactsOn = true))
    }

    @Test
    fun birthdaysFollowTheirContactsOnlyWhereThatIsOn() {
        fun state(before: ContactState, on: Boolean) = planImport(
            emptyList(), listOf(event(EventType.BIRTHDAY, "1967-02-13", contact = before)), ImportMode.ADD, on,
        ).write.single().contact?.state
        assertEquals(ContactState.OFF, state(ContactState.FOLLOWING, on = false))
        assertEquals(ContactState.FOLLOWING, state(ContactState.OFF, on = true))
        assertEquals(ContactState.HIDDEN, state(ContactState.HIDDEN, on = false))
        assertEquals(ContactState.LOST, state(ContactState.LOST, on = true))
    }

    @Test
    fun anOwnBirthdayStaysWithoutItsContact() {
        val own = event(EventType.BIRTHDAY, "1967-02-13", contact = ContactState.FOLLOWING, id = 0)
            .run { copy(contact = contact!!.copy(own = true)) }
        assertEquals(listOf(own.copy(contact = null)), planImport(emptyList(), listOf(own), ImportMode.REPLACE, contactsOn = false).write)
        assertEquals(listOf(own), planImport(emptyList(), listOf(own), ImportMode.REPLACE, contactsOn = true).write)
    }
}
