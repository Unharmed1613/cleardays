package eu.cleardays.app.backup

import android.app.backup.BackupAgent
import eu.cleardays.app.core.ContactState
import eu.cleardays.app.core.CountUnit
import eu.cleardays.app.core.Event
import eu.cleardays.app.core.EventType
import eu.cleardays.app.core.event
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.LocalTime
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupFileTest {
    private val created = Instant.parse("2026-12-24T22:00:00Z")

    private fun content(vararg events: Event) = BackupContent(events.toList(), LocalTime.of(18, 30), birthdayReminders = false)

    private fun zip(text: String, name: String = "cleardays.json") = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use {
            it.putNextEntry(ZipEntry(name))
            it.write(text.toByteArray())
        }
    }.toByteArray()

    private fun json(event: String, version: Int = 1, app: String = "cleardays") = zip(
        """{"app":"$app","version":$version,"settings":{"reminderTime":"09:00","birthdayReminders":true},"events":[$event]}""",
    )

    private fun event(type: String = "COUNTDOWN", day: Int = 24, year: String = ""","year":2026""", reminders: String = "0") =
        """{"type":"$type","name":"X","day":$day,"month":12$year,"unit":"DAYS","countFirstDay":false,"carryOn":false,
            "reminders":[$reminders],"color":"blue","symbol":"star","note":"","pinned":false}"""

    private fun problem(file: ByteArray): FileProblem? = try {
        readBackup(file)
        null
    } catch (e: BackupFileException) {
        e.problem
    }

    @Test
    fun everyFieldComesBack() {
        val all = content(
            event(EventType.COUNTDOWN, "2027-02-14", "Urlaub „Süd“ 🏖", unit = CountUnit.WEEKS, carryOn = true, reminders = setOf(0, 14), pinned = true),
            event(EventType.DAYS_SINCE, "2026-03-01").copy(countFirstDay = true, note = "Zeile 1\nZeile 2", reminders = emptySet()),
            event(EventType.BIRTHDAY, "--02-29", contact = ContactState.HIDDEN).copy(colorKey = "pink", symbolKey = "cake"),
            event(EventType.BIRTHDAY, "1967-02-13", contact = ContactState.FOLLOWING).run { copy(contact = contact!!.copy(own = true)) },
            event(EventType.ANNIVERSARY, "2018-12-22"),
        )
        // Ids stay behind.
        assertEquals(all.copy(events = all.events.map { it.copy(id = 0) }), readBackup(writeBackup(all, created)))
    }

    @Test
    fun noEventsAreABackupToo() = assertEquals(content(), readBackup(writeBackup(content(), created)))

    @Test
    fun otherFilesAreRefused() {
        assertEquals(FileProblem.NOT_A_BACKUP, problem(ByteArray(0)))
        assertEquals(FileProblem.NOT_A_BACKUP, problem("no zip".toByteArray()))
        assertEquals(FileProblem.NOT_A_BACKUP, problem(zip("{}", name = "other.json")))
        assertEquals(FileProblem.NOT_A_BACKUP, problem(zip("[1]")))
        assertEquals(FileProblem.NOT_A_BACKUP, problem(json("", app = "clearhabits")))
        val whole = writeBackup(content(event(EventType.COUNTDOWN, "2027-02-14")), created)
        assertEquals(FileProblem.NOT_A_BACKUP, problem(whole.copyOf(whole.size / 3)))
    }

    @Test
    fun aNewerFormatIsNamed() = assertEquals(FileProblem.TOO_NEW, problem(json("", version = 2)))

    @Test
    fun whatTheAppCouldNotShowIsRefused() {
        assertNull(problem(json(event())))
        for (bad in listOf(event(type = "PARTY"), event(day = 32), event(year = ""), event(reminders = "5"))) {
            assertEquals(bad, FileProblem.NOT_A_BACKUP, problem(json(bad)))
        }
        assertNull(problem(json(event(type = "BIRTHDAY", year = ""))))
    }

    @Test
    fun aFileThatUnpacksToTooMuchIsRefused() =
        assertEquals(FileProblem.NOT_A_BACKUP, problem(zip(" ".repeat(MAX_BACKUP_BYTES + 1))))

    @Test
    fun googleGetsOnlyWhatIsSwitchedOn() {
        val toNewPhone = BackupAgent.FLAG_DEVICE_TO_DEVICE_TRANSFER
        assertFalse(mayBackUp(switchedOn = false, apiLevel = 36, transportFlags = 0))
        assertTrue(mayBackUp(switchedOn = true, apiLevel = 26, transportFlags = 0))
        assertTrue(mayBackUp(switchedOn = false, apiLevel = 36, transportFlags = toNewPhone))
        assertFalse(mayBackUp(switchedOn = false, apiLevel = 27, transportFlags = toNewPhone))
    }
}
