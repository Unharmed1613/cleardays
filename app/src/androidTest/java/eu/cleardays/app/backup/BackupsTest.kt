package eu.cleardays.app.backup

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleardays.app.core.ContactLink
import eu.cleardays.app.core.ContactState
import eu.cleardays.app.core.EventDate
import eu.cleardays.app.core.EventType
import eu.cleardays.app.ui.Fixture
import eu.cleardays.app.ui.row
import java.io.File
import java.time.LocalTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackupsTest {
    private val fixture = Fixture()

    @After
    fun tearDown() = fixture.close()

    @Test
    fun anotherPhoneGetsEverything() = runBlocking {
        fixture.addExamples()
        val file = fixture.run {
            settings.setReminderTime(LocalTime.of(18, 30))
            settings.setBirthdayReminders(false)
            backups.write()
        }
        val other = Fixture()
        try {
            other.add(EventType.COUNTDOWN, "Weg damit", EventDate(1, 1, 2027))
            other.backups.import(other.backups.read(file), ImportMode.REPLACE)
            assertEquals(fixture.repository.all().map { it.copy(id = 0) }, other.repository.all().map { it.copy(id = 0) })
            assertEquals(LocalTime.of(18, 30), other.settings.reminderTime.first())
            assertFalse(other.settings.birthdayReminders.first())
            // The reminders already follow the new time.
            assertEquals(other.at("2026-12-22T18:30").toInstant(), other.alarm)
        } finally {
            other.close()
        }
    }

    @Test
    fun addingLeavesWhatIsThereAndTheSettings() = runBlocking {
        fixture.addExamples()
        val file = fixture.backups.write()
        val before = fixture.repository.all()
        fixture.repository.delete(before.first().id)
        val new = fixture.add(EventType.COUNTDOWN, "Neu", EventDate(1, 1, 2027))
        fixture.settings.setReminderTime(LocalTime.of(7, 0))
        fixture.backups.import(fixture.backups.read(file), ImportMode.ADD)
        assertEquals((before.map { it.name } + new.name).toSet(), fixture.repository.all().map { it.name }.toSet())
        assertEquals(before.size + 1, fixture.repository.all().size)
        assertEquals(LocalTime.of(7, 0), fixture.settings.reminderTime.first())
    }

    @Test
    fun birthdaysFromContactsStayHiddenWhereContactsAreOff() = runBlocking {
        val key = """{"id":5,"key":"k","state":"FOLLOWING"}"""
        fixture.add(EventType.BIRTHDAY, "Mama", EventDate(13, 2, 1967)) {
            copy(contact = ContactLink(5, key, ContactState.FOLLOWING))
        }
        val file = fixture.backups.write()
        fixture.backups.import(fixture.backups.read(file), ImportMode.REPLACE)
        assertEquals(ContactState.OFF, fixture.repository.all().single().contact?.state)
        assertEquals(key, fixture.repository.all().single().contact?.key)
    }

    @Test
    fun birthdaysFindTheirContactsOnTheNewPhone() = runBlocking {
        fixture.phone.rows = listOf(row("Mama", "1967-02-13", id = 5), row("Opa", "1930-05-01", id = 6))
        fixture.contacts.setOn(true)
        val file = fixture.backups.write()
        val other = Fixture()
        try {
            // There, Mama has another key, and Opa is missing.
            other.phone.rows = listOf(row("Mama", "1967-02-13", id = 40))
            other.contacts.setOn(true)
            other.backups.import(other.backups.read(file), ImportMode.REPLACE)
            val links = other.repository.all().associate { it.name to it.contact }
            assertEquals(ContactLink(40, "key40"), links["Mama"])
            assertEquals(ContactState.LOST, links["Opa"]?.state)
            assertEquals(2, links.size)
            assertEquals(2, other.repository.all().size)
        } finally {
            other.close()
        }
    }

    @Test
    fun aThousandDeletedAtOnce() = runBlocking {
        val empty = fixture.backups.write()
        val one = fixture.add(EventType.COUNTDOWN, "X", EventDate(1, 1, 2027))
        fixture.repository.update { List(1_200) { one.copy(id = 0) } }
        fixture.backups.import(fixture.backups.read(empty), ImportMode.REPLACE)
        assertEquals(0, fixture.repository.all().size)
    }

    @Test
    fun theSecretIsUnreadableOutsideAndDamageIsNoCrash() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(context.noBackupFilesDir, "cloud")
        val before = if (file.exists()) file.readBytes() else null
        try {
            SecretFile(context).write("token-123")
            assertEquals("token-123", SecretFile(context).read())
            assertFalse("token" in file.readBytes().decodeToString())
            file.writeBytes(byteArrayOf(1, 2, 3))
            assertNull(SecretFile(context).read())
            file.delete()
            assertNull(SecretFile(context).read())
        } finally {
            if (before != null) file.writeBytes(before) else file.delete()
        }
    }
}
