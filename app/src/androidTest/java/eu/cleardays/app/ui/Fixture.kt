package eu.cleardays.app.ui

import android.content.Context
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleardays.app.Services
import eu.cleardays.app.core.DueReminder
import eu.cleardays.app.data.EventRepository
import eu.cleardays.app.data.EventsDb
import eu.cleardays.app.data.Settings
import eu.cleardays.app.data.Today
import eu.cleardays.app.reminders.Notifier
import eu.cleardays.app.reminders.Reminders
import java.io.File
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel

/** Storage of its own for one test, with a clock that stands still at noon on 22 December 2026. */
class Fixture : Services, AutoCloseable {
    val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    var now: ZonedDateTime = at("2026-12-22T12:00")

    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val file = File(context.cacheDir, "test-${UUID.randomUUID()}.preferences_pb")
    private val db = Room.inMemoryDatabaseBuilder(context, EventsDb::class.java).build()
    override val settings = Settings(PreferenceDataStoreFactory.create(scope = scope) { file })
    override val repository: EventRepository = EventRepository(db, onChanged = { reminders.refresh() })
    override val today = Today { now }

    /** The last alarm that was set. */
    @Volatile
    var alarm: Instant? = null
        private set

    private val silent = object : Notifier(context) {
        override fun show(due: DueReminder, now: ZonedDateTime) {}
    }
    override val reminders = Reminders(repository, settings, silent, { alarm = it }, { now })

    override fun close() {
        db.close()
        scope.cancel()
        file.delete()
    }

    fun at(text: String): ZonedDateTime = ZonedDateTime.of(LocalDateTime.parse(text), ZoneId.of("Europe/Berlin"))

    fun text(id: Int, vararg args: Any): String = context.getString(id, *args)
}

fun ComposeTestRule.waitFor(matcher: SemanticsMatcher, there: Boolean = true) = waitUntil(5_000) {
    onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() == there
}

fun ComposeTestRule.waitFor(text: String) = waitFor(hasText(text, substring = true))
