package eu.cleardays.app.data

import eu.cleardays.app.core.Event
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** The only way to the stored events. [onChanged] is called after every change. */
class EventRepository(db: EventsDb, private val onChanged: suspend () -> Unit) {
    private val dao = db.events()

    val events: Flow<List<Event>> = dao.all().map { rows -> rows.map { it.toEvent() } }

    fun event(id: Long): Flow<Event?> = dao.one(id).map { it?.toEvent() }.distinctUntilChanged()

    /** Id 0 inserts; a known or deleted id is written as it is. Returns the id. */
    suspend fun save(event: Event): Long = change { dao.put(event.toEntity()) }

    /** Leaves the rest of the event as it is, whatever has happened to it meanwhile. */
    suspend fun setPinned(id: Long, pinned: Boolean): Unit = change { dao.setPinned(id, pinned) }

    suspend fun delete(id: Long): Unit = change { dao.delete(id) }

    /** Once begun, a change is finished and reported even when the screen that asked for it has gone. */
    private suspend fun <T> change(block: suspend () -> T): T = withContext(NonCancellable) {
        block().also { onChanged() }
    }
}
