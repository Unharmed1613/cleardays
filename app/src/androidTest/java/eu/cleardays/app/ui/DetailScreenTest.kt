package eu.cleardays.app.ui

import android.view.KeyEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleardays.app.R
import eu.cleardays.app.core.ContactState
import eu.cleardays.app.core.CountUnit
import eu.cleardays.app.core.Event
import eu.cleardays.app.core.EventDate
import eu.cleardays.app.core.EventType
import eu.cleardays.app.ui.theme.ClearDaysTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The day is Tuesday, 22 December 2026. */
@RunWith(AndroidJUnit4::class)
class DetailScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val fixture = Fixture()
    private val res = fixture.context.resources

    @After
    fun tearDown() = fixture.close()

    private fun show(openEventId: Long? = null) =
        compose.setContent { ClearDaysTheme { AppNavigation(openEventId, {}, fixture) } }

    private fun open(event: Event) {
        show(event.id)
        compose.waitFor(hasText(fixture.text(R.string.edit)))
    }

    private fun stored() = runBlocking { fixture.repository.events.first() }

    private fun exists(text: String) = compose.onNodeWithText(text, substring = true, useUnmergedTree = true)

    @Test
    fun oneNumberStandsLargeAboveItsUnit() {
        open(fixture.add(EventType.DAYS_SINCE, "Nichtraucher", EventDate(1, 3, 2026)))

        val unit = res.getQuantityString(R.plurals.days, 296, 296).replace("296", "").trim()
        compose.onNodeWithText("296", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText(unit, useUnmergedTree = true).assertIsDisplayed()
        exists("2026").assertIsDisplayed()
    }

    @Test
    fun theRemainderStandsBelow() {
        open(
            fixture.add(EventType.BIRTHDAY, "Mama", EventDate(13, 2, 1967)) { copy(unit = CountUnit.MONTHS) },
        )
        // 13 January is one month before, and that is 22 days away.
        compose.onNodeWithText("1", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText(res.getQuantityString(R.plurals.days, 22, 22), useUnmergedTree = true).assertIsDisplayed()
        exists(fixture.text(R.string.turns, 60)).assertIsDisplayed()
    }

    @Test
    fun noteAndRemindersShowOnlyWhenThereAreAny() {
        open(
            fixture.add(EventType.COUNTDOWN, "Urlaub", EventDate(24, 12, 2026)) { copy(reminders = emptySet()) },
        )
        exists(fixture.text(R.string.note)).assertDoesNotExist()
        exists(fixture.text(R.string.reminders)).assertDoesNotExist()
    }

    @Test
    fun noteAndRemindersShow() {
        open(
            fixture.add(EventType.COUNTDOWN, "Urlaub", EventDate(24, 12, 2026)) {
                copy(reminders = setOf(0, 3), note = "Pass einpacken")
            },
        )
        exists("Pass einpacken").assertExists()
        exists(fixture.text(R.string.on_the_day)).assertExists()
        exists(res.getQuantityString(R.plurals.days_before, 3, 3)).assertExists()
    }

    @Test
    fun deletingLeadsBackAndCanBeUndone() {
        val event = fixture.add(EventType.BIRTHDAY, "Mama", EventDate(29, 2, null)) {
            copy(unit = CountUnit.WEEKS, reminders = setOf(1, 7), note = "Blumen", colorKey = "gold")
        }
        open(event)

        compose.onNodeWithContentDescription(fixture.text(R.string.more_options)).performClick()
        compose.onNodeWithText(fixture.text(R.string.delete)).performClick()

        compose.waitFor(fixture.text(R.string.no_events))
        assertEquals(emptyList<Event>(), stored())
        compose.waitFor(fixture.text(R.string.undo))
        compose.onNodeWithText(fixture.text(R.string.undo)).performClick()
        compose.waitFor(hasText("Mama") and hasClickAction())
        assertEquals(listOf(event), stored())
    }

    private fun openMenu() = compose.onNodeWithContentDescription(fixture.text(R.string.more_options)).performClick()

    @Test
    fun pinningFromTheMenu() {
        val event = fixture.add(EventType.BIRTHDAY, "Mama", EventDate(13, 2, 1967))
        open(event)

        openMenu()
        compose.onNodeWithText(fixture.text(R.string.pin)).performClick()
        compose.waitUntil(5_000) { stored() == listOf(event.copy(pinned = true)) }

        openMenu()
        compose.waitFor(hasText(fixture.text(R.string.unpin)))
        compose.onNodeWithText(fixture.text(R.string.pin)).assertDoesNotExist()
        compose.onNodeWithText(fixture.text(R.string.unpin)).performClick()
        compose.waitUntil(5_000) { stored() == listOf(event) }
    }

    @Test
    fun theArchiveHasNothingToPin() {
        for (pinned in listOf(false, true)) {
            fixture.add(EventType.COUNTDOWN, "Messe $pinned", EventDate(20, 12, 2026)) { copy(pinned = pinned) }
        }
        var shown by mutableStateOf<Long?>(null)
        compose.setContent { ClearDaysTheme { AppNavigation(shown, { shown = null }, fixture) } }
        for (event in stored()) {
            shown = event.id
            compose.waitFor(event.name)
            compose.waitForIdle()
            openMenu()
            compose.waitFor(hasText(fixture.text(R.string.delete)))
            compose.onNodeWithText(fixture.text(R.string.pin)).assertDoesNotExist()
            compose.onNodeWithText(fixture.text(R.string.unpin)).assertDoesNotExist()
            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            compose.waitFor(hasText(fixture.text(R.string.delete)), there = false)
        }
    }

    @Test
    fun pinningTakesBackTheOfferToUndo() {
        open(fixture.add(EventType.COUNTDOWN, "Messe", EventDate(20, 12, 2026)))
        compose.onNodeWithText(fixture.text(R.string.carry_on)).performClick()
        compose.waitUntil(5_000) { fixture.undo.offer.value != null }
        compose.waitUntil(5_000) { stored().single().type == EventType.DAYS_SINCE }
        compose.waitFor(hasText(fixture.text(R.string.carry_on)), there = false)

        openMenu()
        compose.onNodeWithText(fixture.text(R.string.pin)).performClick()

        compose.waitUntil(5_000) { stored().single().pinned }
        assertNull(fixture.undo.offer.value)
    }

    @Test
    fun hidingLeadsBackAndCanBeUndone() {
        val event = fixture.addContact("Mama", EventDate(13, 2, 1967)) { copy(note = "Blumen", pinned = true) }
        open(event)

        openMenu()
        compose.onNodeWithText(fixture.text(R.string.delete)).assertDoesNotExist()
        compose.onNodeWithText(fixture.text(R.string.open_contact)).assertExists()
        compose.onNodeWithText(fixture.text(R.string.hide)).performClick()

        compose.waitFor(fixture.text(R.string.no_events))
        assertEquals(1, runBlocking { fixture.repository.hidden.first() }.size)
        compose.waitFor(fixture.text(R.string.event_hidden, "Mama"))
        compose.onNodeWithText(fixture.text(R.string.undo)).performClick()
        compose.waitFor(hasText("Mama") and hasClickAction())
        assertEquals(listOf(event), stored())
    }

    @Test
    fun aLostBirthdayCanBeKept() {
        val event = fixture.addContact("Mama", EventDate(13, 2, 1967), ContactState.LOST) { copy(note = "Blumen") }
        open(event)

        exists(fixture.text(R.string.contact_lost)).assertIsDisplayed()
        exists("53").assertDoesNotExist()
        compose.onNodeWithText(fixture.text(R.string.carry_on)).assertDoesNotExist()
        openMenu()
        compose.onNodeWithText(fixture.text(R.string.delete)).assertExists()
        for (text in listOf(R.string.hide, R.string.open_contact, R.string.pin)) {
            compose.onNodeWithText(fixture.text(text)).assertDoesNotExist()
        }
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.waitFor(hasText(fixture.text(R.string.delete)), there = false)

        compose.onNodeWithText(fixture.text(R.string.keep_birthday)).performClick()
        compose.waitUntil(5_000) { stored() == listOf(event.copy(contact = null)) }
        compose.waitFor("53")

        compose.waitFor(fixture.text(R.string.undo))
        compose.onNodeWithText(fixture.text(R.string.undo)).performClick()
        compose.waitUntil(5_000) { stored() == listOf(event) }
    }

    @Test
    fun unknownIdOpensTheList() {
        fixture.addExamples()
        show(openEventId = 999)
        compose.waitFor(hasContentDescription(fixture.text(R.string.add_event)))
        compose.onNodeWithText("Mama").assertIsDisplayed()
    }

    @Test
    fun aRowOpensItsEvent() {
        fixture.addExamples()
        show()
        compose.waitFor("Mama")

        compose.onNodeWithText("Mama").performClick()

        compose.waitFor(fixture.text(R.string.edit))
        compose.onNodeWithText("53", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun aRowCanBeTappedSoonAfterComingBack() {
        fixture.addExamples()
        show()
        compose.waitFor("Mama")
        compose.onNodeWithText("Mama").performClick()
        compose.waitFor(hasText(fixture.text(R.string.edit)))
        compose.waitForIdle()

        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription(fixture.text(R.string.back)).performClick()
        compose.mainClock.advanceTimeBy(350)
        compose.onNodeWithText("Heiligabend").performClick()
        compose.mainClock.autoAdvance = true

        compose.waitFor(hasText(fixture.text(R.string.edit)))
    }
}
