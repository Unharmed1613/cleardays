package eu.cleardays.app.widget

import android.Manifest
import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleardays.app.App
import eu.cleardays.app.R
import eu.cleardays.app.core.Event
import eu.cleardays.app.core.EventDate
import eu.cleardays.app.core.EventType
import eu.cleardays.app.ui.waitFor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val HOST = 4711

/** With the app's own storage, as a home screen starts it. Everything added here is removed again. */
@RunWith(AndroidJUnit4::class)
class WidgetSetupActivityTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext.applicationContext as App
    private val host = AppWidgetHost(app, HOST)
    private val name = "Widget test ${System.nanoTime()}"
    private val event = runBlocking {
        val event = Event(
            type = EventType.DAYS_SINCE, name = name, date = EventDate(1, 3, 2020), colorKey = "blue", symbolKey = "star",
        )
        event.copy(id = app.repository.save(event))
    }

    @After
    fun tearDown() = runBlocking {
        host.deleteHost()
        app.repository.delete(event.id)
        app.settings.removeWidgets(app.settings.widgetEvents.first().filterValues { it == event.id || it == NO_EVENT }.keys)
    }

    /** A widget that is really there, held by the test in place of a home screen. */
    private fun placeWidget(): Int {
        val id = host.allocateAppWidgetId()
        val automation = instrumentation.uiAutomation
        automation.adoptShellPermissionIdentity(Manifest.permission.BIND_APPWIDGET)
        try {
            val bound = AppWidgetManager.getInstance(app).bindAppWidgetIdIfAllowed(id, ComponentName(app, EventWidget::class.java))
            assertTrue("bound", bound)
        } finally {
            automation.dropShellPermissionIdentity()
        }
        return id
    }

    private fun launch(widgetId: Int): ActivityScenario<WidgetSetupActivity> = ActivityScenario.launchActivityForResult(
        Intent(app, WidgetSetupActivity::class.java)
            .setAction(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId),
    )

    private fun chosen(widgetId: Int): Long? = runBlocking { app.settings.widgetEvents.first()[widgetId] }

    @Test
    fun anIdThatIsNoWidgetOfTheAppClosesAtOnce() {
        val unused = host.allocateAppWidgetId()
        for (id in listOf(AppWidgetManager.INVALID_APPWIDGET_ID, unused)) {
            launch(id).use { assertEquals(Activity.RESULT_CANCELED, it.result.resultCode) }
        }
    }

    @Test
    fun choosingReportsTheWidget() {
        val id = placeWidget()
        launch(id).use { scenario ->
            compose.waitFor(name)
            compose.onNode(hasText(name) and hasClickAction()).performScrollTo().performClick()

            assertEquals(Activity.RESULT_OK, scenario.result.resultCode)
            assertEquals(id, scenario.result.resultData.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0))
            assertEquals(event.id, chosen(id))
        }
    }

    @Test
    fun leavingKeepsTheOldChoice() {
        val id = placeWidget()
        val back = hasContentDescription(app.getString(R.string.back))
        launch(id).use { scenario ->
            compose.waitFor(back)
            compose.onNode(back).performClick()
            assertEquals(Activity.RESULT_CANCELED, scenario.result.resultCode)
        }
        assertNull(chosen(id))

        runBlocking { app.settings.setWidgetEvent(id, NO_EVENT) }
        launch(id).use { scenario ->
            compose.waitFor(back)
            compose.onNode(back).performClick()
            assertEquals(Activity.RESULT_CANCELED, scenario.result.resultCode)
        }
        assertEquals(NO_EVENT, chosen(id))
    }

    /** Home screens keep a placeholder in its place until the widget says that it is restored. */
    @Test
    fun aRestoredWidgetIsReadyAgain() {
        val (known, unknown) = placeWidget() to placeWidget()
        val (old, oldUnknown) = 900_001 to 900_002
        runBlocking { app.settings.setWidgetEvent(old, event.id) }
        fun ready(id: Int) = AppWidgetManager.getInstance(app).getAppWidgetOptions(id)
            .getBoolean(AppWidgetManager.OPTION_APPWIDGET_RESTORE_COMPLETED)

        instrumentation.runOnMainSync {
            EventWidget().onRestored(app, intArrayOf(old, oldUnknown), intArrayOf(known, unknown))
        }

        compose.waitUntil(10_000) { chosen(known) == event.id }
        assertNull(chosen(old))
        compose.waitUntil(10_000) { ready(known) }
        // Without an event the home screen is right to ask for one.
        assertEquals(false, ready(unknown))
    }

    @Test
    fun aRemovedWidgetIsForgotten() {
        val id = placeWidget()
        runBlocking { app.settings.setWidgetEvent(id, event.id) }

        host.deleteAppWidgetId(id)

        compose.waitUntil(10_000) { chosen(id) == null }
    }

    private companion object {
        /** An event that is not there. */
        const val NO_EVENT = -1L
    }
}
