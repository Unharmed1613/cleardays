package eu.cleardays.app.ui

import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import eu.cleardays.app.R
import eu.cleardays.app.ui.theme.ClearDaysTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WelcomeScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val fixture = Fixture(welcomeDone = false)

    @After
    fun tearDown() = fixture.close()

    private fun show() = compose.setContent { ClearDaysTheme { AppNavigation(null, {}, fixture) } }

    private fun leaveWith(button: Int) {
        compose.onNodeWithText(fixture.text(button)).performClick()
        compose.waitFor(fixture.text(R.string.no_events))
        assertEquals(true, runBlocking { fixture.settings.welcomeDone.first() })
    }

    @Test
    fun withoutThePermissionItCanBeSkipped() {
        fixture.notificationsAllowed = false
        show()
        compose.waitFor(fixture.text(R.string.welcome_title))
        compose.waitFor(fixture.text(R.string.contacts_why))
        assertEquals(2, compose.onAllNodesWithText(fixture.text(R.string.allow)).fetchSemanticsNodes().size)
        compose.onNode(hasContentDescription(fixture.text(R.string.allowed))).assertDoesNotExist()
        leaveWith(R.string.skip)
        assertEquals(false, runBlocking { fixture.settings.contactBirthdays.first() })
    }

    @Test
    fun allowingBringsTicksAndBirthdays() {
        fixture.phone.rows = listOf(row("Mama", "1967-02-13"))
        show()
        compose.waitFor(fixture.text(R.string.welcome_title))
        compose.onNodeWithContentDescription(fixture.text(R.string.allowed)).assertIsDisplayed()
        compose.onNodeWithText(fixture.text(R.string.skip)).assertExists()

        // The permission is there already, so nothing asks for it.
        compose.onNodeWithText(fixture.text(R.string.allow)).performClick()

        compose.waitUntil(5_000) { runBlocking { fixture.repository.events.first() }.map { it.name } == listOf("Mama") }
        compose.waitFor(fixture.text(R.string.done))
        compose.onNodeWithText(fixture.text(R.string.allow)).assertDoesNotExist()
        compose.onNodeWithText(fixture.text(R.string.done)).performClick()
        // Mama's birthday is more than 30 days away, so the list folds it in.
        compose.waitFor(fixture.context.resources.getQuantityString(R.plurals.more_birthdays, 1, 1))
    }

    @Test
    fun birthdayRemindersCanBeSwitchedOff() {
        show()
        compose.waitFor(fixture.text(R.string.birthday_reminders))
        val switch = compose.onNode(hasText(fixture.text(R.string.birthday_reminders)) and isToggleable())
        switch.performScrollTo().assertIsOn().performClick()
        compose.waitUntil(5_000) { !runBlocking { fixture.settings.birthdayReminders.first() } }
        switch.assertIsOff()
    }

    @Test
    fun itComesOnlyOnce() {
        runBlocking { fixture.settings.setWelcomeDone() }
        show()
        compose.waitFor(fixture.text(R.string.no_events))
        compose.onNode(hasText(fixture.text(R.string.welcome_title))).assertDoesNotExist()
    }

    @Test
    fun largeTextHasTheButtonBelow() {
        runBlocking { fixture.contacts.setOn(true) }
        fixture.notificationsAllowed = false
        compose.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.FontScale(2f)) {
                ClearDaysTheme { AppNavigation(null, {}, fixture) }
            }
        }
        compose.waitFor(fixture.text(R.string.welcome_title))
        val purpose = compose.onNodeWithText(fixture.text(R.string.notifications_why)).getUnclippedBoundsInRoot()
        val button = compose.onNodeWithText(fixture.text(R.string.allow)).getUnclippedBoundsInRoot()
        assertTrue("$purpose $button", button.top >= purpose.bottom)
    }
}
