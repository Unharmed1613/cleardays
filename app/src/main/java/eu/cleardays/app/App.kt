package eu.cleardays.app

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import eu.cleardays.app.data.EventRepository
import eu.cleardays.app.data.EventsDb
import eu.cleardays.app.data.Settings
import eu.cleardays.app.data.Today
import eu.cleardays.app.data.replaceDamagedSettings
import java.time.ZonedDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

private val Context.settingsStore by preferencesDataStore("settings", corruptionHandler = replaceDamagedSettings)

/** What the screens work with; tests bring their own. */
interface Services {
    val repository: EventRepository
    val settings: Settings
    val today: Today
}

class App : Application(), Services {
    /** For work that no screen and no receiver owns. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val settings by lazy { Settings(settingsStore) }

    override val repository by lazy {
        val db = Room.databaseBuilder(this, EventsDb::class.java, "events.db").build()
        EventRepository(db, onChanged = {})
    }

    override val today by lazy { Today(::now) }

    // Read anew each time, so that a new time zone counts at once.
    fun now(): ZonedDateTime = ZonedDateTime.now()
}
