package eu.cleardays.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleardays.app.R
import eu.cleardays.app.core.ContactState
import eu.cleardays.app.core.EventDate
import eu.cleardays.app.core.EventType
import eu.cleardays.app.ui.settings.SettingsViewModel
import eu.cleardays.app.ui.theme.ClearDaysTheme
import java.time.LocalTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The clock stands at noon on 22 December 2026; reminders come at 9:00. */
@RunWith(AndroidJUnit4::class)
class SettingsScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val fixture = Fixture()

    @After
    fun tearDown() = fixture.close()

    private fun open() {
        compose.setContent { ClearDaysTheme { AppNavigation(null, {}, fixture) } }
        compose.waitFor(fixture.text(R.string.app_name))
        compose.onNodeWithContentDescription(fixture.text(R.string.more_options)).performClick()
        compose.onNodeWithText(fixture.text(R.string.settings)).performClick()
        compose.waitFor(fixture.text(R.string.reminder_time))
    }

    @Test
    fun theTimeShowsAndCanBeChanged() {
        open()
        compose.waitFor(timeText(compose.activity, LocalTime.of(9, 0)))
        compose.onNodeWithText(fixture.text(R.string.reminder_time)).performClick()
        compose.waitFor(fixture.text(R.string.ok))
        compose.onNodeWithText(fixture.text(R.string.cancel)).performClick()
        compose.waitFor(hasText(fixture.text(R.string.ok)), there = false)
        assertEquals(LocalTime.of(9, 0), runBlocking { fixture.settings.reminderTime.first() })
    }

    @Test
    fun anotherTimePlansAnew() {
        fixture.add(EventType.COUNTDOWN, "Heiligabend", EventDate(24, 12, 2026))
        assertEquals(fixture.at("2026-12-24T09:00").toInstant(), fixture.alarm)
        val model = SettingsViewModel(fixture.settings, fixture.reminders, fixture.contacts, fixture.repository)

        InstrumentationRegistry.getInstrumentation().runOnMainSync { model.setReminderTime(LocalTime.of(18, 30)) }

        compose.waitUntil(5_000) { fixture.alarm == fixture.at("2026-12-24T18:30").toInstant() }
    }

    @Test
    fun birthdayRemindersCanBeSwitchedOff() {
        fixture.add(EventType.BIRTHDAY, "Mama", EventDate(13, 2, null))
        open()
        val switch = compose.onNode(hasText(fixture.text(R.string.birthday_reminders)) and isToggleable())
        compose.waitUntil(5_000) { fixture.alarm != null }
        switch.assertIsOn().performClick()

        compose.waitUntil(5_000) { fixture.alarm == null }
        switch.assertIsOff()
        assertEquals(false, runBlocking { fixture.settings.birthdayReminders.first() })
    }

    private val contactsSwitch
        get() = compose.onNode(hasText(fixture.text(R.string.contact_birthdays)) and isToggleable())

    private fun names() = runBlocking { fixture.repository.events.first() }.map { it.name }

    @Test
    fun birthdaysFromContactsComeAndGo() {
        fixture.phone.rows = listOf(row("Mama", "1967-02-13"), row("Opa", "13.2.", 6))
        open()
        contactsSwitch.assertIsOff().performClick()
        compose.waitUntil(5_000) { names() == listOf("Mama") }
        contactsSwitch.assertIsOn()
        compose.waitFor(fixture.context.resources.getQuantityString(R.plurals.unreadable_birthdays, 1, 1))

        contactsSwitch.performClick()
        compose.waitUntil(5_000) { names().isEmpty() }
        contactsSwitch.assertIsOff()
        compose.onNodeWithText(fixture.text(R.string.contacts_off)).assertDoesNotExist()
    }

    @Test
    fun withoutThePermissionAHintSaysSo() {
        runBlocking { fixture.contacts.setOn(true) }
        fixture.phone.allowed = false
        open()
        compose.waitFor(fixture.text(R.string.contacts_off))
        compose.onNodeWithText(fixture.text(R.string.turn_on)).assertExists()
    }

    @Test
    fun hiddenBirthdaysComeBack() {
        fixture.phone.rows = listOf(row("Mama", "1967-02-13"))
        open()
        val hiddenRow = hasText(fixture.text(R.string.hidden_birthdays)) and hasClickAction()
        compose.onNode(hiddenRow).assertDoesNotExist()
        runBlocking {
            fixture.contacts.setOn(true)
            fixture.repository.setContactState(fixture.repository.events.first().single().id, ContactState.HIDDEN)
        }
        compose.waitFor(hiddenRow)
        compose.onNode(hiddenRow).performClick()

        compose.waitFor("Mama")
        compose.onNodeWithText(fixture.text(R.string.show)).performClick()

        compose.waitUntil(5_000) { names() == listOf("Mama") }
        compose.waitFor(fixture.text(R.string.reminder_time))
        compose.waitFor(hiddenRow, there = false)
    }

    @Test
    fun theHintGoesWhenNotificationsAreAllowed() {
        fixture.notificationsAllowed = false
        open()
        compose.waitFor(fixture.text(R.string.notifications_off))

        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        fixture.notificationsAllowed = true
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)

        compose.waitFor(hasText(fixture.text(R.string.notifications_off)), there = false)
    }

    @Test
    fun theMenuOpensTheInfoPage() {
        compose.setContent { ClearDaysTheme { AppNavigation(null, {}, fixture) } }
        compose.waitFor(fixture.text(R.string.app_name))
        compose.onNodeWithContentDescription(fixture.text(R.string.more_options)).performClick()
        compose.onNodeWithText(fixture.text(R.string.info_page_title)).performClick()
        val installed = fixture.context.run { packageManager.getPackageInfo(packageName, 0).versionName!! }
        compose.waitFor(fixture.text(R.string.info_page_version, installed))
        compose.onNodeWithText(fixture.text(R.string.info_page_libraries)).performScrollTo().performClick()
        compose.waitFor(fixture.text(R.string.info_page_license_texts))
        compose.onNodeWithContentDescription(fixture.text(R.string.info_page_back)).performClick()
        compose.waitFor(fixture.text(R.string.info_page_version, installed))
    }
}
