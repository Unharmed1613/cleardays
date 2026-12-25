package eu.cleardays.app.contacts

import androidx.test.ext.junit.runners.AndroidJUnit4
import eu.cleardays.app.core.ContactBirthday
import eu.cleardays.app.core.EventDate
import eu.cleardays.app.ui.row
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ContactRowsTest {
    private val mama = ContactBirthday(5, "key5", "Mama", EventDate(13, 2, 1967))

    @Test
    fun oneBirthdayPerContactAndTheYearWins() {
        val rows = listOf(row("Mama", "--02-13", rowId = 1), row("Mama", "1967-02-13", rowId = 2))
        assertEquals(ReadBirthdays(listOf(mama), 0), birthdaysOf(rows))
        val twoYears = listOf(row("Mama", "1968-02-13", rowId = 9), row("Mama", "1967-02-13", rowId = 2))
        assertEquals(ReadBirthdays(listOf(mama), 0), birthdaysOf(twoYears))
    }

    @Test
    fun unreadableContactsAreCounted() {
        val rows = listOf(
            row("Punkt", "13.2.1967", 1), row(" ", "1967-02-13", 2), row(null, "1967-02-13", 3), row("Leer", null, 4),
            row("Mama", "13.2.1967", rowId = 8), row("Mama", "1967-02-13", rowId = 9),
        )
        assertEquals(ReadBirthdays(listOf(mama), 4), birthdaysOf(rows))
    }

    @Test
    fun namesAreCleaned() {
        val names = birthdaysOf(listOf(row(" Mama\n Muster ", "1967-02-13", 1), row("x".repeat(300), "1967-02-13", 2)))
            .birthdays.map { it.name }
        assertEquals(listOf("Mama Muster", "x".repeat(200)), names)
    }
}
