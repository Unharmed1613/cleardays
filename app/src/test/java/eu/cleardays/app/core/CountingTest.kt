package eu.cleardays.app.core

import eu.cleardays.app.core.CountUnit.DAYS
import eu.cleardays.app.core.CountUnit.MONTHS
import eu.cleardays.app.core.CountUnit.WEEKS
import eu.cleardays.app.core.CountUnit.YEARS
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CountingTest {
    private fun since(start: String, today: String, unit: CountUnit, countFirstDay: Boolean = false) =
        countSince(LocalDate.parse(start), LocalDate.parse(today), unit, countFirstDay)

    private fun until(target: String, today: String, unit: CountUnit) =
        countUntil(LocalDate.parse(target), LocalDate.parse(today), unit)

    @Test
    fun aMonthIsCompleteOnTheLastDayOfAShorterOne() {
        assertEquals(Span(months = 1), since("2027-01-31", "2027-02-28", MONTHS))
        assertEquals(Span(months = 2), since("2027-01-31", "2027-03-31", MONTHS))
    }

    @Test
    fun from29FebruaryAYearIsCompleteOn1March() {
        assertEquals(Span(months = 11, days = 30), since("2028-02-29", "2029-02-28", YEARS))
        assertEquals(Span(years = 1), since("2028-02-29", "2029-03-01", YEARS))
        assertEquals(Span(months = 12), since("2028-02-29", "2029-03-01", MONTHS))
        assertEquals(Span(years = 4), since("2028-02-29", "2032-02-29", YEARS))
        assertEquals(Span(months = 12), until("2028-02-29", "2027-03-01", MONTHS))
        assertEquals(Span(years = 1), until("2028-02-29", "2027-03-01", YEARS))
    }

    @Test
    fun daysAndWeeksSince() {
        assertEquals(Span(days = 296), since("2026-03-01", "2026-12-22", DAYS))
        assertEquals(Span(weeks = 2, days = 3), since("2026-12-01", "2026-12-18", WEEKS))
    }

    @Test
    fun yearsKeepMonthsAndDaysAsRemainder() {
        assertEquals(Span(years = 2, months = 3, days = 4), since("2024-01-10", "2026-04-14", YEARS))
    }

    @Test
    fun countingTheFirstDayIsAsIfItWereTomorrow() {
        assertEquals(Span(months = 1), since("2027-01-01", "2027-01-31", MONTHS, countFirstDay = true))
    }

    @Test
    fun theStartIsNothingOrDayOne() {
        assertEquals(Span(), since("2026-12-22", "2026-12-22", DAYS))
        assertTrue(since("2026-12-22", "2026-12-22", DAYS).isZero)
        assertEquals(Span(days = 1), since("2026-12-22", "2026-12-22", DAYS, countFirstDay = true))
    }

    @Test
    fun aFlightWestNeverCountsBelowTheStart() {
        assertEquals(Span(), since("2026-12-23", "2026-12-22", DAYS))
        assertEquals(Span(days = 1), since("2026-12-23", "2026-12-22", DAYS, countFirstDay = true))
    }

    @Test
    fun untilCountsBackFromTheTarget() {
        assertEquals(Span(months = 1), until("2027-03-31", "2027-02-28", MONTHS))
        assertEquals(Span(months = 1), until("2027-02-28", "2027-01-28", MONTHS))
        assertEquals(Span(days = 28), until("2027-02-28", "2027-01-31", MONTHS))
    }

    @Test
    fun everyDayChangesTheCount() {
        val order = compareBy<Span>({ it.months }, { it.days })
        var date = LocalDate.of(2027, 1, 1)
        while (date.year < 2031) {
            var since = countSince(date, date, MONTHS)
            var until = countUntil(date, date, MONTHS)
            for (distance in 1L..800L) {
                val nextSince = countSince(date, date.plusDays(distance), MONTHS)
                val nextUntil = countUntil(date, date.minusDays(distance), MONTHS)
                assertTrue("since $date, day $distance", order.compare(nextSince, since) > 0)
                assertTrue("until $date, day $distance", order.compare(nextUntil, until) > 0)
                since = nextSince
                until = nextUntil
            }
            date = date.plusDays(1)
        }
    }
}
