package eu.cleardays.app.data

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import eu.cleardays.app.core.ReminderState
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** A settings file that cannot be read starts over; without this the app would crash at every start. */
val replaceDamagedSettings = ReplaceFileCorruptionHandler { emptyPreferences() }

/** [installedAt] tells this installation from an earlier one whose settings Android has restored. */
class Settings(private val store: DataStore<Preferences>, private val installedAt: Long = 0) {
    val reminderTime: Flow<LocalTime> = read { it[REMINDER_TIME]?.let(LocalTime::parse) ?: LocalTime.of(9, 0) }
    val birthdayReminders: Flow<Boolean> = read { it[BIRTHDAY_REMINDERS] ?: true }

    /** Whether birthdays come from the phone's contacts. */
    val contactBirthdays: Flow<Boolean> = read { it[CONTACT_BIRTHDAYS] ?: false }

    /** Whether Android may put the events into its backup at Google. */
    val googleBackup: Flow<Boolean> = read { it[GOOGLE_BACKUP] ?: false }

    /** Only for this installation: a permission is not restored along with the settings. */
    val welcomeDone: Flow<Boolean> = read { it[WELCOME_DONE_FOR] == installedAt }

    /** What the reminders remember from one alarm to the next; not a setting that anyone sees. */
    val reminderState: Flow<ReminderState> = read {
        ReminderState(
            plannedAt = it[PLANNED_AT]?.let(LocalDateTime::parse),
            plannedIds = it[PLANNED_IDS].toIds(),
            shownOn = it[SHOWN_ON]?.let(LocalDate::parse),
            shownIds = it[SHOWN_IDS].toIds(),
        )
    }

    suspend fun setReminderTime(time: LocalTime) = write { it[REMINDER_TIME] = time.toString() }

    suspend fun setBirthdayReminders(on: Boolean) = write { it[BIRTHDAY_REMINDERS] = on }

    suspend fun setContactBirthdays(on: Boolean) = write { it[CONTACT_BIRTHDAYS] = on }

    suspend fun setGoogleBackup(on: Boolean) = write { it[GOOGLE_BACKUP] = on }

    suspend fun setWelcomeDone() = write { it[WELCOME_DONE_FOR] = installedAt }

    suspend fun setReminderState(state: ReminderState) = write {
        it.put(PLANNED_AT, state.plannedAt?.toString())
        it.put(SHOWN_ON, state.shownOn?.toString())
        it[PLANNED_IDS] = state.plannedIds.toTexts()
        it[SHOWN_IDS] = state.shownIds.toTexts()
    }

    /** Which event each widget shows, by Android's widget id. */
    val widgetEvents: Flow<Map<Int, Long>> = read { it.widgetEvents() }

    suspend fun setWidgetEvent(widgetId: Int, eventId: Long) = changeWidgets { it + (widgetId to eventId) }

    suspend fun removeWidgets(widgetIds: Set<Int>) = changeWidgets { it - widgetIds }

    /** After a restore: the widget [from]`[i]` is now [to]`[i]`. */
    suspend fun renumberWidgets(from: IntArray, to: IntArray) = changeWidgets { old ->
        // Old and new ids may overlap, so all are taken away before any is put back.
        val moved = from.zip(to).mapNotNull { (before, after) -> old[before]?.let { after to it } }
        old - from.toSet() + moved
    }

    private suspend fun changeWidgets(change: (Map<Int, Long>) -> Map<Int, Long>) = write {
        it[WIDGET_EVENTS] = change(it.widgetEvents()).map { (widget, event) -> "$widget:$event" }.toSet()
    }

    private fun Preferences.widgetEvents(): Map<Int, Long> = this[WIDGET_EVENTS].orEmpty().associate {
        val (widget, event) = it.split(":")
        widget.toInt() to event.toLong()
    }

    private fun <T> read(value: (Preferences) -> T): Flow<T> = store.data.map(value).distinctUntilChanged()

    private suspend fun write(change: (MutablePreferences) -> Unit) {
        store.edit { change(it) }
    }

    private fun MutablePreferences.put(key: Preferences.Key<String>, value: String?) {
        if (value == null) remove(key) else this[key] = value
    }

    private fun Set<String>?.toIds(): Set<Long> = orEmpty().map { it.toLong() }.toSet()

    private fun Set<Long>.toTexts(): Set<String> = map { it.toString() }.toSet()

    private companion object {
        val REMINDER_TIME = stringPreferencesKey("reminder_time")
        val BIRTHDAY_REMINDERS = booleanPreferencesKey("birthday_reminders")
        val CONTACT_BIRTHDAYS = booleanPreferencesKey("contact_birthdays")
        val GOOGLE_BACKUP = booleanPreferencesKey("google_backup")
        val WELCOME_DONE_FOR = longPreferencesKey("welcome_done_for")
        val PLANNED_AT = stringPreferencesKey("planned_at")
        val PLANNED_IDS = stringSetPreferencesKey("planned_ids")
        val SHOWN_ON = stringPreferencesKey("shown_on")
        val SHOWN_IDS = stringSetPreferencesKey("shown_ids")
        val WIDGET_EVENTS = stringSetPreferencesKey("widget_events")
    }
}
