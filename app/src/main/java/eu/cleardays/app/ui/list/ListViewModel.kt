package eu.cleardays.app.ui.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.cleardays.app.core.Event
import eu.cleardays.app.data.EventRepository
import eu.cleardays.app.data.Today
import java.time.LocalDate
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** Every stored event, archived ones too. The screen sorts them, as the order depends on its language. */
data class ListState(val events: List<Event>, val today: LocalDate)

class ListViewModel(repository: EventRepository, today: Today) : ViewModel() {
    /** Null until the events are read. */
    val state: StateFlow<ListState?> = combine(repository.events, today.day, ::ListState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
