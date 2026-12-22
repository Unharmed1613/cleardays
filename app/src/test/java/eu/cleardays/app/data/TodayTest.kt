package eu.cleardays.app.data

import java.time.LocalDate
import java.time.ZonedDateTime
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TodayTest {
    private var now = ZonedDateTime.parse("2026-12-22T23:59:30+01:00[Europe/Berlin]")
    private val today = Today { now }

    @Test
    fun theNewDayBeginsAtMidnight() = runTest {
        val showing = launch { today.keepCurrent() }
        runCurrent()
        assertEquals(LocalDate.of(2026, 12, 22), today.day.value)

        now = now.plusSeconds(30)
        advanceTimeBy(30_001)

        assertEquals(LocalDate.of(2026, 12, 23), today.day.value)
        showing.cancelAndJoin()
    }

    @Test
    fun aChangedClockShowsWithinAMinute() = runTest {
        now = now.withHour(12)
        val showing = launch { today.keepCurrent() }
        runCurrent()

        now = now.plusDays(3)
        advanceTimeBy(60_001)

        assertEquals(LocalDate.of(2026, 12, 25), today.day.value)
        showing.cancelAndJoin()
    }

    @Test
    fun refreshReadsTheClock() {
        now = now.plusDays(1)
        today.refresh()
        assertEquals(LocalDate.of(2026, 12, 23), today.day.value)
    }
}
