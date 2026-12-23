package eu.cleardays.app.ui

import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
        compose.onNodeWithText(fixture.text(R.string.allow)).assertIsDisplayed()
        compose.onNode(hasContentDescription(fixture.text(R.string.allowed))).assertDoesNotExist()
        leaveWith(R.string.skip)
    }

    @Test
    fun withThePermissionItShowsATick() {
        show()
        compose.waitFor(fixture.text(R.string.welcome_title))
        compose.onNodeWithContentDescription(fixture.text(R.string.allowed)).assertIsDisplayed()
        compose.onNodeWithText(fixture.text(R.string.allow)).assertDoesNotExist()
        leaveWith(R.string.done)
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
