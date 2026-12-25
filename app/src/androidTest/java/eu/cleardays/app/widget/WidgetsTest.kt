package eu.cleardays.app.widget

import androidx.test.ext.junit.runners.AndroidJUnit4
import eu.cleardays.app.core.ContactState
import eu.cleardays.app.core.Event
import eu.cleardays.app.core.EventDate
import eu.cleardays.app.core.EventType
import eu.cleardays.app.ui.Fixture
import eu.cleardays.app.ui.UndoKind
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/** The clock stands at noon on 22 December 2026 in Berlin. */
@RunWith(AndroidJUnit4::class)
class WidgetsTest {
    private val fixture = Fixture()
    private val christmas = fixture.add(EventType.COUNTDOWN, "Heiligabend", EventDate(24, 12, 2026))
    private val mama = fixture.add(EventType.BIRTHDAY, "Mama", EventDate(13, 2, 1967))

    @After
    fun tearDown() = fixture.close()

    private fun place(widgetId: Int, event: Event?) = runBlocking {
        fixture.widgetIds += widgetId
        if (event != null) fixture.settings.setWidgetEvent(widgetId, event.id)
    }

    private fun refresh() = runBlocking { fixture.widgets.refresh() }

    private fun shown(widgetId: Int): Event? = fixture.shownInWidgets.getValue(widgetId).first.orElse(null)

    private fun day(widgetId: Int): LocalDate = fixture.shownInWidgets.getValue(widgetId).second

    @Test
    fun eachWidgetShowsItsEvent() {
        place(1, christmas)
        place(2, mama)
        place(3, null)

        refresh()

        assertEquals(listOf(christmas, mama, null), listOf(1, 2, 3).map { shown(it) })
        assertEquals(LocalDate.of(2026, 12, 22), day(1))
    }

    @Test
    fun aDeletedEventLeavesTheWidgetAndUndoBringsItBack() = runBlocking {
        place(1, christmas)
        fixture.undo.offer(UndoKind.DELETED, christmas)
        fixture.repository.delete(christmas.id)
        assertNull(shown(1))

        fixture.undo.undo()
        assertEquals(christmas, shown(1))
    }

    @Test
    fun aHiddenBirthdayLeavesTheWidget() = runBlocking {
        val birthday = fixture.addContact("Oma", EventDate(1, 1, 1940))
        place(1, birthday)
        refresh()
        assertEquals(birthday, shown(1))

        fixture.repository.setContactState(birthday.id, ContactState.HIDDEN)
        assertNull(shown(1))
    }

    @Test
    fun aChangeReachesTheWidget() = runBlocking {
        place(1, christmas)
        fixture.repository.save(christmas.copy(name = "Weihnachten"))
        assertEquals("Weihnachten", shown(1)?.name)
    }

    @Test
    fun theNextDayIsSetForMidnight() {
        place(1, christmas)
        refresh()
        assertEquals(fixture.at("2026-12-23T00:00").toInstant(), fixture.nextDay)

        fixture.widgetIds.clear()
        refresh()
        assertNull(fixture.nextDay)
    }

    @Test
    fun afterMidnightTheNewDayShows() {
        place(1, christmas)
        refresh()

        fixture.now = fixture.at("2026-12-24T08:00")
        refresh()
        assertEquals(LocalDate.of(2026, 12, 24), day(1))
        assertEquals(fixture.at("2026-12-25T00:00").toInstant(), fixture.nextDay)
    }

    @Test
    fun anotherTimeZoneCountsAtOnce() {
        place(1, christmas)
        refresh()

        // Noon in Berlin is one in the morning of the next day on Kiritimati.
        val kiritimati = ZoneId.of("Pacific/Kiritimati")
        fixture.now = fixture.at("2026-12-22T12:00").withZoneSameInstant(kiritimati)
        refresh()
        assertEquals(LocalDate.of(2026, 12, 23), day(1))
        assertEquals(LocalDate.of(2026, 12, 24).atStartOfDay(kiritimati).toInstant(), fixture.nextDay)
    }
}
