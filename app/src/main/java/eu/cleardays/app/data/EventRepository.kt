package eu.cleardays.app.data

import androidx.room.withTransaction
import eu.cleardays.app.core.ContactState
import eu.cleardays.app.core.Event
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** The only way to the stored events. [onChanged] is called after every change. */
class EventRepository(private val db: EventsDb, private val onChanged: suspend () -> Unit) {
    private val dao = db.events()

    /** All but hidden birthdays and those of switched-off contacts. */
    val events: Flow<List<Event>> = dao.visible().map { rows -> rows.map { it.toEvent() } }

    /** Birthdays from contacts that the user does not want to see. */
    val hidden: Flow<List<Event>> = dao.hidden().map { rows -> rows.map { it.toEvent() } }

    /** Hidden birthdays and those of switched-off contacts, too. */
    suspend fun all(): List<Event> = dao.all().map { it.toEvent() }

    /** Null for what [events] leaves out, too. */
    fun event(id: Long): Flow<Event?> = dao.one(id).map { it?.toEvent() }.distinctUntilChanged()

    /** Id 0 inserts; a known or deleted id is written as it is. Returns the id. */
    suspend fun save(event: Event): Long = change { dao.put(event.toEntity()) }

    /** Leaves the rest of the event as it is, whatever has happened to it meanwhile. */
    suspend fun setPinned(id: Long, pinned: Boolean): Unit = change { dao.setPinned(id, pinned) }

    /** Leaves the rest of the event as it is; does nothing to one without a contact. */
    suspend fun setContactState(id: Long, state: ContactState): Unit = change { dao.setContactState(id, state.name) }

    /**
     * Writes what [change] makes of all events, hidden ones too. Nothing can come in between.
     * Reported once, and only if something was written.
     */
    suspend fun update(change: (List<Event>) -> List<Event>): Unit = withContext(NonCancellable) {
        val written = db.withTransaction {
            change(dao.all().map { it.toEvent() }).also { events -> dao.putAll(events.map { it.toEntity() }) }
        }
        if (written.isNotEmpty()) onChanged()
    }

    /**
     * Like [update], for a [plan] that also deletes: it returns what to write and the ids to delete.
     * Always reported, as an import may have changed the settings, too.
     */
    suspend fun exchange(plan: (List<Event>) -> Pair<List<Event>, Set<Long>>): Unit = change {
        db.withTransaction {
            val (write, delete) = plan(all())
            // SQLite takes only so many ids at a time.
            for (some in delete.chunked(500)) dao.deleteAll(some.toSet())
            dao.putAll(write.map { it.toEntity() })
        }
    }

    suspend fun delete(id: Long): Unit = change { dao.delete(id) }

    /** Once begun, a change is finished and reported even when the screen that asked for it has gone. */
    private suspend fun <T> change(block: suspend () -> T): T = withContext(NonCancellable) {
        block().also { onChanged() }
    }
}
