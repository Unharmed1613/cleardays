package eu.cleardays.app.core

import eu.cleardays.app.core.EventType.ANNIVERSARY
import eu.cleardays.app.core.EventType.COUNTDOWN
import eu.cleardays.app.core.EventType.DAYS_SINCE
import org.junit.Assert.assertEquals
import org.junit.Test

class SectionsTest {
    private val today = date("2026-12-22")

    private fun names(vararg events: Event) =
        sections(events.toList(), today, String.CASE_INSENSITIVE_ORDER).map { (section, list) ->
            section to list.map { it.name }
        }

    @Test
    fun thisWeekIsTheNextSevenDays() {
        assertEquals(
            listOf(
                Section.TODAY to listOf("22"),
                Section.THIS_WEEK to listOf("23", "29"),
                Section.LATER to listOf("30"),
                Section.DAYS_SINCE to listOf("since"),
            ),
            names(
                event(DAYS_SINCE, "2026-03-01", "since"),
                event(COUNTDOWN, "2026-12-30", "30"),
                event(COUNTDOWN, "2026-12-29", "29"),
                event(ANNIVERSARY, "2018-12-22", "22"),
                event(COUNTDOWN, "2026-12-23", "23"),
            ),
        )
    }

    @Test
    fun emptySectionsAndArchivedEventsAreLeftOut() {
        assertEquals(
            listOf(Section.LATER to listOf("later")),
            names(event(COUNTDOWN, "2026-12-21", "gone"), event(COUNTDOWN, "2027-05-01", "later")),
        )
    }

    @Test
    fun theSameDateIsOrderedByName() {
        assertEquals(
            listOf(Section.THIS_WEEK to listOf("anna", "Bert", "Carl")),
            names(
                event(COUNTDOWN, "2026-12-24", "Carl"),
                event(COUNTDOWN, "2026-12-24", "anna"),
                event(ANNIVERSARY, "2000-12-24", "Bert"),
            ),
        )
    }

    @Test
    fun daysSinceBeginsWithTheLatestStart() {
        assertEquals(
            listOf(Section.DAYS_SINCE to listOf("carried on", "march", "2020")),
            names(
                event(DAYS_SINCE, "2020-01-01", "2020"),
                event(COUNTDOWN, "2026-12-01", "carried on", carryOn = true),
                event(DAYS_SINCE, "2026-03-01", "march"),
            ),
        )
    }

    @Test
    fun theArchiveBeginsWithTheLastExpired() {
        val events = listOf(
            event(COUNTDOWN, "2026-11-01", "november"),
            event(COUNTDOWN, "2026-12-21", "yesterday"),
            event(COUNTDOWN, "2026-12-22", "today"),
            event(COUNTDOWN, "2026-12-01", "carried on", carryOn = true),
            event(DAYS_SINCE, "2026-12-01", "since"),
        )
        assertEquals(listOf("yesterday", "november"), archive(events, today).map { it.name })
    }
}
