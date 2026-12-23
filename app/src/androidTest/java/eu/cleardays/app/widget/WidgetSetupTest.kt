package eu.cleardays.app.widget

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import eu.cleardays.app.R
import eu.cleardays.app.core.EventDate
import eu.cleardays.app.core.EventType
import eu.cleardays.app.ui.Fixture
import eu.cleardays.app.ui.list.ListViewModel
import eu.cleardays.app.ui.theme.ClearDaysTheme
import eu.cleardays.app.ui.waitFor
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The day is Tuesday, 22 December 2026. */
@RunWith(AndroidJUnit4::class)
class WidgetSetupTest {
    @get:Rule
    val compose = createComposeRule()

    private val fixture = Fixture()
    private val chosen = mutableListOf<Long>()
    private var added = 0

    @After
    fun tearDown() = fixture.close()

    private fun show() {
        val model = ListViewModel(fixture.repository, fixture.today)
        compose.setContent {
            ClearDaysTheme { WidgetSetupScreen(model, onChoose = { chosen += it }, onAdd = { added++ }, onCancel = {}) }
        }
    }

    @Test
    fun theChoiceShowsTheListWithoutTheArchive() {
        fixture.addExamples()
        fixture.add(EventType.COUNTDOWN, "Messe", EventDate(20, 12, 2026))
        fixture.add(EventType.COUNTDOWN, "Urlaub", EventDate(1, 5, 2027)) { copy(pinned = true) }
        show()
        compose.waitFor("Mama")

        val headings = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).fetchSemanticsNodes()
            .sortedBy { it.boundsInRoot.top }
            .map { node -> node.config[SemanticsProperties.Text].joinToString { it.text } }
        assertEquals(
            listOf(
                R.string.choose_event, R.string.pinned, R.string.today, R.string.this_week, R.string.later, R.string.days_since,
            ).map { fixture.text(it) },
            headings,
        )
        compose.onNodeWithText("Messe").assertDoesNotExist()
    }

    @Test
    fun aTapChooses() {
        val event = fixture.add(EventType.COUNTDOWN, "Heiligabend", EventDate(24, 12, 2026))
        fixture.add(EventType.BIRTHDAY, "Mama", EventDate(13, 2, 1967))
        show()
        compose.waitFor("Heiligabend")

        val row = compose.onNode(hasText("Heiligabend") and hasClickAction())
        row.performClick()
        row.performClick()
        compose.onNode(hasText("Mama") and hasClickAction()).performClick()

        assertEquals(listOf(event.id), chosen)
    }

    @Test
    fun withoutEventsThereIsAWayToAddOne() {
        show()
        compose.waitFor(fixture.text(R.string.no_events))
        compose.onNodeWithText(fixture.text(R.string.add_event)).performClick()
        assertEquals(1, added)
    }
}
