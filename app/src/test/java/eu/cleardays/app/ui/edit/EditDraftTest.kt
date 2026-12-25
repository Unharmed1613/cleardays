package eu.cleardays.app.ui.edit

import eu.cleardays.app.core.ContactLink
import eu.cleardays.app.core.CountUnit
import eu.cleardays.app.core.DateProblem
import eu.cleardays.app.core.Event
import eu.cleardays.app.core.EventDate
import eu.cleardays.app.core.EventType.ANNIVERSARY
import eu.cleardays.app.core.EventType.BIRTHDAY
import eu.cleardays.app.core.EventType.COUNTDOWN
import eu.cleardays.app.core.EventType.DAYS_SINCE
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditDraftTest {
    private val today = LocalDate.of(2026, 12, 22)
    private val christmasEve = EventDate(24, 12, 2026)
    private val march = EventDate(1, 3, 2026)
    private val draft = EditDraft(name = "Name", date = christmasEve)

    private val countdown = Event(
        id = 5, type = COUNTDOWN, name = "Messe", date = EventDate(20, 12, 2026), unit = CountUnit.WEEKS,
        reminders = setOf(1, 7), colorKey = "gold", symbolKey = "work", note = "Halle 3",
    )

    @Test
    fun aNameOfSpacesIsMissing() {
        assertTrue(draft.copy(name = "  ").nameMissing)
        assertFalse(draft.copy(name = "  ").canSave(today))
        assertTrue(draft.canSave(today))
    }

    @Test
    fun theNameIsSavedOnOneLineWithoutSpacesAround() {
        assertEquals("New Year", draft.copy(name = " New\nYear ").toEvent().name)
        assertEquals(MAX_NAME_LENGTH, draft.copy(name = "x".repeat(500)).toEvent().name.length)
    }

    @Test
    fun aDateOnTheWrongSideSuggestsTheOtherType() {
        assertEquals(DAYS_SINCE, draft.copy(date = march).suggestedType(today))
        for (type in listOf(DAYS_SINCE, BIRTHDAY, ANNIVERSARY)) {
            assertEquals(COUNTDOWN, draft.copy(type = type).suggestedType(today))
        }
        assertNull(draft.suggestedType(today))
        assertNull(draft.copy(date = null).suggestedType(today))
        assertNull(draft.copy(date = EventDate(31, 4, 2027)).suggestedType(today))
    }

    @Test
    fun theContactSurvivesTheForm() {
        val birthday = countdown.copy(type = BIRTHDAY, contact = ContactLink(3, "key"))
        assertEquals(birthday, draftOf(birthday, today).toEvent())
    }

    @Test
    fun aContactsDateIsNotChecked() {
        val due = draft.copy(type = BIRTHDAY, date = EventDate(1, 5, 2027))
        assertEquals(DateProblem.IS_FUTURE, due.dateProblem(today))

        val fromContact = due.copy(contact = ContactLink(3, "key"))
        assertNull(fromContact.dateProblem(today))
        assertNull(fromContact.suggestedType(today))
        assertTrue(fromContact.canSave(today))
    }

    @Test
    fun anotherTypeKeepsWhatWasEntered() {
        val birthday = draft.copy(unit = CountUnit.MONTHS, note = "Note").withType(BIRTHDAY)

        assertEquals(
            EditDraft(
                type = BIRTHDAY, name = "Name", date = christmasEve, unit = CountUnit.MONTHS, note = "Note",
                colorKey = "pink", symbolKey = "cake",
            ),
            birthday,
        )
    }

    @Test
    fun aChosenLookSurvivesAnotherType() {
        val chosen = draft.copy(colorKey = "green").withType(BIRTHDAY)
        assertEquals("green" to "cake", chosen.colorKey to chosen.symbolKey)
    }

    @Test
    fun withoutItsYearADateIsMissingForOtherTypes() {
        val birthday = draft.copy(type = BIRTHDAY, date = EventDate(13, 2, null))
        assertNull(birthday.dateProblem(today))
        assertEquals(DateProblem.MISSING, birthday.withType(ANNIVERSARY).dateProblem(today))
    }

    @Test
    fun whatDoesNotBelongToTheTypeIsNotSaved() {
        val all = draft.copy(countFirstDay = true, carryOn = true, reminders = setOf(3))

        all.toEvent().let {
            assertFalse(it.countFirstDay)
            assertTrue(it.carryOn)
            assertEquals(setOf(3), it.reminders)
        }
        all.withType(DAYS_SINCE).toEvent().let {
            assertTrue(it.countFirstDay)
            assertFalse(it.carryOn)
            assertEquals(emptySet<Int>(), it.reminders)
        }
        all.withType(ANNIVERSARY).toEvent().let {
            assertFalse(it.countFirstDay)
            assertFalse(it.carryOn)
        }
    }

    @Test
    fun fromDaysSinceToAnotherTypeTheDayItselfReminds() {
        val since = countdown.copy(type = DAYS_SINCE, reminders = emptySet())
        assertEquals(setOf(0), draftOf(since, today).withType(ANNIVERSARY).toEvent().reminders)
    }

    @Test
    fun anUntouchedDraftIsTheEvent() {
        for (event in listOf(countdown, countdown.copy(type = DAYS_SINCE, reminders = emptySet(), countFirstDay = true))) {
            assertEquals(event, draftOf(event, today).toEvent())
        }
    }

    @Test
    fun pinnedSurvivesTheForm() {
        val draft = draftOf(countdown.copy(date = christmasEve, pinned = true), today)
        assertTrue(draft.toEvent().pinned)
        assertTrue(draft.withType(ANNIVERSARY).toEvent().pinned)
        assertFalse(draftOf(countdown, today).toEvent().pinned)
    }

    @Test
    fun anExpiredCountdownKeepsItsOldDate() {
        val draft = draftOf(countdown, today)

        assertTrue(draft.copy(note = "New").canSave(today))
        assertEquals(DateProblem.IS_PAST, draft.copy(date = EventDate(19, 12, 2026)).dateProblem(today))
        assertNull(draft.copy(date = christmasEve).dateProblem(today))
    }

    @Test
    fun aCarriedOnCountdownIsEditedAsDaysSince() {
        val draft = draftOf(countdown.copy(carryOn = true), today)
        assertEquals(DAYS_SINCE, draft.type)
        assertEquals(DAYS_SINCE, draft.toEvent().type)
    }
}
