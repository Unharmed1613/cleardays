package eu.cleardays.app.core

import eu.cleardays.app.core.EventType.ANNIVERSARY
import eu.cleardays.app.core.EventType.BIRTHDAY
import eu.cleardays.app.core.EventType.COUNTDOWN
import eu.cleardays.app.core.EventType.DAYS_SINCE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EventTest {
    private val today = date("2026-12-22")

    @Test
    fun countdownIsArchivedTheDayAfter() {
        val countdown = event(COUNTDOWN, "2026-12-24")

        assertFalse(countdown.isArchived(date("2026-12-24")))
        assertEquals(date("2026-12-24"), countdown.nextDate(date("2026-12-24")))

        assertTrue(countdown.isArchived(date("2026-12-25")))
        assertNull(countdown.nextDate(date("2026-12-25")))
        assertEquals(Span(), countdown.spanOn(date("2026-12-25")))
    }

    @Test
    fun aCountdownCountsDown() {
        assertEquals(Span(days = 2), event(COUNTDOWN, "2026-12-24").spanOn(today))
    }

    @Test
    fun carriedOnCountdownIsDaysSince() {
        val countdown = event(COUNTDOWN, "2026-12-24", carryOn = true)
        assertEquals(COUNTDOWN, countdown.typeOn(date("2026-12-24")))
        assertEquals(countdown, countdown.settledOn(date("2026-12-24")))

        val after = date("2026-12-25")
        assertEquals(DAYS_SINCE, countdown.typeOn(after))
        assertEquals(Span(days = 1), countdown.spanOn(after))
        assertFalse(countdown.isArchived(after))
        assertNull(countdown.nextDate(after))
        assertEquals(
            countdown.copy(type = DAYS_SINCE, carryOn = false, reminders = emptySet()),
            countdown.settledOn(after),
        )
    }

    @Test
    fun leapDayBirthday() {
        val birthday = event(BIRTHDAY, "2000-02-29")

        assertEquals(date("2027-03-01"), birthday.nextDate(today))
        assertEquals(27, birthday.yearsAt(date("2027-03-01")))
        assertEquals(date("2028-02-29"), birthday.nextDate(date("2028-01-01")))
    }

    @Test
    fun aLostBirthdayIsArchived() {
        val lost = event(BIRTHDAY, "1967-02-13", contact = ContactState.LOST)

        assertTrue(lost.isArchived(today))
        assertNull(lost.nextDate(today))
        assertEquals(Span(), lost.spanOn(today))
        assertNull(lost.reminderOn(date("2027-02-13")))
        assertFalse(lost.copy(contact = null).isArchived(today))
    }

    @Test
    fun birthdayMovesOnTheDayAfter() {
        val birthday = event(BIRTHDAY, "1990-12-22")

        assertEquals(today, birthday.nextDate(today))
        assertEquals(Span(), birthday.spanOn(today))
        assertEquals(date("2027-12-22"), birthday.nextDate(date("2026-12-23")))
        assertEquals(Span(days = 364), birthday.spanOn(date("2026-12-23")))
    }

    @Test
    fun yearsAt() {
        assertNull(event(BIRTHDAY, "--02-13").yearsAt(date("2027-02-13")))
        assertEquals(60, event(BIRTHDAY, "1967-02-13").yearsAt(date("2027-02-13")))
        assertEquals(8, event(ANNIVERSARY, "2018-12-22").yearsAt(today))
        assertNull(event(ANNIVERSARY, "2026-12-22").yearsAt(today))
    }

    @Test
    fun afterAFlightWestTheFirstDayIsStillToCome() {
        val anniversary = event(ANNIVERSARY, "2026-12-23")

        assertEquals(date("2026-12-23"), anniversary.nextDate(today))
        assertNull(anniversary.yearsAt(date("2026-12-23")))
        assertEquals(Span(), event(DAYS_SINCE, "2026-12-23").spanOn(today))
    }

    private fun problem(type: EventType, date: EventDate?, unchangedExpired: Boolean = false) =
        dateProblem(type, date, today, unchangedExpired)

    @Test
    fun aCountdownNeedsTodayOrLater() {
        val yesterday = EventDate(21, 12, 2026)
        assertEquals(DateProblem.IS_PAST, problem(COUNTDOWN, yesterday))
        assertNull(problem(COUNTDOWN, yesterday, unchangedExpired = true))
        assertNull(problem(COUNTDOWN, EventDate(22, 12, 2026)))
    }

    @Test
    fun theOthersNeedTodayOrEarlier() {
        for (type in listOf(DAYS_SINCE, BIRTHDAY, ANNIVERSARY)) {
            assertEquals(DateProblem.IS_FUTURE, problem(type, EventDate(23, 12, 2026)))
            assertNull(problem(type, EventDate(22, 12, 2026)))
        }
    }

    @Test
    fun onlyABirthdayGoesWithoutAYear() {
        assertNull(problem(BIRTHDAY, EventDate(29, 2, null)))
        assertEquals(DateProblem.MISSING, problem(ANNIVERSARY, EventDate(1, 2, null)))
        assertEquals(DateProblem.MISSING, problem(BIRTHDAY, null))
    }

    @Test
    fun daysThatDoNotExistAreImpossible() {
        assertEquals(DateProblem.IMPOSSIBLE, problem(BIRTHDAY, EventDate(31, 4, null)))
        assertEquals(DateProblem.IMPOSSIBLE, problem(COUNTDOWN, EventDate(29, 2, 2027)))
        assertEquals(DateProblem.IMPOSSIBLE, problem(BIRTHDAY, EventDate(1, 13, null)))
        assertEquals(DateProblem.IMPOSSIBLE, problem(BIRTHDAY, EventDate(1, 1, 85)))
    }
}
