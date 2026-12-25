package eu.cleardays.app.ui

import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleardays.app.Services
import eu.cleardays.app.backup.Backups
import eu.cleardays.app.backup.CloudBackup
import eu.cleardays.app.backup.CloudKeys
import eu.cleardays.app.backup.GoogleAccess
import eu.cleardays.app.backup.Http
import eu.cleardays.app.backup.SecretStore
import eu.cleardays.app.core.DueReminder
import eu.cleardays.app.core.Event
import eu.cleardays.app.core.EventDate
import eu.cleardays.app.core.EventType
import eu.cleardays.app.data.EventRepository
import eu.cleardays.app.data.EventsDb
import eu.cleardays.app.data.Settings
import eu.cleardays.app.data.Today
import eu.cleardays.app.reminders.Notifier
import eu.cleardays.app.reminders.Reminders
import eu.cleardays.app.widget.WidgetHost
import eu.cleardays.app.widget.Widgets
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Optional
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking

/** Storage of its own for one test, with a clock that stands still at noon on 22 December 2026. */
class Fixture(welcomeDone: Boolean = true) : Services, AutoCloseable {
    val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    var now: ZonedDateTime = at("2026-12-22T12:00")

    override val scope = CoroutineScope(Dispatchers.IO + Job())
    private val file = File(context.cacheDir, "test-${UUID.randomUUID()}.preferences_pb")
    private val db = Room.inMemoryDatabaseBuilder(context, EventsDb::class.java).build()
    override val settings = Settings(PreferenceDataStoreFactory.create(scope = scope) { file })
    override val repository: EventRepository = EventRepository(db, onChanged = {
        reminders.refresh()
        widgets.refresh()
    })
    override val today = Today { now }

    /** The last alarm that was set. */
    @Volatile
    var alarm: Instant? = null
        private set

    private val silent = object : Notifier(context) {
        override fun show(due: DueReminder, now: ZonedDateTime) {}
    }
    override val reminders = Reminders(repository, settings, silent, { alarm = it }, { now })
    override val undo = Undo(repository)

    /** The widgets on the home screen, and what each of them shows. */
    val widgetIds = mutableSetOf<Int>()
    val shownInWidgets = ConcurrentHashMap<Int, Pair<Optional<Event>, LocalDate>>()

    /** The last alarm for the next day. */
    @Volatile
    var nextDay: Instant? = null
        private set

    private val host = object : WidgetHost {
        override fun widgetIds(): Set<Int> = widgetIds.toSet()

        override fun show(widgetId: Int, event: Event?, today: LocalDate) {
            shownInWidgets[widgetId] = Optional.ofNullable(event) to today
        }
    }
    override val widgets = Widgets(repository, settings, host, { nextDay = it }, { now })

    override val backups = Backups(repository, settings) { now }

    /** The service answers with this; without it, there is no network. The real ones are never asked. */
    @Volatile
    var service: Http? = null
    private val secrets = object : SecretStore {
        @Volatile
        private var text: String? = null
        override fun read() = text
        override fun write(text: String) {
            this.text = text
        }
    }
    private val noGoogle = object : GoogleAccess {
        override val available = false
        override fun authorize(account: String?) = error("not available")
        override fun answer(data: Intent?) = error("not available")
        override fun forget(token: String) = error("not available")
    }
    override val cloud = CloudBackup(
        backups, secrets, CloudKeys(dropboxKey = "key"), noGoogle, "eu.cleardays.test",
        http = { service?.send(it) ?: throw IOException("offline") }, schedule = {}, now = { now },
    )

    @Volatile
    override var notificationsAllowed = true

    init {
        if (welcomeDone) runBlocking { settings.setWelcomeDone() }
    }

    override fun close() {
        db.close()
        scope.cancel()
        file.delete()
    }

    fun at(text: String): ZonedDateTime = ZonedDateTime.of(LocalDateTime.parse(text), ZoneId.of("Europe/Berlin"))

    fun add(type: EventType, name: String, date: EventDate, change: Event.() -> Event = { this }): Event {
        val (color, symbol) = defaultLook(type)
        val event = Event(type = type, name = name, date = date, colorKey = color.key, symbolKey = symbol.key).change()
        return event.copy(id = runBlocking { repository.save(event) })
    }

    /** One event for each section, as in the picture of the design. */
    fun addExamples() {
        add(EventType.ANNIVERSARY, "Hochzeitstag", EventDate(22, 12, 2018))
        add(EventType.COUNTDOWN, "Heiligabend", EventDate(24, 12, 2026))
        add(EventType.BIRTHDAY, "Mama", EventDate(13, 2, 1967))
        add(EventType.DAYS_SINCE, "Nichtraucher", EventDate(1, 3, 2026))
    }

    fun text(id: Int, vararg args: Any): String = context.getString(id, *args)
}

fun ComposeTestRule.waitFor(matcher: SemanticsMatcher, there: Boolean = true) = waitUntil(5_000) {
    onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() == there
}

fun ComposeTestRule.waitFor(text: String) = waitFor(hasText(text, substring = true))
