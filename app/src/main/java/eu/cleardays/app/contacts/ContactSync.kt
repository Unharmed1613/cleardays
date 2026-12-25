package eu.cleardays.app.contacts

import eu.cleardays.app.core.ContactBirthday
import eu.cleardays.app.core.ContactLink
import eu.cleardays.app.core.Event
import eu.cleardays.app.core.EventType
import eu.cleardays.app.core.followContacts
import eu.cleardays.app.core.switchedOff
import eu.cleardays.app.data.EventRepository
import eu.cleardays.app.data.Settings
import eu.cleardays.app.ui.defaultLook
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Keeps the birthdays from the phone's contacts as they are there. [watch] is told whether to wait for changes. */
class ContactSync(
    private val repository: EventRepository,
    private val settings: Settings,
    private val source: ContactSource,
    private val watch: (Boolean) -> Unit,
) {
    // The app, an alarm and the job can all ask at once; two at a time would add everyone twice.
    private val mutex = Mutex()
    private val skipped = MutableStateFlow(0)

    /** How many contacts have a birthday that cannot be read, or no name. */
    val unreadable: StateFlow<Int> = skipped.asStateFlow()

    /** Switched on and allowed to. */
    suspend fun isFollowing(): Boolean = settings.contactBirthdays.first() && source.allowed

    /** Without the permission, or when the contacts do not answer, everything stays as it is. */
    suspend fun refresh(): Unit = mutex.withLock { follow() }

    /** Once begun, it is finished even when the screen that asked for it has gone. */
    suspend fun setOn(on: Boolean): Unit = withContext(NonCancellable + Dispatchers.Default) {
        mutex.withLock {
            settings.setContactBirthdays(on)
            watch(isFollowing())
            if (on) {
                follow()
            } else {
                repository.update(::switchedOff)
                skipped.value = 0
            }
        }
    }

    private suspend fun follow() {
        if (!isFollowing()) return
        val read: ReadBirthdays
        val moved: Map<Long, Long>
        try {
            read = birthdaysOf(source.rows())
            moved = findMoved(read.birthdays)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Nobody has to know: the next look at the contacts makes up for it.
            return
        }
        repository.update { followContacts(it, read.birthdays, moved, ::newEvent) }
        skipped.value = read.unreadable
    }

    /** Android finds a contact by its old key, too; asked only where the key no longer fits. */
    private suspend fun findMoved(birthdays: List<ContactBirthday>): Map<Long, Long> {
        val keys = birthdays.map { it.key }.toSet()
        return buildMap {
            for (event in repository.all()) {
                val link = event.contact?.takeIf { it.key !in keys } ?: continue
                source.find(link)?.let { put(event.id, it) }
            }
        }
    }

    private fun newEvent(birthday: ContactBirthday): Event {
        val (color, symbol) = defaultLook(EventType.BIRTHDAY)
        return Event(
            type = EventType.BIRTHDAY,
            name = birthday.name,
            date = birthday.date,
            colorKey = color.key,
            symbolKey = symbol.key,
            contact = ContactLink(birthday.contactId, birthday.key),
        )
    }
}
