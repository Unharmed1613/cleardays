package eu.cleardays.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.cleardays.app.contacts.ContactSync
import eu.cleardays.app.data.EventRepository
import eu.cleardays.app.data.Settings
import eu.cleardays.app.reminders.Reminders
import java.time.LocalTime
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SettingsState(
    val reminderTime: LocalTime,
    val birthdayReminders: Boolean,
    val contactBirthdays: Boolean,
    /** How many birthdays from contacts are hidden. */
    val hidden: Int,
    /** How many contacts have a birthday that cannot be read. */
    val unreadable: Int,
)

class SettingsViewModel(
    private val settings: Settings,
    private val reminders: Reminders,
    private val contacts: ContactSync,
    repository: EventRepository,
) : ViewModel() {
    /** Null until the settings are read. */
    val state: StateFlow<SettingsState?> =
        combine(
            settings.reminderTime,
            settings.birthdayReminders,
            settings.contactBirthdays,
            repository.hidden.map { it.size },
            contacts.unreadable,
            ::SettingsState,
        ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setReminderTime(time: LocalTime) = change { settings.setReminderTime(time) }

    fun setBirthdayReminders(on: Boolean) = change { settings.setBirthdayReminders(on) }

    fun setContactBirthdays(on: Boolean) {
        viewModelScope.launch { contacts.setOn(on) }
    }

    /** Once begun, it also plans the reminders, even when the screen has gone. */
    private fun change(write: suspend () -> Unit) {
        viewModelScope.launch {
            withContext(NonCancellable) {
                write()
                reminders.refresh()
            }
        }
    }
}
