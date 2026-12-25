package eu.cleardays.app.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.cleardays.app.core.ContactState
import eu.cleardays.app.core.Event
import eu.cleardays.app.core.settledOn
import eu.cleardays.app.data.EventRepository
import eu.cleardays.app.data.Today
import eu.cleardays.app.ui.Undo
import eu.cleardays.app.ui.UndoKind
import java.time.LocalDate
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface DetailState {
    data object Loading : DetailState

    /** Deleted or hidden, here or elsewhere. */
    data object Gone : DetailState

    data class Shown(val event: Event, val today: LocalDate) : DetailState
}

class DetailViewModel(
    private val repository: EventRepository,
    private val today: Today,
    private val undo: Undo,
    private val id: Long,
) : ViewModel() {
    val state: StateFlow<DetailState> = combine(repository.event(id), today.day) { event, day ->
        if (event == null) DetailState.Gone else DetailState.Shown(event.settledOn(day), day)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DetailState.Loading)

    fun delete() = change(UndoKind.DELETED) { repository.delete(id) }

    /** Turns an archived countdown into days since. */
    fun carryOn() = change(UndoKind.CARRIED_ON) { event ->
        repository.save(event.copy(carryOn = true).settledOn(today.day.value))
    }

    /** For a birthday from the contacts: deleted, it would come back with the next look at them. */
    fun hide() = change(UndoKind.HIDDEN) { repository.setContactState(id, ContactState.HIDDEN) }

    /** Turns a birthday whose contact is gone into one of the user's own. */
    fun keep() = change(UndoKind.KEPT) { event -> repository.save(event.copy(contact = null)) }

    fun setPinned(pinned: Boolean) {
        // Undo would write the event back as it was, and with it the old value.
        if (undo.offer.value?.before?.id == id) undo.dismiss()
        viewModelScope.launch { repository.setPinned(id, pinned) }
    }

    /** Offers to undo with the event exactly as it was stored. */
    private fun change(kind: UndoKind, change: suspend (Event) -> Unit) {
        viewModelScope.launch {
            val before = repository.event(id).first() ?: return@launch
            // First, as deleting closes the screen and with it this scope.
            undo.offer(kind, before)
            change(before)
        }
    }
}
