package eu.cleardays.app.core

import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.temporal.ChronoUnit

enum class CountUnit { DAYS, WEEKS, MONTHS, YEARS }

/** A count with its remainder, such as 3 months and 5 days. */
data class Span(val years: Int = 0, val months: Int = 0, val weeks: Int = 0, val days: Int = 0) {
    val isZero: Boolean get() = years == 0 && months == 0 && weeks == 0 && days == 0
}

/** [months] may be negative. Clamps to the month's end; from 29 February, whole years land on 1 March in common years. */
fun LocalDate.shiftedByMonths(months: Int): LocalDate {
    val target = YearMonth.from(this).plusMonths(months.toLong())
    return when {
        dayOfMonth <= target.lengthOfMonth() -> target.atDay(dayOfMonth)
        month == Month.FEBRUARY -> LocalDate.of(target.year, Month.MARCH, 1)
        else -> target.atEndOfMonth()
    }
}

/** Before [start], as after a flight west, it counts as if it were that day. */
fun countSince(start: LocalDate, today: LocalDate, unit: CountUnit, countFirstDay: Boolean = false): Span {
    val end = maxOf(start, today).plusDays(if (countFirstDay) 1 else 0)
    return span(unit, ChronoUnit.DAYS.between(start, end)) {
        val months = fullMonths(start, end) { start.shiftedByMonths(it) <= end }
        months to ChronoUnit.DAYS.between(start.shiftedByMonths(months), end)
    }
}

/** Counts back from [target], so that the count changes every day. */
fun countUntil(target: LocalDate, today: LocalDate, unit: CountUnit): Span {
    val start = minOf(target, today)
    return span(unit, ChronoUnit.DAYS.between(start, target)) {
        val months = fullMonths(start, target) { target.shiftedByMonths(-it) >= start }
        months to ChronoUnit.DAYS.between(start, target.shiftedByMonths(-months))
    }
}

/** The most months that [fit]. One more than the calendar pages between, as 29 February may become 1 March. */
private inline fun fullMonths(from: LocalDate, to: LocalDate, fit: (Int) -> Boolean): Int {
    var months = ChronoUnit.MONTHS.between(YearMonth.from(from), YearMonth.from(to)).toInt() + 1
    while (!fit(months)) months--
    return months
}

private inline fun span(unit: CountUnit, days: Long, monthsAndDays: () -> Pair<Int, Long>): Span = when (unit) {
    CountUnit.DAYS -> Span(days = days.toInt())
    CountUnit.WEEKS -> Span(weeks = (days / 7).toInt(), days = (days % 7).toInt())
    CountUnit.MONTHS -> monthsAndDays().let { (months, rest) -> Span(months = months, days = rest.toInt()) }
    CountUnit.YEARS -> monthsAndDays().let { (months, rest) ->
        Span(years = months / 12, months = months % 12, days = rest.toInt())
    }
}
