package eu.cleardays.app.backup

import eu.cleardays.app.data.EventRepository
import eu.cleardays.app.data.Settings
import java.time.ZonedDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** What a backup is made of; tests bring their own. */
interface BackupSource {
    suspend fun isEmpty(): Boolean
    suspend fun write(): ByteArray
}

/** Turns everything in the app into one file and back. After an import, [onImported] looks at the phone's contacts anew. */
class Backups(
    private val repository: EventRepository,
    private val settings: Settings,
    private val now: () -> ZonedDateTime,
    private val onImported: suspend () -> Unit,
) : BackupSource {
    override suspend fun isEmpty(): Boolean = repository.all().isEmpty()

    override suspend fun write(): ByteArray = withContext(Dispatchers.Default) {
        val content = BackupContent(repository.all(), settings.reminderTime.first(), settings.birthdayReminders.first())
        writeBackup(content, now().toInstant())
    }

    /** Throws [BackupFileException]. */
    suspend fun read(file: ByteArray): BackupContent = withContext(Dispatchers.Default) { readBackup(file) }

    /** Adding leaves the settings alone. Once begun, it is finished even when the screen has gone. */
    suspend fun import(content: BackupContent, mode: ImportMode): Unit = withContext(NonCancellable) {
        val contactsOn = settings.contactBirthdays.first()
        if (mode == ImportMode.REPLACE) {
            settings.setReminderTime(content.reminderTime)
            settings.setBirthdayReminders(content.birthdayReminders)
        }
        // Last, as this one also plans the reminders.
        repository.exchange { planImport(it, content.events, mode, contactsOn).run { write to delete } }
        onImported()
    }
}
