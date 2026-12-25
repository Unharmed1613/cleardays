package eu.cleardays.app.data

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleardays.app.core.ContactLink
import eu.cleardays.app.core.CountUnit
import eu.cleardays.app.core.Event
import eu.cleardays.app.core.EventDate
import eu.cleardays.app.core.EventType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val NAME = "migration-test.db"

@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @get:Rule
    val helper = MigrationTestHelper(instrumentation, EventsDb::class.java)

    @After
    fun tearDown() {
        instrumentation.targetContext.deleteDatabase(NAME)
    }

    @Test
    fun eventsOfVersion1Survive() {
        helper.createDatabase(NAME, 1).use {
            it.execSQL(
                "INSERT INTO event (id, type, name, day, month, year, unit, countFirstDay, carryOn, reminders, color, symbol, note) " +
                    "VALUES (7, 'BIRTHDAY', 'Mama', 29, 2, NULL, 'WEEKS', 0, 0, '1,7', 'pink', 'cake', 'Blumen')",
            )
        }
        helper.runMigrationsAndValidate(NAME, 4, true).close()

        assertEquals(listOf(mama), readAsTheApp())
    }

    @Test
    fun eventsOfVersion2Survive() {
        helper.createDatabase(NAME, 2).use {
            it.execSQL(
                "INSERT INTO event (id, type, name, day, month, year, unit, countFirstDay, carryOn, reminders, color, symbol, note, pinned) " +
                    "VALUES (7, 'BIRTHDAY', 'Mama', 29, 2, NULL, 'WEEKS', 0, 0, '1,7', 'pink', 'cake', 'Blumen', 1)",
            )
        }
        helper.runMigrationsAndValidate(NAME, 4, true).close()

        assertEquals(listOf(mama.copy(pinned = true)), readAsTheApp())
    }

    @Test
    fun eventsOfVersion3Survive() {
        helper.createDatabase(NAME, 3).use {
            it.execSQL(
                "INSERT INTO event (id, type, name, day, month, year, unit, countFirstDay, carryOn, reminders, color, symbol, note, pinned, " +
                    "contactId, contactKey, contactState) " +
                    "VALUES (7, 'BIRTHDAY', 'Mama', 29, 2, NULL, 'WEEKS', 0, 0, '1,7', 'pink', 'cake', 'Blumen', 0, 5, 'key5', 'FOLLOWING')",
            )
        }
        helper.runMigrationsAndValidate(NAME, 4, true).close()

        assertEquals(listOf(mama.copy(contact = ContactLink(5, "key5"))), readAsTheApp())
    }

    private val mama = Event(
        id = 7, type = EventType.BIRTHDAY, name = "Mama", date = EventDate(29, 2, null), unit = CountUnit.WEEKS,
        reminders = setOf(1, 7), colorKey = "pink", symbolKey = "cake", note = "Blumen", pinned = false, contact = null,
    )

    private fun readAsTheApp(): List<Event> {
        val db = Room.databaseBuilder(instrumentation.targetContext, EventsDb::class.java, NAME).build()
        return try {
            runBlocking { EventRepository(db, onChanged = {}).events.first() }
        } finally {
            db.close()
        }
    }
}
