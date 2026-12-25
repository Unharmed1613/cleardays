package eu.cleardays.app.ui.edit

import eu.cleardays.app.core.ContactLink
import eu.cleardays.app.core.CountUnit
import eu.cleardays.app.core.DateProblem
import eu.cleardays.app.core.Event
import eu.cleardays.app.core.EventDate
import eu.cleardays.app.core.EventType
import eu.cleardays.app.core.isArchived
import eu.cleardays.app.core.settledOn
import eu.cleardays.app.ui.defaultLook
import java.text.BreakIterator
import java.time.LocalDate

const val MAX_NAME_LENGTH = 200

/** What the form holds. Fields the type does not have keep their values while the form is open. */
data class EditDraft(
    val id: Long = 0,
    val type: EventType = EventType.COUNTDOWN,
    val name: String = "",
    val date: EventDate? = null,
    val unit: CountUnit = CountUnit.DAYS,
    val countFirstDay: Boolean = false,
    val carryOn: Boolean = false,
    val reminders: Set<Int> = setOf(0),
    val colorKey: String = defaultLook(type).first.key,
    val symbolKey: String = defaultLook(type).second.key,
    val note: String = "",
    /** Not in the form; only kept. */
    val pinned: Boolean = false,
    /** Not in the form; only kept. Name, date and type then come from the contact. */
    val contact: ContactLink? = null,
    /** The date an archived countdown came with. It alone may lie in the past. */
    val expiredDate: EventDate? = null,
) {
    /** Color and symbol follow only as long as nobody has chosen them. */
    fun withType(type: EventType): EditDraft {
        val (oldColor, oldSymbol) = defaultLook(this.type)
        val (color, symbol) = defaultLook(type)
        return copy(
            type = type,
            colorKey = if (colorKey == oldColor.key) color.key else colorKey,
            symbolKey = if (symbolKey == oldSymbol.key) symbol.key else symbolKey,
        )
    }

    val nameMissing: Boolean get() = cleanedName().isEmpty()

    /** A contact's date is taken as it is; nobody could correct it here. */
    fun dateProblem(today: LocalDate): DateProblem? =
        if (contact != null) null
        else eu.cleardays.app.core.dateProblem(type, date, today, unchangedExpired = date != null && date == expiredDate)

    fun canSave(today: LocalDate): Boolean = !nameMissing && dateProblem(today) == null

    /** The type that a date on the wrong side of today fits. */
    fun suggestedType(today: LocalDate): EventType? = when (dateProblem(today)) {
        DateProblem.IS_PAST -> EventType.DAYS_SINCE
        DateProblem.IS_FUTURE -> EventType.COUNTDOWN
        else -> null
    }

    /** Only when [canSave]. */
    fun toEvent() = Event(
        id = id,
        type = type,
        name = cleanedName(),
        date = date!!,
        unit = unit,
        countFirstDay = countFirstDay && type == EventType.DAYS_SINCE,
        carryOn = carryOn && type == EventType.COUNTDOWN,
        reminders = if (type == EventType.DAYS_SINCE) emptySet() else reminders,
        colorKey = colorKey,
        symbolKey = symbolKey,
        note = note.trim(),
        pinned = pinned,
        contact = contact,
    )

    private fun cleanedName(): String = cleaned(name)
}

/** The name as it is stored: on one line, without spaces around it, and not too long. */
fun cleaned(name: String): String = shortened(name.replace(Regex("\\s+"), " ").trim()).trimEnd()

/** At most [MAX_NAME_LENGTH] characters, cut between what people see as characters. */
fun shortened(name: String): String {
    if (name.length <= MAX_NAME_LENGTH) return name
    val characters = BreakIterator.getCharacterInstance().apply { setText(name) }
    val end = if (characters.isBoundary(MAX_NAME_LENGTH)) MAX_NAME_LENGTH else characters.preceding(MAX_NAME_LENGTH)
    return name.substring(0, end)
}

fun draftOf(event: Event, today: LocalDate): EditDraft = event.settledOn(today).run {
    EditDraft(
        id = id,
        type = type,
        name = name,
        date = date,
        unit = unit,
        countFirstDay = countFirstDay,
        carryOn = carryOn,
        // Days since has none; what another type would begin with is the day itself.
        reminders = if (type == EventType.DAYS_SINCE) setOf(0) else reminders,
        colorKey = colorKey,
        symbolKey = symbolKey,
        note = note,
        pinned = pinned,
        contact = contact,
        expiredDate = date.takeIf { contact == null && isArchived(today) },
    )
}
