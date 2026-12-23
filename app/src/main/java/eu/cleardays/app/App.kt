package eu.cleardays.app

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import eu.cleardays.app.core.Event
import eu.cleardays.app.data.EventRepository
import eu.cleardays.app.data.EventsDb
import eu.cleardays.app.data.Settings
import eu.cleardays.app.data.Today
import eu.cleardays.app.data.replaceDamagedSettings
import eu.cleardays.app.reminders.NotificationAccess
import eu.cleardays.app.reminders.Notifier
import eu.cleardays.app.reminders.ReminderAlarm
import eu.cleardays.app.reminders.Reminders
import eu.cleardays.app.ui.Undo
import eu.cleardays.app.widget.WidgetHost
import eu.cleardays.app.widget.Widgets
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private val Context.settingsStore by preferencesDataStore("settings", corruptionHandler = replaceDamagedSettings)

/** What the screens work with; tests bring their own. */
interface Services {
    val repository: EventRepository
    val settings: Settings
    val today: Today
    val reminders: Reminders
    val undo: Undo
    val widgets: Widgets

    /** Read anew each time, as Android's settings can change it at any moment. */
    val notificationsAllowed: Boolean
}

class App : Application(), Services {
    /** For work that no screen and no receiver owns. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val settings by lazy {
        // Stays the same over updates.
        Settings(settingsStore, installedAt = packageManager.getPackageInfo(packageName, 0).firstInstallTime)
    }

    override val repository: EventRepository by lazy {
        val db = Room.databaseBuilder(this, EventsDb::class.java, "events.db").build()
        EventRepository(db, onChanged = ::refreshRemindersAndWidgets)
    }

    override val today by lazy { Today(::now) }

    override val reminders: Reminders by lazy {
        Reminders(repository, settings, Notifier(this), ReminderAlarm(this), ::now)
    }

    override val widgets: Widgets by lazy {
        val none = object : WidgetHost {
            override fun widgetIds() = emptySet<Int>()

            override fun show(widgetId: Int, event: Event?, today: LocalDate) {}
        }
        Widgets(repository, settings, none, {}, ::now)
    }

    override val undo by lazy { Undo(repository) }

    override val notificationsAllowed: Boolean get() = NotificationAccess.allowed(this)

    override fun onCreate() {
        super.onCreate()
        scope.launch { refreshAll() }
    }

    /** For every moment at which the day, an event or a widget may have changed unnoticed. */
    suspend fun refreshAll() {
        today.refresh()
        refreshRemindersAndWidgets()
    }

    private suspend fun refreshRemindersAndWidgets() {
        // One failing does not keep the other from its turn.
        try {
            reminders.refresh()
        } finally {
            widgets.refresh()
        }
    }

    // Read anew each time, so that a new time zone counts at once.
    fun now(): ZonedDateTime = ZonedDateTime.now()
}
