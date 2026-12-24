package eu.cleardays.app.core

import eu.cleardays.app.core.EventType.ANNIVERSARY
import eu.cleardays.app.core.EventType.BIRTHDAY
import eu.cleardays.app.core.EventType.COUNTDOWN
import eu.cleardays.app.core.EventType.DAYS_SINCE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
    fun pinnedEventsStandFirstAndOnlyThere() {
        assertEquals(
            listOf(Section.PINNED to listOf("24"), Section.THIS_WEEK to listOf("23")),
            names(event(COUNTDOWN, "2026-12-23", "23"), event(COUNTDOWN, "2026-12-24", "24", pinned = true)),
        )
    }

    @Test
    fun pinnedEventsAreOrderedLikeTheList() {
        assertEquals(
            listOf(Section.PINNED to listOf("anna", "Bert", "february", "december", "march")),
            names(
                event(DAYS_SINCE, "2026-03-01", "march", pinned = true),
                event(DAYS_SINCE, "2026-12-01", "december", pinned = true),
                event(BIRTHDAY, "1967-02-13", "february", pinned = true),
                event(COUNTDOWN, "2026-12-24", "Bert", pinned = true),
                event(COUNTDOWN, "2026-12-24", "anna", pinned = true),
            ),
        )
    }

    @Test
    fun aPinnedCountdownIsArchivedToo() {
        val gone = event(COUNTDOWN, "2026-12-21", "gone", pinned = true)
        assertEquals(emptyList<Any>(), names(gone))
        assertEquals(listOf(gone), archive(listOf(gone), today))

        val carriedOn = gone.copy(carryOn = true)
        assertEquals(listOf(Section.PINNED to listOf("gone")), names(carriedOn))
        assertTrue(carriedOn.settledOn(today).pinned)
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

    @Test
    fun lostBirthdaysStandBelowExpiredCountdowns() {
        val events = listOf(
            event(BIRTHDAY, "--02-13", "Zoe", contact = ContactState.LOST),
            event(COUNTDOWN, "2026-12-01", "1"),
            event(BIRTHDAY, "1990-05-05", "anna", contact = ContactState.LOST),
            event(COUNTDOWN, "2026-12-20", "20"),
        )
        assertEquals(listOf("20", "1", "anna", "Zoe"), archive(events, today).map { it.name })
        assertEquals(emptyList<Any>(), names(*events.toTypedArray()))
    }

    @Test
    fun birthdaysFromContactsAreDistantAfterThirtyDays() {
        val near = event(BIRTHDAY, "1967-01-21", contact = ContactState.FOLLOWING)
        val distant = event(BIRTHDAY, "1967-01-22", contact = ContactState.FOLLOWING)

        assertFalse(near.isDistantBirthday(today))
        assertTrue(distant.isDistantBirthday(today))
        assertFalse(distant.copy(pinned = true).isDistantBirthday(today))
        assertFalse(distant.copy(contact = null).isDistantBirthday(today))
    }
}
