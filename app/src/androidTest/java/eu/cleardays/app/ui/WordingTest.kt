package eu.cleardays.app.ui

import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleardays.app.core.DueReminder
import eu.cleardays.app.core.Event
import eu.cleardays.app.core.EventDate
import eu.cleardays.app.core.EventType
import eu.cleardays.app.core.Span
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WordingTest {
    private val german = resources("de-DE")
    private val english = resources("en-US")
    private val today = LocalDate.of(2026, 12, 22)

    private fun resources(language: String): Resources {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val config = Configuration(context.resources.configuration)
        config.setLocales(LocaleList(Locale.forLanguageTag(language)))
        return context.createConfigurationContext(config).resources
    }

    @Test
    fun spans() {
        assertEquals(listOf("3 Monate", "5 Tage"), spanParts(german, Span(months = 3, days = 5)))
        assertEquals("3 Monate, 5 Tage", spanText(german, Span(months = 3, days = 5)))
        assertEquals("3 months, 5 days", spanText(english, Span(months = 3, days = 5)))
        assertEquals("1 Jahr, 1 Tag", spanText(german, Span(years = 1, days = 1)))
        assertEquals("1 year, 1 day", spanText(english, Span(years = 1, days = 1)))
        assertEquals("2 Wochen, 1 Tag", spanText(german, Span(weeks = 2, days = 1)))
        assertEquals("Heute", spanText(german, Span()))
        assertEquals("Today", spanText(english, Span()))
    }

    /** The reminder for an event [daysBefore] days from today, so that its date is always right. */
    private fun reminder(res: Resources, type: EventType, name: String, years: Int?, daysBefore: Int): String {
        val on = today.plusDays(daysBefore.toLong())
        val year = if (type == EventType.COUNTDOWN) on.year else years?.let { on.year - it }
        val event = Event(
            type = type, name = name, date = EventDate(on.dayOfMonth, on.monthValue, year),
            colorKey = "blue", symbolKey = "star",
        )
        return reminderText(res, DueReminder(event, daysBefore), today)
    }

    private fun check(type: EventType, name: String, years: Int?, german: List<String>, english: List<String>) {
        val days = listOf(0, 1, 3)
        assertEquals(german, days.map { reminder(this.german, type, name, years, it) })
        assertEquals(english, days.map { reminder(this.english, type, name, years, it) })
    }

    @Test
    fun countdownReminders() = check(
        EventType.COUNTDOWN, "Heiligabend", null,
        listOf("Heiligabend ist heute", "Heiligabend ist morgen", "Heiligabend ist in 3 Tagen"),
        listOf("Heiligabend is today", "Heiligabend is tomorrow", "Heiligabend is in 3 days"),
    )

    @Test
    fun birthdayReminders() {
        check(
            EventType.BIRTHDAY, "Mama", 60,
            listOf("Mama wird heute 60", "Mama wird morgen 60", "Mama wird in 3 Tagen 60"),
            listOf("Mama turns 60 today", "Mama turns 60 tomorrow", "Mama turns 60 in 3 days"),
        )
        check(
            EventType.BIRTHDAY, "Mama", null,
            listOf("Mama hat heute Geburtstag", "Mama hat morgen Geburtstag", "Mama hat in 3 Tagen Geburtstag"),
            listOf("It's Mama's birthday today", "It's Mama's birthday tomorrow", "It's Mama's birthday in 3 days"),
        )
    }

    @Test
    fun anniversaryReminders() {
        check(
            EventType.ANNIVERSARY, "Hochzeitstag", 8,
            listOf("Hochzeitstag: heute 8 Jahre", "Hochzeitstag: morgen 8 Jahre", "Hochzeitstag: in 3 Tagen 8 Jahre"),
            listOf("Hochzeitstag: 8 years today", "Hochzeitstag: 8 years tomorrow", "Hochzeitstag: 8 years in 3 days"),
        )
        assertEquals("Hochzeitstag ist heute", reminder(german, EventType.ANNIVERSARY, "Hochzeitstag", 0, 0))
    }

    @Test
    fun theYearShowsOnlyWhenItIsAnother() {
        val christmasEve = dateText(german, LocalDate.of(2026, 12, 24), today, alwaysYear = false)
        assertTrue(christmasEve, christmasEve.startsWith("Do") && "24.12." in christmasEve)
        assertFalse(christmasEve, "2026" in christmasEve)

        assertTrue("2027" in dateText(german, LocalDate.of(2027, 2, 13), today, alwaysYear = false))
        assertTrue("2026" in dateText(german, LocalDate.of(2026, 12, 24), today, alwaysYear = true))
        assertTrue(dateText(english, LocalDate.of(2026, 12, 24), today, alwaysYear = false).startsWith("Thu"))
    }
}
