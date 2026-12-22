package eu.cleardays.app.core

import eu.cleardays.app.core.EventType.ANNIVERSARY
import eu.cleardays.app.core.EventType.BIRTHDAY
import eu.cleardays.app.core.EventType.COUNTDOWN
import eu.cleardays.app.core.EventType.DAYS_SINCE
import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReminderPlannerTest {
    private var state = ReminderState()
    private var time = LocalTime.of(9, 0)
    private var birthdays = true

    private fun at(text: String) = LocalDateTime.parse("2026-12-$text")

    private fun plan(now: String, vararg events: Event): ReminderPlan =
        planReminders(events.toList(), time, birthdays, at(now), state).also { state = it.state }

    private val ReminderPlan.shownIds get() = show.map { it.event.id }

    private val christmasEve = event(COUNTDOWN, "2026-12-24")

    @Test
    fun plansTheNextOne() {
        val plan = plan("22T12:00", christmasEve.copy(reminders = setOf(0, 1)))

        assertEquals(at("23T09:00"), plan.nextAt)
        assertEquals(emptyList<Long>(), plan.shownIds)
    }

    @Test
    fun showsWhatWasPlanned() {
        plan("22T12:00", christmasEve)

        assertEquals(listOf(DueReminder(christmasEve, 0)), plan("24T09:00", christmasEve).show)
        assertEquals(emptyList<DueReminder>(), plan("24T09:01", christmasEve).show)
    }

    @Test
    fun saysHowManyDaysBefore() {
        val event = christmasEve.copy(reminders = setOf(0, 1))
        plan("22T12:00", event)

        val plan = plan("23T09:00", event)

        assertEquals(listOf(DueReminder(event, 1)), plan.show)
        assertEquals(at("24T09:00"), plan.nextAt)
    }

    @Test
    fun showsLaterTheSameDay() {
        plan("22T12:00", christmasEve)
        assertEquals(listOf(1L), plan("24T15:00", christmasEve).shownIds)
    }

    @Test
    fun expiresTheDayAfter() {
        val yearly = event(ANNIVERSARY, "2000-12-24")
        plan("22T12:00", yearly)
        assertEquals(emptyList<Long>(), plan("25T08:00", yearly).shownIds)
    }

    @Test
    fun newEventDoesNotJoinALateAlarm() {
        val late = christmasEve.copy(id = 2)
        plan("22T12:00", christmasEve)

        assertEquals(listOf(1L), plan("24T09:20", christmasEve, late).shownIds)
        assertEquals(emptyList<Long>(), plan("24T09:40", christmasEve, late).shownIds)
        assertEquals(emptyList<Long>(), plan("24T18:00", christmasEve, late).shownIds)
    }

    @Test
    fun createdAfterTheTime() {
        val plan = plan("24T12:00", event(ANNIVERSARY, "2020-12-24"))

        assertEquals(emptyList<Long>(), plan.shownIds)
        assertEquals(LocalDateTime.parse("2027-12-24T09:00"), plan.nextAt)
        assertNull(plan("24T12:00", christmasEve).nextAt)
    }

    @Test
    fun timeMovedEarlier() {
        val event = event(ANNIVERSARY, "2020-12-24")
        time = LocalTime.of(18, 0)
        assertEquals(at("24T18:00"), plan("24T08:00", event).nextAt)
        time = LocalTime.of(9, 0)

        val plan = plan("24T12:00", event)

        assertEquals(emptyList<Long>(), plan.shownIds)
        assertEquals(LocalDateTime.parse("2027-12-24T09:00"), plan.nextAt)
        assertEquals(emptyList<Long>(), plan("24T18:30", event).shownIds)
    }

    @Test
    fun timeMovedLaterAfterShowing() {
        plan("22T12:00", christmasEve)
        assertEquals(listOf(1L), plan("24T09:00", christmasEve).shownIds)
        time = LocalTime.of(18, 0)

        assertNull(plan("24T10:00", christmasEve).nextAt)
        assertEquals(emptyList<Long>(), plan("24T18:00", christmasEve).shownIds)
    }

    @Test
    fun birthdaysOff() {
        val birthday = event(BIRTHDAY, "1990-12-24")
        plan("24T08:00", birthday)
        birthdays = false
        assertNull(plan("24T08:30", birthday).nextAt)
        assertEquals(emptyList<Long>(), plan("24T09:00", birthday).shownIds)
        birthdays = true

        assertEquals(emptyList<Long>(), plan("24T12:00", birthday).shownIds)
    }

    @Test
    fun flightWest() {
        plan("22T12:00", christmasEve)

        val plan = plan("24T06:00", christmasEve)

        assertEquals(emptyList<Long>(), plan.shownIds)
        assertEquals(at("24T09:00"), plan.nextAt)
    }

    @Test
    fun flightEast() {
        plan("22T12:00", christmasEve)
        assertEquals(listOf(1L), plan("24T14:00", christmasEve).shownIds)
    }

    @Test
    fun aFlightBackOverMidnightDoesNotRepeatTheDay() {
        plan("22T12:00", christmasEve)
        assertEquals(listOf(1L), plan("24T09:00", christmasEve).shownIds)

        assertNull(plan("23T14:00", christmasEve).nextAt)
        assertEquals(emptyList<Long>(), plan("24T09:00", christmasEve).shownIds)
    }

    @Test
    fun daysSinceNeverReminds() {
        assertNull(plan("22T12:00").nextAt)
        assertNull(plan("22T12:00", event(DAYS_SINCE, "2026-12-01")).nextAt)
        assertNull(plan("22T12:00", event(COUNTDOWN, "2026-12-01", carryOn = true)).nextAt)
    }

    @Test
    fun yearlyReminderAcrossNewYear() {
        val birthday = event(BIRTHDAY, "1990-01-05", reminders = setOf(14))
        assertEquals(LocalDateTime.parse("2027-12-22T09:00"), plan("22T12:00", birthday).nextAt)
    }

    @Test
    fun withoutRemindersThereIsNothingToPlan() {
        assertNull(plan("22T12:00", christmasEve.copy(reminders = emptySet())).nextAt)
    }
}
