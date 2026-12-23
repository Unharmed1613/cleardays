package eu.cleardays.app.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleardays.app.core.CountUnit
import eu.cleardays.app.core.Event
import eu.cleardays.app.core.EventDate
import eu.cleardays.app.core.EventType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EventRepositoryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val db = Room.inMemoryDatabaseBuilder(context, EventsDb::class.java).build()
    private var changes = 0
    private val repository = EventRepository(db, onChanged = { changes++ })

    @After
    fun tearDown() = db.close()

    private val birthday = Event(
        type = EventType.BIRTHDAY,
        name = "Mama",
        date = EventDate(29, 2, null),
        unit = CountUnit.YEARS,
        reminders = emptySet(),
        colorKey = "pink",
        symbolKey = "cake",
    )

    @Test
    fun everyFieldSurvives() = runBlocking {
        val events = listOf(
            birthday,
            Event(
                type = EventType.COUNTDOWN, name = "Heiligabend", date = EventDate(24, 12, 2026),
                unit = CountUnit.WEEKS, carryOn = true, reminders = setOf(0, 3, 14),
                colorKey = "blue", symbolKey = "flag", note = "Baum\nkaufen",
            ),
            Event(
                type = EventType.DAYS_SINCE, name = "Nichtraucher", date = EventDate(1, 3, 2026),
                unit = CountUnit.MONTHS, countFirstDay = true, reminders = emptySet(),
                colorKey = "teal", symbolKey = "smoke_free",
            ),
            Event(
                type = EventType.ANNIVERSARY, name = "Hochzeitstag", date = EventDate(22, 12, 2018),
                reminders = setOf(7), colorKey = "red", symbolKey = "favorite", pinned = true,
            ),
        )

        val stored = events.map { it.copy(id = repository.save(it)) }

        assertEquals(stored, repository.events.first())
        assertEquals(4, stored.map { it.id }.toSet().size)
        assertEquals(stored[1], repository.event(stored[1].id).first())
    }

    @Test
    fun savingAKnownEventReplacesIt() = runBlocking {
        val id = repository.save(birthday)

        assertEquals(id, repository.save(birthday.copy(id = id, name = "Mutti")))

        assertEquals(listOf(birthday.copy(id = id, name = "Mutti")), repository.events.first())
    }

    @Test
    fun savingADeletedEventBringsItBack() = runBlocking {
        val event = birthday.copy(id = repository.save(birthday))
        repository.delete(event.id)
        assertNull(repository.event(event.id).first())

        repository.save(event)

        assertEquals(listOf(event), repository.events.first())
    }

    @Test
    fun everyChangeIsReportedOnce() = runBlocking {
        val id = repository.save(birthday)
        assertEquals(1, changes)
        repository.delete(id)
        assertEquals(2, changes)
    }

    @Test
    fun pinningChangesNothingElse() = runBlocking {
        val event = birthday.copy(id = repository.save(birthday))
        val other = birthday.copy(id = repository.save(birthday))
        changes = 0

        repository.setPinned(event.id, true)
        assertEquals(listOf(event.copy(pinned = true), other), repository.events.first())
        assertEquals(1, changes)

        repository.setPinned(event.id, false)
        assertEquals(listOf(event, other), repository.events.first())
        assertEquals(2, changes)
    }

    @Test
    fun unknownKeysStayAsTheyAre() = runBlocking {
        val id = repository.save(birthday.copy(colorKey = "gold", symbolKey = "rocket"))

        val stored = repository.event(id).first()!!

        assertEquals("gold" to "rocket", stored.colorKey to stored.symbolKey)
    }
}
