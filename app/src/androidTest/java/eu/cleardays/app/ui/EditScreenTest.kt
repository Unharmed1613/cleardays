package eu.cleardays.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleardays.app.R
import eu.cleardays.app.core.ContactLink
import eu.cleardays.app.core.ContactState
import eu.cleardays.app.core.CountUnit
import eu.cleardays.app.core.Event
import eu.cleardays.app.core.EventDate
import eu.cleardays.app.core.EventType
import eu.cleardays.app.ui.edit.EditViewModel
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
class EditScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val fixture = Fixture()
    private val christmasEve = EventDate(24, 12, 2026)

    @After
    fun tearDown() = fixture.close()

    private fun text(id: Int, vararg args: Any) = fixture.text(id, *args)

    private fun stored() = runBlocking { fixture.repository.events.first() }

    private fun openNew(fontScale: Float? = null) {
        compose.setContent {
            val scale = fontScale ?: LocalDensity.current.fontScale
            DeviceConfigurationOverride(DeviceConfigurationOverride.FontScale(scale)) {
                ClearDaysTheme { AppNavigation(null, {}, fixture) }
            }
        }
        compose.waitFor(text(R.string.add_event))
        compose.onNodeWithText(text(R.string.add_event)).performClick()
        compose.waitFor(text(R.string.new_event))
    }

    private fun openStored(event: Event) {
        compose.setContent { ClearDaysTheme { AppNavigation(event.id, {}, fixture) } }
        compose.waitFor(text(R.string.edit))
        compose.onNodeWithText(text(R.string.edit)).performClick()
        compose.waitFor(text(R.string.edit_event))
    }

    private fun choose(type: Int) =
        compose.onNode(hasText(text(type)) and isSelectable()).performScrollTo().performClick()

    private fun field(label: Int) = compose.onNode(hasText(text(label)) and hasSetTextAction())

    private fun save() = compose.onNodeWithText(text(R.string.save)).performClick()

    @Test
    fun eachTypeHasItsFields() {
        openNew()
        val fields = listOf(
            R.string.name, R.string.date, R.string.unit, R.string.count_first_day, R.string.carry_on_later,
            R.string.reminders, R.string.color, R.string.symbol, R.string.note,
        )
        val missing = mapOf(
            R.string.countdown to setOf(R.string.count_first_day),
            R.string.days_since to setOf(R.string.carry_on_later, R.string.reminders),
            R.string.birthday to setOf(R.string.count_first_day, R.string.carry_on_later),
            R.string.anniversary to setOf(R.string.count_first_day, R.string.carry_on_later),
        )
        for ((type, without) in missing) {
            choose(type)
            compose.waitForIdle()
            val shown = fields.filter { compose.onAllNodes(hasText(text(it))).fetchSemanticsNodes().isNotEmpty() }
            assertEquals(text(type), fields - without, shown)
        }
    }

    @Test
    fun aBirthdayWithoutItsYear() {
        openNew()
        choose(R.string.birthday)
        field(R.string.name).performTextInput("Mama")
        field(R.string.day).performTextInput("29")
        field(R.string.month).performTextInput("2")
        save()

        compose.waitFor(hasText("Mama") and hasClickAction())
        val event = stored().single()
        assertEquals(EventDate(29, 2, null), event.date)
        assertEquals(EventType.BIRTHDAY, event.type)
        assertEquals("pink" to "cake", event.colorKey to event.symbolKey)
    }

    @Test
    fun aPastDaySuggestsDaysSince() {
        val event = fixture.add(EventType.DAYS_SINCE, "Nichtraucher", EventDate(1, 3, 2026))
        openStored(event)
        choose(R.string.countdown)
        compose.waitFor(text(R.string.date_is_past))
        save()
        compose.waitForIdle()
        assertEquals(EventType.DAYS_SINCE, stored().single().type)

        compose.onNodeWithText(text(R.string.as_days_since)).performScrollTo().performClick()

        compose.onNode(hasText(text(R.string.days_since)) and isSelectable()).assertIsSelected()
        compose.waitFor(hasText(text(R.string.date_is_past)), there = false)
    }

    @Test
    fun savingWithoutNameAndDateSaysWhatIsMissing() {
        openNew()
        save()
        compose.waitFor(text(R.string.name_missing))
        compose.onNodeWithText(text(R.string.date_missing)).assertExists()
        assertEquals(emptyList<Event>(), stored())
    }

    @Test
    fun leavingAsksOnlyAfterChanges() {
        val event = fixture.add(EventType.COUNTDOWN, "Heiligabend", christmasEve)
        openStored(event)
        val back = { compose.onNodeWithContentDescription(text(R.string.back)).performClick() }

        back()
        compose.waitFor(hasText(text(R.string.edit)))
        compose.onNodeWithText(text(R.string.edit)).performClick()
        compose.waitFor(text(R.string.edit_event))

        field(R.string.name).performTextReplacement("Weihnachten")
        back()
        compose.waitFor(text(R.string.discard_question))
        compose.onNodeWithText(text(R.string.keep_editing)).performClick()
        compose.onNodeWithText("Weihnachten").assertIsDisplayed()

        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            compose.activity.onBackPressedDispatcher.onBackPressed()
        }
        compose.waitFor(text(R.string.discard_question))
        compose.onNodeWithText(text(R.string.discard)).performClick()
        compose.waitFor(hasText(text(R.string.edit)))
        assertEquals("Heiligabend", stored().single().name)
    }

    @Test
    fun tappingSaveTwiceAddsOneEvent() {
        openNew()
        choose(R.string.birthday)
        field(R.string.name).performTextInput("Mama")
        field(R.string.day).performTextInput("13")
        field(R.string.month).performTextInput("2")
        val save = compose.onNodeWithText(text(R.string.save))
        compose.mainClock.autoAdvance = false
        save.performClick()
        runCatching { save.performClick() }
        compose.mainClock.autoAdvance = true

        compose.waitFor(hasText("Mama") and hasClickAction())
        assertEquals(1, stored().size)
    }

    @Test
    fun aDateIsPickedAndSaved() {
        // Large text on the device would bring a field to type in instead of the calendar.
        openNew(fontScale = 1f)
        field(R.string.name).performTextInput("Heute")
        compose.onNodeWithText(text(R.string.choose_date)).performScrollTo().performClick()
        compose.waitFor(text(R.string.ok))
        // The day in the calendar is read out in full, "Tuesday, December 22, 2026" with "Today" before it.
        compose.onNode(hasText("24", substring = true) and hasText("2026", substring = true) and hasClickAction())
            .performClick()
        compose.onNodeWithText(text(R.string.ok)).performClick()
        save()

        compose.waitFor(hasText("Heute") and hasClickAction() and hasText("24", substring = true))
        assertEquals(christmasEve, stored().single().date)
    }

    @Test
    fun editingKeepsTheRest() {
        val event = fixture.add(EventType.COUNTDOWN, "Heiligabend", christmasEve) {
            copy(unit = CountUnit.WEEKS, reminders = setOf(1), note = "Baum", colorKey = "gold", pinned = true)
        }
        openStored(event)
        compose.onNodeWithText(reminderChoiceText(fixture.context.resources, 7)).performScrollTo().performClick()
        save()

        compose.waitFor(hasText(text(R.string.edit)))
        assertEquals(event.copy(reminders = setOf(1, 7)), stored().single())
    }

    @Test
    fun aContactBirthdayKeepsNameAndDate() {
        val event = fixture.addContact("Mama", EventDate(13, 2, 1967))
        openStored(event)
        compose.waitFor(text(R.string.from_contacts))
        compose.onNodeWithText("Mama").assertExists()
        compose.onNodeWithText("1967", substring = true).assertExists()
        for (label in listOf(R.string.name, R.string.day, R.string.month, R.string.year_optional)) {
            field(label).assertDoesNotExist()
        }
        compose.onNode(hasText(text(R.string.countdown)) and isSelectable()).assertDoesNotExist()

        field(R.string.note).performScrollTo().performTextInput("Blumen")
        save()

        compose.waitFor(hasText(text(R.string.edit)))
        assertEquals(event.copy(note = "Blumen"), stored().single())
    }

    @Test
    fun aContactThatChangesMeanwhile() {
        fixture.phone.rows = listOf(row("Mama", "1967-02-13"))
        runBlocking { fixture.contacts.setOn(true) }
        openStored(stored().single())
        field(R.string.note).performScrollTo().performTextInput("Blumen")

        fixture.phone.rows = listOf(row("Mutti", "1968-02-14"))
        runBlocking { fixture.contacts.refresh() }
        save()

        compose.waitFor(hasText(text(R.string.edit)))
        with(stored().single()) { assertEquals(Triple("Mutti", EventDate(14, 2, 1968), "Blumen"), Triple(name, date, note)) }
    }

    @Test
    fun aBirthdayHiddenMeanwhileStaysHidden() {
        val event = fixture.addContact("Mama", EventDate(13, 2, 1967))
        openStored(event)
        field(R.string.note).performScrollTo().performTextInput("Blumen")
        runBlocking { fixture.repository.setContactState(event.id, ContactState.HIDDEN) }
        save()

        compose.waitFor(text(R.string.no_events))
        assertEquals(emptyList<Event>(), stored())
    }

    @Test
    fun turningTheDeviceKeepsTheInput() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent { ClearDaysTheme { AppNavigation(null, {}, fixture) } }
        compose.waitFor(text(R.string.add_event))
        compose.onNodeWithText(text(R.string.add_event)).performClick()
        choose(R.string.birthday)
        field(R.string.name).performTextInput("Mama")
        field(R.string.day).performTextInput("13")

        restoration.emulateSavedInstanceStateRestore()

        compose.onNodeWithText("Mama").assertExists()
        compose.onNodeWithText("13").assertExists()
    }

    @Test
    fun theInputOutlivesTheProcess() = InstrumentationRegistry.getInstrumentation().runOnMainSync {
        val saved = SavedStateHandle()
        val first = EditViewModel(fixture.repository, fixture.today, saved, 0) { true }
        first.edit {
            withType(EventType.BIRTHDAY).copy(
                name = "Mama", date = EventDate(13, 2, null), unit = CountUnit.YEARS, reminders = setOf(1, 7), note = "a\nb",
                pinned = true, contact = ContactLink(3, "key", own = true),
            )
        }
        val second = EditViewModel(fixture.repository, fixture.today, saved, 0) { true }
        assertEquals(first.draft, second.draft)
        assertTrue(second.draft.pinned)
        assertEquals(ContactLink(3, "key", own = true), second.draft.contact)
    }

    @Test
    fun colorsAndSymbolsHaveNames() {
        openNew()
        compose.onNode(hasContentDescription(text(R.string.color_green)) and isSelectable())
            .performScrollTo().performClick().assertIsSelected()
        compose.onNode(hasContentDescription(text(R.string.symbol_flight)) and isSelectable())
            .performScrollTo().performClick().assertIsSelected()
    }

    @Test
    fun largeTextHasTheBirthdayFieldsBelowEachOther() {
        openNew(fontScale = 2f)
        choose(R.string.birthday)
        val fields = listOf(R.string.day, R.string.month, R.string.year_optional)
            .map { field(it).getUnclippedBoundsInRoot() }.sortedBy { it.top }
        assertTrue("$fields", fields[1].top >= fields[0].bottom && fields[2].top >= fields[1].bottom)
    }

    @Test
    fun savingShowsWhatIsMissingEvenFromBelow() {
        openNew()
        compose.onNode(hasText(text(R.string.note)) and hasSetTextAction()).performScrollTo()
        compose.onNode(hasSetTextAction() and hasText(text(R.string.name))).assertIsNotDisplayed()
        save()
        compose.waitUntil(5_000) {
            compose.onNodeWithText(text(R.string.name_missing), useUnmergedTree = true).isDisplayed()
        }
    }

    @Test
    fun twoTappedNotificationsLeaveTheFormBelow() {
        val first = fixture.add(EventType.COUNTDOWN, "Heiligabend", christmasEve)
        val second = fixture.add(EventType.COUNTDOWN, "Silvester", EventDate(31, 12, 2026))
        var tapped by mutableStateOf<Long?>(null)
        compose.setContent { ClearDaysTheme { AppNavigation(tapped, { tapped = null }, fixture) } }
        val add = hasContentDescription(text(R.string.add_event))
        compose.waitFor(add)
        compose.onNode(add).performClick()
        compose.waitFor(text(R.string.new_event))
        field(R.string.name).performTextInput("Umzug")

        for (event in listOf(first, second)) {
            tapped = event.id
            compose.waitFor(hasText(event.name))
            compose.waitFor(text(R.string.edit))
            compose.waitForIdle()
        }

        compose.onNodeWithContentDescription(text(R.string.back)).performClick()
        compose.waitFor(text(R.string.new_event))
        compose.onNode(hasText("Umzug") and hasSetTextAction()).assertExists()
    }

    @Test
    fun theFormTakesBackTheOfferToUndo() {
        val event = fixture.add(EventType.COUNTDOWN, "Heiligabend", christmasEve)
        fixture.undo.offer(UndoKind.CARRIED_ON, event)
        openStored(event)
        compose.waitUntil(5_000) { fixture.undo.offer.value == null }

        fixture.undo.offer(UndoKind.DELETED, event.copy(id = 99))
        compose.waitForIdle()
        assertEquals(99L, fixture.undo.offer.value?.before?.id)
    }
}
