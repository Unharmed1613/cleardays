package eu.cleardays.app.contacts

import androidx.test.ext.junit.runners.AndroidJUnit4
import eu.cleardays.app.core.ContactLink
import eu.cleardays.app.core.ContactState
import eu.cleardays.app.core.Event
import eu.cleardays.app.core.EventDate
import eu.cleardays.app.core.EventType
import eu.cleardays.app.ui.Fixture
import eu.cleardays.app.ui.row
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** It is noon on 22 December 2026, and reminders come at 9. */
@RunWith(AndroidJUnit4::class)
class ContactSyncTest {
    private val fixture = Fixture()
    private val phone = fixture.phone

    @After
    fun tearDown() = fixture.close()

    private suspend fun stored(): List<Event> = fixture.repository.events.first()

    private suspend fun switchOnWithNote(): Event {
        phone.rows = listOf(row("Mama", "1967-02-13"))
        fixture.contacts.setOn(true)
        fixture.repository.save(stored().single().copy(note = "Blumen", pinned = true))
        return stored().single()
    }

    @Test
    fun switchingOnBringsThem() = runBlocking {
        phone.rows = listOf(row("Mama", "1967-02-13"), row("Zoe", "--02-29", 6))
        fixture.contacts.refresh()
        assertEquals(emptyList<Event>(), stored())

        fixture.contacts.setOn(true)

        assertEquals(listOf("Mama", "Zoe"), stored().map { it.name })
        assertEquals(listOf(EventDate(13, 2, 1967), EventDate(29, 2, null)), stored().map { it.date })
        with(stored().first()) {
            assertEquals(Triple("pink", "cake", setOf(0)), Triple(colorKey, symbolKey, reminders))
            assertEquals(ContactLink(5, "key5"), contact)
        }
        assertTrue(fixture.watching)
        assertTrue(fixture.settings.contactBirthdays.first())
    }

    @Test
    fun switchingOffTakesThemAndOnBringsThemBack() = runBlocking {
        val event = switchOnWithNote()

        fixture.contacts.setOn(false)
        assertEquals(emptyList<Event>(), stored())
        assertFalse(fixture.watching)
        fixture.contacts.refresh()
        assertEquals(emptyList<Event>(), stored())

        fixture.contacts.setOn(true)
        assertEquals(listOf(event), stored())
    }

    @Test
    fun aBirthdayEnteredByHandStaysWhenSwitchedOff() = runBlocking {
        val own = fixture.add(EventType.BIRTHDAY, "Mama", EventDate(13, 2, 1967)) { copy(note = "Blumen") }
        phone.rows = listOf(row("Mama", "1967-02-13"))

        fixture.contacts.setOn(true)
        assertEquals(listOf(own.copy(contact = ContactLink(5, "key5", own = true))), stored())

        fixture.contacts.setOn(false)
        assertEquals(listOf(own), stored())
    }

    @Test
    fun aFailureWhileLookingUpChangesNothing() = runBlocking {
        val event = switchOnWithNote()
        phone.rows = listOf(row("Mutti", "1967-02-13", 7))
        phone.lookupFailure = IllegalStateException("no answer")

        fixture.contacts.refresh()

        assertEquals(listOf(event), stored())
    }

    @Test
    fun aFailureChangesNothing() = runBlocking {
        val event = switchOnWithNote()
        phone.failure = IllegalStateException("no answer")

        fixture.contacts.refresh()

        assertEquals(listOf(event), stored())
    }

    @Test
    fun withoutThePermissionNothingChanges() = runBlocking {
        val event = switchOnWithNote()
        phone.allowed = false
        phone.rows = emptyList()

        fixture.contacts.refresh()

        assertEquals(listOf(event), stored())
        assertFalse(fixture.contacts.isFollowing())
    }

    @Test
    fun noContactsAtAll() = runBlocking {
        val event = switchOnWithNote()
        val rows = phone.rows
        phone.rows = emptyList()
        fixture.contacts.refresh()
        assertEquals(listOf(event.copy(contact = ContactLink(5, "key5", ContactState.LOST))), stored())

        phone.rows = rows
        fixture.contacts.refresh()
        assertEquals(listOf(event), stored())
    }

    @Test
    fun theKeyIsLookedUpOnlyForThoseWithoutAMatch() = runBlocking {
        phone.rows = listOf(row("Mama", "1967-02-13"), row("Zoe", "--02-29", 6))
        fixture.contacts.setOn(true)
        val before = stored()
        fixture.contacts.refresh()
        assertEquals(emptyList<String>(), phone.lookedUp)

        phone.moved["key6"] = 7
        phone.rows = listOf(row("Mama", "1967-02-13"), row("Zoë", "--02-29", 7))
        fixture.contacts.refresh()

        assertEquals(listOf("key6"), phone.lookedUp)
        assertEquals(listOf(before[0], before[1].copy(name = "Zoë", contact = ContactLink(7, "key7"))), stored())
    }

    @Test
    fun unreadableOnesAreCounted() = runBlocking {
        phone.rows = listOf(row("Mama", "13.2.1967"))
        fixture.contacts.setOn(true)
        assertEquals(1, fixture.contacts.unreadable.value)
        fixture.contacts.setOn(false)
        assertEquals(0, fixture.contacts.unreadable.value)
    }

    @Test
    fun manyAtOnce() = runBlocking {
        phone.rows = List(500) { row("Name $it", if (it == 0) "1990-12-22" else "1990-05-01", it + 1L) }
        val before = fixture.widgetRefreshes

        fixture.contacts.setOn(true)

        assertEquals(500, stored().size)
        assertEquals(1, fixture.widgetRefreshes - before)
        assertEquals(0, fixture.notified.size)
        assertTrue(fixture.alarm!! > fixture.now.toInstant())
    }
}
