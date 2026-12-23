package eu.cleardays.app.reminders

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleardays.app.App
import eu.cleardays.app.core.DueReminder
import eu.cleardays.app.core.Event
import eu.cleardays.app.core.EventDate
import eu.cleardays.app.core.EventType
import eu.cleardays.app.data.EventRepository
import eu.cleardays.app.data.EventsDb
import eu.cleardays.app.data.Settings
import eu.cleardays.app.ui.reminderText
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The clock stands at 7:00 on 24 December 2026; reminders come at 9:00. */
@RunWith(AndroidJUnit4::class)
class RemindersTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val file = File(context.cacheDir, "test-${UUID.randomUUID()}.preferences_pb")
    private val today = LocalDate.of(2026, 12, 24)

    private var now = at("07:00")
    private val alarms = mutableListOf<Instant?>()

    private class CountingNotifier(context: Context) : Notifier(context) {
        val shown = mutableListOf<Long>()

        override fun show(due: DueReminder, now: ZonedDateTime) {
            synchronized(shown) { shown += due.event.id }
            super.show(due, now)
        }
    }

    private val notifier = CountingNotifier(context)
    private lateinit var db: EventsDb
    private lateinit var settings: Settings
    private lateinit var repository: EventRepository
    private lateinit var reminders: Reminders

    @Before
    fun setUp() = runBlocking {
        val permission = Manifest.permission.POST_NOTIFICATIONS
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED
        ) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, permission)
        }
        // The app plans its own reminders when the process starts; that must be over first, or it
        // removes what a test is showing.
        (context.applicationContext as App).scope.coroutineContext.job.children.toList().joinAll()
        manager.cancelAll()

        db = Room.inMemoryDatabaseBuilder(context, EventsDb::class.java).build()
        settings = Settings(PreferenceDataStoreFactory.create(scope = scope) { file })
        repository = EventRepository(db, onChanged = { reminders.refresh() })
        reminders = Reminders(repository, settings, notifier, { alarms += it }, { now })
    }

    @After
    fun tearDown() {
        manager.cancelAll()
        if (::db.isInitialized) db.close()
        scope.cancel()
        file.delete()
    }

    private fun at(time: String) =
        ZonedDateTime.of(LocalDateTime.of(LocalDate.of(2026, 12, 24), LocalTime.parse(time)), ZoneId.of("Europe/Berlin"))

    private suspend fun add(name: String = "Heiligabend", day: Int = 24, reminders: Set<Int> = setOf(0)): Event {
        val event = Event(
            type = EventType.COUNTDOWN, name = name, date = EventDate(day, 12, 2026),
            reminders = reminders, colorKey = "blue", symbolKey = "flag",
        )
        return event.copy(id = repository.save(event))
    }

    private suspend fun refreshAt(time: String) {
        now = at(time)
        reminders.refresh()
    }

    private fun active() = manager.activeNotifications.filter { it.tag == "event" }

    /** Posting and removing take effect a moment after the call. */
    private fun await(what: String, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (!condition() && SystemClock.uptimeMillis() < deadline) SystemClock.sleep(50)
        assertTrue(what, condition())
    }

    private fun awaitEvents(vararg events: Event) = await("notifications for ${events.map { it.name }}") {
        active().map { it.id.toLong() }.toSet() == events.map { it.id }.toSet()
    }

    private fun Notification.title() = extras.getCharSequence(Notification.EXTRA_TITLE).toString()

    @Test
    fun theAlarmIsSetForTheNextReminder() = runBlocking {
        add("New Year's Eve", day = 31)
        add()
        assertEquals(at("09:00").toInstant(), alarms.last())

        refreshAt("09:00")
        assertEquals(at("09:00").plusDays(7).toInstant(), alarms.last())
    }

    @Test
    fun withoutRemindersTheAlarmIsCancelled() = runBlocking {
        add(reminders = emptySet())
        assertEquals(listOf<Instant?>(null), alarms)
    }

    @Test
    fun twoRefreshesAtOnceShowOneNotification() = runBlocking {
        val event = add()
        now = at("09:00")

        coroutineScope { repeat(2) { launch(Dispatchers.Default) { reminders.refresh() } } }
        reminders.refresh()

        assertEquals(listOf(event.id), notifier.shown)
        awaitEvents(event)
    }

    @Test
    fun twoEventsGiveTwoNotifications() = runBlocking {
        val first = add()
        val second = add("Mama")

        refreshAt("09:00")

        awaitEvents(first, second)
        val (a, b) = active().map { it.notification.contentIntent }
        assertNotEquals(a, b)
    }

    @Test
    fun aNotificationSaysWhatIsDueAndHidesItOnTheLockScreen() = runBlocking {
        val event = add(day = 27, reminders = setOf(3))

        refreshAt("09:00")

        awaitEvents(event)
        val notification = active().single().notification
        assertEquals(reminderText(context.resources, DueReminder(event, 3), today), notification.title())
        assertEquals(Notification.VISIBILITY_PRIVATE, notification.visibility)
        assertFalse("Heiligabend" in notification.publicVersion.title())
        assertEquals(15 * 60 * 60 * 1000L, notification.timeoutAfter)
    }

    @Test
    fun deletingRemovesTheNotification() = runBlocking {
        val event = add()
        refreshAt("09:00")
        awaitEvents(event)

        repository.delete(event.id)

        awaitEvents()
    }

    @Test
    fun renamingRenamesTheNotificationWithoutShowingItAnew() = runBlocking {
        val event = add()
        refreshAt("09:00")
        awaitEvents(event)

        val renamed = event.copy(name = "Weihnachten")
        repository.save(renamed)

        val title = reminderText(context.resources, DueReminder(renamed, 0), today)
        await(title) { active().singleOrNull()?.notification?.title() == title }
        assertEquals(listOf(event.id), notifier.shown)
    }

    @Test
    fun birthdaysCanBeSwitchedOff() = runBlocking {
        settings.setBirthdayReminders(false)
        val birthday = Event(
            type = EventType.BIRTHDAY, name = "Mama", date = EventDate(24, 12, null),
            colorKey = "pink", symbolKey = "cake",
        )
        repository.save(birthday)
        assertEquals(null, alarms.last())
    }

    @Test
    fun aChannelThatIsSwitchedOffCountsAsNotAllowed() {
        assertTrue(NotificationAccess.allowed(context))
        // A channel of its own: the user's choice for the real one must stay untouched.
        val channel = NotificationChannel("test-off", "Test", NotificationManager.IMPORTANCE_NONE)
        manager.createNotificationChannel(channel)
        try {
            assertFalse(NotificationAccess.allowed(context, channel.id))
        } finally {
            manager.deleteNotificationChannel(channel.id)
        }
    }
}
