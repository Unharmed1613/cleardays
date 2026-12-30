package eu.cleardays.app.ui

import android.annotation.SuppressLint
import android.content.res.Resources
import android.text.format.DateFormat
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import eu.cleardays.app.R
import eu.cleardays.app.core.DueReminder
import eu.cleardays.app.core.Event
import eu.cleardays.app.core.EventDate
import eu.cleardays.app.core.EventType
import eu.cleardays.app.core.Span
import eu.cleardays.app.core.isLost
import eu.cleardays.app.core.nextDate
import eu.cleardays.app.core.originalDate
import eu.cleardays.app.core.yearsAt
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

val Resources.locale: Locale get() = configuration.locales[0]

/** The parts that are not zero, the largest first; empty for nothing. */
fun spanParts(res: Resources, span: Span): List<String> = listOf(
    R.plurals.years to span.years,
    R.plurals.months to span.months,
    R.plurals.weeks to span.weeks,
    R.plurals.days to span.days,
).filter { (_, count) -> count != 0 }.map { (text, count) -> res.getQuantityString(text, count, count) }

/** As the language separates them. */
fun joinParts(res: Resources, parts: List<String>): String = parts.joinToString(res.getString(R.string.between_parts))

fun spanText(res: Resources, span: Span): String =
    if (span.isZero) res.getString(R.string.today) else joinParts(res, spanParts(res, span))

/** With the weekday, and with the year when it is not this one. */
fun dateText(res: Resources, date: LocalDate, today: LocalDate, alwaysYear: Boolean): String =
    date.inWords(res, if (alwaysYear || date.year != today.year) "EEEdMy" else "EEEdM")

/** Also handed to the texts about ages: some languages need "1 an" but "2 ans", others only take the number. */
private fun yearsCount(res: Resources, years: Int): String = res.getQuantityString(R.plurals.years, years, years)

fun reminderText(res: Resources, due: DueReminder, today: LocalDate): String {
    val event = due.event
    val days = due.daysBefore
    val years = event.yearsAt(today.plusDays(days.toLong()))

    fun text(@StringRes onTheDay: Int, @StringRes tomorrow: Int, @PluralsRes inDays: Int, vararg args: Any) =
        when (days) {
            0 -> res.getString(onTheDay, event.name, *args)
            1 -> res.getString(tomorrow, event.name, *args)
            else -> res.getQuantityString(inDays, days, days, event.name, *args)
        }

    return when {
        event.type == EventType.BIRTHDAY && years != null ->
            text(R.string.turns_today, R.string.turns_tomorrow, R.plurals.turns_in_days, years, yearsCount(res, years))
        event.type == EventType.BIRTHDAY ->
            text(R.string.birthday_today, R.string.birthday_tomorrow, R.plurals.birthday_in_days)
        years != null -> text(
            R.string.years_today, R.string.years_tomorrow, R.plurals.years_in_days,
            yearsCount(res, years),
        )
        else -> text(R.string.due_today, R.string.due_tomorrow, R.plurals.due_in_days)
    }
}

/**
 * What the birthday or anniversary on [date] is: "turns 60" or "8 years"; null when there is nothing to say.
 * Each language takes the number or the counted years, whichever it needs.
 */
@SuppressLint("StringFormatMatches")
fun yearsText(res: Resources, event: Event, date: LocalDate): String? {
    val years = event.yearsAt(date) ?: return null
    return if (event.type == EventType.BIRTHDAY) res.getString(R.string.turns, years, yearsCount(res, years))
    else yearsCount(res, years)
}

/** The date an event counts to or from, with the weekday. */
fun eventDateText(res: Resources, event: Event, today: LocalDate): String {
    val next = event.nextDate(today)
    if (next != null) return dateText(res, next, today, alwaysYear = false)
    return res.getString(R.string.since_date, dateText(res, event.originalDate!!, today, alwaysYear = true))
}

/** The number in the largest part of a count, and its unit: "296" and "Tage". */
fun numberAndUnit(part: String): Pair<String, String> {
    val number = Regex("\\p{Nd}+").find(part)?.value ?: return part to ""
    return number to part.replaceFirst(number, "").trim()
}

/** When a reminder comes: "On the day", "3 days before". */
fun reminderChoiceText(res: Resources, daysBefore: Int): String =
    if (daysBefore == 0) res.getString(R.string.on_the_day)
    else res.getQuantityString(R.plurals.days_before, daysBefore, daysBefore)

/** Why an event is in the archive. */
fun archivedText(res: Resources, event: Event, today: LocalDate): String =
    if (event.isLost) res.getString(R.string.contact_lost)
    else res.getString(R.string.expired_on, dateText(res, event.originalDate!!, today, alwaysYear = false))

/** The date of birth in words, "13. Februar 1967", or without a year when it is unknown. */
fun birthdayText(res: Resources, date: EventDate): String =
    // In a leap year, as 29 February has to be possible.
    LocalDate.of(date.year ?: 2000, date.month, date.day).inWords(res, if (date.year == null) "dMMMM" else "dMMMMy")

private fun LocalDate.inWords(res: Resources, skeleton: String): String {
    val pattern = DateFormat.getBestDateTimePattern(res.locale, skeleton)
    return DateTimeFormatter.ofPattern(pattern, res.locale).format(this)
}
