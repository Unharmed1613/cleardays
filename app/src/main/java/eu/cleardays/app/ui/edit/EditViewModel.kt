package eu.cleardays.app.ui.edit

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.cleardays.app.core.ContactLink
import eu.cleardays.app.core.ContactState
import eu.cleardays.app.core.CountUnit
import eu.cleardays.app.core.Event
import eu.cleardays.app.core.EventDate
import eu.cleardays.app.core.EventType
import eu.cleardays.app.core.settledOn
import eu.cleardays.app.data.EventRepository
import eu.cleardays.app.data.Today
import java.time.LocalDate
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** The form for a new event ([id] 0) or a stored one. */
class EditViewModel(
    private val repository: EventRepository,
    today: Today,
    private val saved: SavedStateHandle,
    private val id: Long,
    private val notificationsAllowed: () -> Boolean,
) : ViewModel() {
    val day: StateFlow<LocalDate> = today.day

    var draft by mutableStateOf(EditDraft(id))
        private set
    var loading by mutableStateOf(true)
        private set

    /** Saved, or the event is gone: nothing is left to do here. */
    var finished by mutableStateOf(false)
        private set

    /** Save was tapped while something was missing: from now on the form says what. */
    var showsProblems by mutableStateOf(false)
        private set

    /** The form still has to bring what is missing into view. */
    var pointsOutProblem by mutableStateOf(false)
        private set
    var notificationsOff by mutableStateOf(!notificationsAllowed())
        private set

    private var original = draft
    private var saving = false

    init {
        val kept = saved.draft()
        if (isNew) {
            draft = kept ?: draft
            loading = false
        } else {
            viewModelScope.launch {
                val event = repository.event(id).first()
                if (event == null) {
                    finished = true
                } else {
                    original = draftOf(event, day.value)
                    draft = kept ?: original
                    loading = false
                }
            }
        }
    }

    val isNew: Boolean get() = id == 0L

    val hasChanges: Boolean get() = !loading && !finished && draft != original

    fun edit(change: EditDraft.() -> EditDraft) {
        draft = draft.change()
        saved.keep(draft)
    }

    /** Renews what may have changed outside of the app. */
    fun onResume() {
        notificationsOff = !notificationsAllowed()
    }

    fun onProblemPointedOut() {
        pointsOutProblem = false
    }

    /** Once only, however often it is tapped. */
    fun save() {
        if (saving || loading) return
        val today = day.value
        if (!draft.canSave(today)) {
            showsProblems = true
            pointsOutProblem = true
            return
        }
        saving = true
        // A countdown that has carried on is stored as days since from here on.
        val event = draft.toEvent().settledOn(today)
        viewModelScope.launch {
            if (event.contact == null) repository.save(event) else saveFromContact(event)
            finished = true
        }
    }

    /** The contact may have changed since the form was opened, or the birthday may have been hidden. */
    private suspend fun saveFromContact(event: Event) {
        val stored = repository.event(id).first() ?: return
        repository.save(event.copy(name = stored.name, date = stored.date, contact = stored.contact))
    }
}

// Texts and numbers only: a later version of the app may have to read them.

private const val TYPE = "type"
private const val NAME = "name"
private const val DATE = "date"
private const val UNIT = "unit"
private const val COUNT_FIRST_DAY = "countFirstDay"
private const val CARRY_ON = "carryOn"
private const val REMINDERS = "reminders"
private const val COLOR = "color"
private const val SYMBOL = "symbol"
private const val NOTE = "note"
private const val PINNED = "pinned"
private const val CONTACT_ID = "contactId"
private const val CONTACT_KEY = "contactKey"
private const val CONTACT_STATE = "contactState"
private const val CONTACT_OWN = "contactOwn"
private const val EXPIRED_DATE = "expiredDate"
private const val EVENT_ID = "eventId"

private fun SavedStateHandle.keep(draft: EditDraft) {
    this[EVENT_ID] = draft.id
    this[TYPE] = draft.type.name
    this[NAME] = draft.name
    this[DATE] = draft.date?.toNumbers()
    this[UNIT] = draft.unit.name
    this[COUNT_FIRST_DAY] = draft.countFirstDay
    this[CARRY_ON] = draft.carryOn
    this[REMINDERS] = draft.reminders.toIntArray()
    this[COLOR] = draft.colorKey
    this[SYMBOL] = draft.symbolKey
    this[NOTE] = draft.note
    this[PINNED] = draft.pinned
    this[CONTACT_ID] = draft.contact?.id
    this[CONTACT_KEY] = draft.contact?.key
    this[CONTACT_STATE] = draft.contact?.state?.name
    this[CONTACT_OWN] = draft.contact?.own
    this[EXPIRED_DATE] = draft.expiredDate?.toNumbers()
}

/** What [keep] has stored, or null when nothing has been changed yet. */
private fun SavedStateHandle.draft(): EditDraft? {
    val name = get<String>(NAME) ?: return null
    val start = EditDraft()
    return EditDraft(
        id = get<Long>(EVENT_ID) ?: 0,
        type = EventType.entries.firstOrNull { it.name == get<String>(TYPE) } ?: start.type,
        name = name,
        date = get<IntArray>(DATE)?.toEventDate(),
        unit = CountUnit.entries.firstOrNull { it.name == get<String>(UNIT) } ?: start.unit,
        countFirstDay = get<Boolean>(COUNT_FIRST_DAY) ?: start.countFirstDay,
        carryOn = get<Boolean>(CARRY_ON) ?: start.carryOn,
        reminders = get<IntArray>(REMINDERS)?.toSet() ?: start.reminders,
        colorKey = get<String>(COLOR) ?: start.colorKey,
        symbolKey = get<String>(SYMBOL) ?: start.symbolKey,
        note = get<String>(NOTE) ?: start.note,
        pinned = get<Boolean>(PINNED) ?: start.pinned,
        contact = contact(),
        expiredDate = get<IntArray>(EXPIRED_DATE)?.toEventDate(),
    )
}

private fun SavedStateHandle.contact(): ContactLink? {
    val state = ContactState.entries.firstOrNull { it.name == get<String>(CONTACT_STATE) } ?: return null
    return ContactLink(
        id = get<Long>(CONTACT_ID) ?: return null,
        key = get<String>(CONTACT_KEY) ?: return null,
        state = state,
        own = get<Boolean>(CONTACT_OWN) ?: false,
    )
}

private fun EventDate.toNumbers(): IntArray = listOfNotNull(day, month, year).toIntArray()

private fun IntArray.toEventDate() = EventDate(this[0], this[1], getOrNull(2))
