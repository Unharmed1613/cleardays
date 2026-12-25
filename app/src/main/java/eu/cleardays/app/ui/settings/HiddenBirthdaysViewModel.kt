package eu.cleardays.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.cleardays.app.contacts.ContactSync
import eu.cleardays.app.core.ContactState
import eu.cleardays.app.core.Event
import eu.cleardays.app.data.EventRepository
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class HiddenBirthdaysViewModel(
    private val repository: EventRepository,
    private val contacts: ContactSync,
) : ViewModel() {
    /** Null until the events are read. */
    val hidden: StateFlow<List<Event>?> =
        repository.hidden.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun show(id: Long) {
        viewModelScope.launch {
            // Showing the last one closes the screen, and with it this scope.
            withContext(NonCancellable) {
                repository.setContactState(id, ContactState.FOLLOWING)
                // Its contact may be gone by now.
                contacts.refresh()
            }
        }
    }
}
