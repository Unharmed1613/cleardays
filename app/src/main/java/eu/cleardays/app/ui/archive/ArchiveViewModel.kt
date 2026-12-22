package eu.cleardays.app.ui.archive

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.cleardays.app.core.Event
import eu.cleardays.app.core.archive
import eu.cleardays.app.data.EventRepository
import eu.cleardays.app.data.Today
import java.time.LocalDate
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class ArchiveState(val events: List<Event>, val today: LocalDate)

class ArchiveViewModel(repository: EventRepository, today: Today) : ViewModel() {
    /** Null until the events are read. */
    val state: StateFlow<ArchiveState?> =
        combine(repository.events, today.day) { events, day -> ArchiveState(archive(events, day), day) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
