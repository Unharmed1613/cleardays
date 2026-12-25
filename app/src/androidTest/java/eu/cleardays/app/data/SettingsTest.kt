package eu.cleardays.app.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleardays.app.core.ReminderState
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val file = File(context.cacheDir, "test-${UUID.randomUUID()}.preferences_pb")
    private val settings by lazy {
        Settings(PreferenceDataStoreFactory.create(corruptionHandler = replaceDamagedSettings, scope = scope) { file })
    }

    @After
    fun tearDown() {
        scope.cancel()
        file.delete()
    }

    private suspend fun assertDefaults() {
        assertEquals(LocalTime.of(9, 0), settings.reminderTime.first())
        assertEquals(true, settings.birthdayReminders.first())
        assertEquals(false, settings.contactBirthdays.first())
        assertEquals(false, settings.welcomeDone.first())
        assertEquals(ReminderState(), settings.reminderState.first())
    }

    @Test
    fun defaults() = runBlocking { assertDefaults() }

    @Test
    fun whatIsSetIsKept() = runBlocking {
        settings.setReminderTime(LocalTime.of(18, 30))
        settings.setBirthdayReminders(false)
        settings.setContactBirthdays(true)
        settings.setWelcomeDone()

        assertEquals(LocalTime.of(18, 30), settings.reminderTime.first())
        assertEquals(false, settings.birthdayReminders.first())
        assertEquals(true, settings.contactBirthdays.first())
        assertEquals(true, settings.welcomeDone.first())
    }

    @Test
    fun theReminderStateIsKeptAndEmptied() = runBlocking {
        val state = ReminderState(
            plannedAt = LocalDateTime.of(2026, 12, 24, 9, 0),
            plannedIds = setOf(1, 20),
            shownOn = LocalDate.of(2026, 12, 22),
            shownIds = setOf(3),
        )
        settings.setReminderState(state)
        assertEquals(state, settings.reminderState.first())

        settings.setReminderState(ReminderState())
        assertEquals(ReminderState(), settings.reminderState.first())
    }

    @Test
    fun eachWidgetHasItsEvent() = runBlocking {
        assertEquals(emptyMap<Int, Long>(), settings.widgetEvents.first())

        settings.setWidgetEvent(1, 10)
        settings.setWidgetEvent(2, 20)
        settings.setWidgetEvent(1, 11)
        assertEquals(mapOf(1 to 11L, 2 to 20L), settings.widgetEvents.first())

        settings.removeWidgets(setOf(1, 5))
        assertEquals(mapOf(2 to 20L), settings.widgetEvents.first())
    }

    @Test
    fun renumberingWithOverlap() = runBlocking {
        settings.setWidgetEvent(1, 10)
        settings.setWidgetEvent(2, 20)
        settings.setWidgetEvent(7, 70)

        settings.renumberWidgets(from = intArrayOf(1, 2), to = intArrayOf(2, 3))

        assertEquals(mapOf(2 to 10L, 3 to 20L, 7 to 70L), settings.widgetEvents.first())
    }

    @Test
    fun aDamagedFileGivesTheDefaultsAndTakesNewValues() = runBlocking {
        file.writeText("not a settings file")

        assertDefaults()
        settings.setBirthdayReminders(false)
        assertEquals(false, settings.birthdayReminders.first())
    }

    @Test
    fun aRestoredInstallationIsWelcomedAgain() = runBlocking {
        val store = PreferenceDataStoreFactory.create(scope = scope) { file }
        val old = Settings(store, installedAt = 1)
        old.setWelcomeDone()
        old.setBirthdayReminders(false)

        val restored = Settings(store, installedAt = 2)
        assertEquals(false, restored.welcomeDone.first())
        assertEquals(false, restored.birthdayReminders.first())
        restored.setWelcomeDone()
        assertEquals(true, restored.welcomeDone.first())
    }
}
