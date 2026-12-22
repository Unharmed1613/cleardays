package eu.cleardays.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import eu.cleardays.app.R
import eu.cleardays.app.core.EventDate
import eu.cleardays.app.core.EventType
import eu.cleardays.app.ui.theme.ClearDaysTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The day is Tuesday, 22 December 2026. */
@RunWith(AndroidJUnit4::class)
class ArchiveScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val fixture = Fixture()

    @After
    fun tearDown() = fixture.close()

    private fun openArchive() {
        compose.setContent { ClearDaysTheme { AppNavigation(null, {}, fixture) } }
        compose.waitFor(fixture.text(R.string.add_event))
        compose.onNodeWithContentDescription(fixture.text(R.string.more_options)).performClick()
        compose.onNodeWithText(fixture.text(R.string.archive)).performClick()
        compose.waitFor(hasText(fixture.text(R.string.archive_empty)) or hasText("Messe", substring = true))
    }

    @Test
    fun theLastExpiredComesFirst() {
        fixture.add(EventType.COUNTDOWN, "Messe alt", EventDate(1, 11, 2026))
        fixture.add(EventType.COUNTDOWN, "Messe neu", EventDate(21, 12, 2026))
        openArchive()

        val rows = compose.onAllNodes(hasText("Messe", substring = true) and hasClickAction()).fetchSemanticsNodes()
        val top = compose.onNodeWithText("Messe neu").fetchSemanticsNode().boundsInRoot.top
        assertEquals(2, rows.size)
        assertTrue(top < compose.onNodeWithText("Messe alt").fetchSemanticsNode().boundsInRoot.top)
    }

    @Test
    fun anEmptyArchiveSaysWhatItIsFor() {
        openArchive()
        compose.onNodeWithText(fixture.text(R.string.archive_empty)).assertIsDisplayed()
    }

    @Test
    fun anExpiredCountdownCarriesOnAndCanBeTakenBack() {
        val event = fixture.add(EventType.COUNTDOWN, "Messe", EventDate(20, 12, 2026)) { copy(note = "Halle 3") }
        openArchive()
        compose.onNodeWithText("Messe").performClick()

        val expired = fixture.text(R.string.expired_on, "").trim()
        compose.waitFor(fixture.text(R.string.edit))
        compose.onNodeWithText(expired, substring = true).assertIsDisplayed()
        compose.onAllNodesWithText(fixture.text(R.string.today)).fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }

        compose.onNodeWithText(fixture.text(R.string.carry_on)).performClick()

        compose.waitFor(fixture.text(R.string.undo))
        val carried = runBlocking { fixture.repository.event(event.id).first() }!!
        assertEquals(EventType.DAYS_SINCE, carried.type)
        assertEquals("Halle 3", carried.note)
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("2", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }

        compose.onNodeWithText(fixture.text(R.string.undo)).performClick()

        compose.waitFor(expired)
        assertEquals(event, runBlocking { fixture.repository.event(event.id).first() })
        compose.onNodeWithContentDescription(fixture.text(R.string.back)).performClick()
        compose.waitFor(hasText("Messe") and hasClickAction())
    }
}
