package eu.cleardays.app.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.then
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import eu.cleardays.app.R
import eu.cleardays.app.core.Event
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
class ListScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val fixture = Fixture()

    @After
    fun tearDown() = fixture.close()

    private fun show() = compose.setContent { ClearDaysTheme { AppNavigation(null, {}, fixture) } }

    private fun headings(): List<String> =
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).fetchSemanticsNodes()
            .sortedBy { it.boundsInRoot.top }
            .map { node -> node.config[SemanticsProperties.Text].joinToString { it.text } }

    private fun rowTexts(name: String): List<String> =
        compose.onNode(hasText(name) and hasClickAction()).fetchSemanticsNode()
            .config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }

    private fun days(count: Int) = fixture.context.resources.getQuantityString(R.plurals.days, count, count)

    @Test
    fun theSectionsStandInTheirOrder() {
        fixture.addExamples()
        show()
        compose.waitFor("Mama")

        assertEquals(
            listOf(R.string.app_name, R.string.today, R.string.this_week, R.string.later, R.string.days_since)
                .map { fixture.text(it) },
            headings(),
        )
    }

    @Test
    fun pinnedStandsAboveToday() {
        fixture.addExamples()
        runBlocking {
            val mama = fixture.repository.events.first().single { it.name == "Mama" }
            fixture.repository.setPinned(mama.id, true)
        }
        show()
        compose.waitFor("Mama")

        assertEquals(
            listOf(R.string.app_name, R.string.pinned, R.string.today, R.string.this_week, R.string.days_since)
                .map { fixture.text(it) },
            headings(),
        )
        assertEquals(1, compose.onAllNodes(hasText("Mama")).fetchSemanticsNodes().size)
    }

    @Test
    fun distantBirthdaysAreFolded() {
        fixture.addContact("Nah", EventDate(24, 12, 1990))
        fixture.addContact("Februar", EventDate(13, 2, 1967))
        fixture.addContact("Juni", EventDate(1, 6, null))
        fixture.add(EventType.BIRTHDAY, "Eigener", EventDate(1, 3, 1980))
        fixture.add(EventType.COUNTDOWN, "April", EventDate(1, 4, 2027))
        val names = listOf("Nah", "Februar", "Eigener", "April", "Juni")
        fun shown() = names.filter { compose.onAllNodes(hasText(it)).fetchSemanticsNodes().isNotEmpty() }
            .sortedBy { compose.onNode(hasText(it)).fetchSemanticsNode().boundsInRoot.top }
        val more = fixture.context.resources.getQuantityString(R.plurals.more_birthdays, 2, 2)

        val restoration = StateRestorationTester(compose)
        restoration.setContent { ClearDaysTheme { AppNavigation(null, {}, fixture) } }
        compose.waitFor("Nah")
        assertEquals(listOf("Nah", "Eigener", "April"), shown())

        compose.onNode(hasText(more) and hasClickAction()).performClick()
        compose.waitFor("Juni")
        compose.waitForIdle()
        assertEquals(names, shown())
        compose.onNodeWithText(more).assertDoesNotExist()

        restoration.emulateSavedInstanceStateRestore()
        compose.waitFor("Juni")
        assertEquals(names, shown())
    }

    @Test
    fun onlyDistantBirthdaysStillHaveTheirHeading() {
        fixture.addContact("Juni", EventDate(1, 6, null))
        show()
        compose.waitFor(fixture.context.resources.getQuantityString(R.plurals.more_birthdays, 1, 1))
        assertEquals(listOf(R.string.app_name, R.string.later).map { fixture.text(it) }, headings())
    }

    @Test
    fun aRowIsOneSentenceWithNameNumberAndDate() {
        fixture.addExamples()
        show()
        compose.waitFor("Mama")

        val mama = rowTexts("Mama")
        assertEquals("Mama", mama.first())
        assertTrue("$mama", days(53) in mama)
        assertTrue("$mama", mama.any { "2027" in it && fixture.text(R.string.turns, 60) in it })

        val since = rowTexts("Nichtraucher")
        assertTrue("$since", days(296) in since)
        assertTrue("$since", since.any { "2026" in it })

        val wedding = rowTexts("Hochzeitstag")
        assertTrue("$wedding", fixture.text(R.string.today) in wedding)
        assertTrue("$wedding", wedding.any { fixture.context.resources.getQuantityString(R.plurals.years, 8, 8) in it })
    }

    @Test
    fun withoutEventsThereIsAWayToAddOne() {
        show()
        compose.waitFor(fixture.text(R.string.no_events))
        compose.onNodeWithText(fixture.text(R.string.add_event)).assertIsDisplayed()
    }

    @Test
    fun theMenuLeadsToArchiveAndSettings() {
        show()
        compose.waitFor(fixture.text(R.string.no_events))

        compose.onNodeWithContentDescription(fixture.text(R.string.more_options)).performClick()

        compose.onNodeWithText(fixture.text(R.string.archive)).assertIsDisplayed()
        compose.onNodeWithText(fixture.text(R.string.settings)).assertIsDisplayed()
    }

    @Test
    fun theNextDayCountsAnew() {
        fixture.addExamples()
        show()
        compose.waitFor(days(53))

        fixture.now = fixture.at("2026-12-23T00:00")
        fixture.today.refresh()

        compose.waitFor(days(52))
    }

    @Test
    fun undoBringsBackWhatWasDeleted() {
        val event = fixture.add(EventType.COUNTDOWN, "Heiligabend", EventDate(24, 12, 2026))
        show()
        compose.waitFor("Heiligabend")

        runBlocking { fixture.repository.delete(event.id) }
        fixture.undo.offer(UndoKind.DELETED, event)
        compose.waitFor(fixture.text(R.string.undo))
        compose.onNodeWithText(fixture.text(R.string.undo)).performClick()

        compose.waitFor(hasText("Heiligabend") and hasClickAction())
        assertEquals(listOf<Event>(event), runBlocking { fixture.repository.events.first() })
        compose.waitFor(hasText(fixture.text(R.string.undo)), there = false)
    }

    @Test
    fun longNameKeepsTheNumber() {
        fixture.add(EventType.BIRTHDAY, "Donaudampfschiff ".repeat(12).take(200), EventDate(13, 2, 1967))
        compose.setContent {
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.ForcedSize(DpSize(320.dp, 640.dp)) then
                    DeviceConfigurationOverride.FontScale(2f),
            ) { ClearDaysTheme { AppNavigation(null, {}, fixture) } }
        }
        compose.waitFor(days(53))

        val number = compose.onNodeWithText(days(53), useUnmergedTree = true)
        number.performScrollTo().assertIsDisplayed()
        val bounds = number.getUnclippedBoundsInRoot()
        assertTrue("$bounds", bounds.left >= 0.dp && bounds.right <= 320.dp)
        val layouts = mutableListOf<TextLayoutResult>()
        number.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        assertTrue("${layout.getLineRight(0)} of ${layout.size}", layout.getLineRight(0) <= layout.size.width)
        assertEquals(1, layout.lineCount)
    }
}
