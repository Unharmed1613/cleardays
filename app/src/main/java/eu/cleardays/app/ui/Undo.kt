package eu.cleardays.app.ui

import eu.cleardays.app.core.Event
import eu.cleardays.app.data.EventRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class UndoKind { DELETED, CARRIED_ON, HIDDEN, KEPT }

/** One offer at a time; [undo] saves the event as it was before. */
class Undo(private val repository: EventRepository) {
    data class Offer(val kind: UndoKind, val before: Event)

    private val current = MutableStateFlow<Offer?>(null)
    val offer: StateFlow<Offer?> = current.asStateFlow()

    fun offer(kind: UndoKind, before: Event) {
        current.value = Offer(kind, before)
    }

    suspend fun undo() {
        current.value?.let { repository.save(it.before) }
        dismiss()
    }

    fun dismiss() {
        current.value = null
    }
}
