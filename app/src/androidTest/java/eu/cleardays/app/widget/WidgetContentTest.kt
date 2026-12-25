package eu.cleardays.app.widget

import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleardays.app.core.ContactLink
import eu.cleardays.app.core.ContactState
import eu.cleardays.app.core.CountUnit
import eu.cleardays.app.core.Event
import eu.cleardays.app.core.EventDate
import eu.cleardays.app.core.EventType
import eu.cleardays.app.ui.EventColor
import eu.cleardays.app.ui.EventSymbol
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The day is Tuesday, 22 December 2026. */
@RunWith(AndroidJUnit4::class)
class WidgetContentTest {
    private val german = resources("de-DE")
    private val english = resources("en-US")
    private val today = LocalDate.of(2026, 12, 22)

    private fun resources(language: String): Resources {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val config = Configuration(context.resources.configuration)
        config.setLocales(LocaleList(Locale.forLanguageTag(language)))
        return context.createConfigurationContext(config).resources
    }

    private fun event(type: EventType, date: EventDate, unit: CountUnit = CountUnit.DAYS, carryOn: Boolean = false) =
        Event(type = type, name = "Name", date = date, unit = unit, carryOn = carryOn, colorKey = "pink", symbolKey = "cake")

    private fun check(
        res: Resources, event: Event, number: String, unit: String, rest: String, count: String, vararg inDate: String,
    ) {
        val content = widgetContent(res, event, today)!!
        assertEquals(listOf(number, unit, rest, count), content.run { listOf(this.number, this.unit, this.rest, this.count) })
        for (part in inDate) assertTrue("$part in ${content.date}", part in content.date)
        assertEquals(listOf("Name", count, content.date).filter { it.isNotEmpty() }.joinToString(", "), content.description)
    }

    @Test
    fun daysSince() {
        val event = event(EventType.DAYS_SINCE, EventDate(1, 3, 2026))
        check(german, event, "296", "Tage", "", "296 Tage", "seit", "2026")
        check(english, event, "296", "days", "", "296 days", "since", "2026")
    }

    @Test
    fun aRemainder() {
        val event = event(EventType.COUNTDOWN, EventDate(27, 3, 2027), CountUnit.MONTHS)
        check(german, event, "3", "Monate", "5 Tage", "3 Monate, 5 Tage", "2027")
        check(english, event, "3", "months", "5 days", "3 months, 5 days", "2027")
    }

    @Test
    fun onTheDay() {
        val event = event(EventType.ANNIVERSARY, EventDate(22, 12, 2018))
        check(german, event, "Heute", "", "", "Heute", "8 Jahre")
        check(english, event, "Today", "", "", "Today", "8 years")
    }

    @Test
    fun aBirthday() {
        val event = event(EventType.BIRTHDAY, EventDate(13, 2, 1967))
        check(german, event, "53", "Tage", "", "53 Tage", "wird 60", "2027")
        check(english, event, "53", "days", "", "53 days", "turns 60", "2027")
    }

    @Test
    fun anExpiredCountdown() {
        val event = event(EventType.COUNTDOWN, EventDate(21, 12, 2026))
        check(german, event, "", "", "", "", "Abgelaufen am")
        check(english, event, "", "", "", "", "Expired on")
        check(german, event.copy(carryOn = true), "1", "Tag", "", "1 Tag", "seit")
        check(english, event.copy(carryOn = true), "1", "day", "", "1 day", "since")
    }

    @Test
    fun aBirthdayWithoutItsContact() {
        val event = event(EventType.BIRTHDAY, EventDate(13, 2, null))
            .copy(contact = ContactLink(5, "key", ContactState.LOST))
        check(german, event, "", "", "", "", "Nicht mehr in den Kontakten")
        check(english, event, "", "", "", "", "No longer in your contacts")
    }

    @Test
    fun colorAndSymbol() {
        val content = widgetContent(german, event(EventType.DAYS_SINCE, EventDate(1, 3, 2026)), today)!!
        assertEquals(EventColor.PINK to EventSymbol.CAKE, content.color to content.symbol)
    }

    @Test
    fun withoutAnEventThereIsNothingToSay() = assertNull(widgetContent(german, null, today))
}
