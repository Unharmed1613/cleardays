package eu.cleardays.app

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import eu.cleardays.app.backup.Backups
import eu.cleardays.app.backup.CLOUD_KEYS
import eu.cleardays.app.backup.CloudBackup
import eu.cleardays.app.backup.CloudJob
import eu.cleardays.app.backup.PlayGoogleAccess
import eu.cleardays.app.backup.SecretFile
import eu.cleardays.app.backup.UrlHttp
import eu.cleardays.app.contacts.AndroidContactSource
import eu.cleardays.app.contacts.ContactSync
import eu.cleardays.app.contacts.ContactsJob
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
import eu.cleardays.app.widget.AndroidWidgetHost
import eu.cleardays.app.widget.NextDayAlarm
import eu.cleardays.app.widget.Widgets
import java.time.ZonedDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Also for the backup agent, which Android runs without [App]. */
internal val Context.settingsStore by preferencesDataStore("settings", corruptionHandler = replaceDamagedSettings)

/** What the screens work with; tests bring their own. */
interface Services {
    /** For work that no screen and no receiver owns. */
    val scope: CoroutineScope
    val repository: EventRepository
    val settings: Settings
    val today: Today
    val reminders: Reminders
    val undo: Undo
    val widgets: Widgets
    val backups: Backups
    val cloud: CloudBackup
    val contacts: ContactSync

    /** Read anew each time, as Android's settings can change it at any moment. */
    val notificationsAllowed: Boolean
    val contactsAllowed: Boolean
}

class App : Application(), Services {
    override val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val settings by lazy {
        // Stays the same over updates.
        Settings(settingsStore, installedAt = packageManager.getPackageInfo(packageName, 0).firstInstallTime)
    }

    override val repository: EventRepository by lazy {
        val db = Room.databaseBuilder(this, EventsDb::class.java, "events.db").build()
        EventRepository(db, onChanged = ::eventsChanged)
    }

    override val today by lazy { Today(::now) }

    override val reminders: Reminders by lazy {
        Reminders(repository, settings, Notifier(this), ReminderAlarm(this), ::now)
    }

    override val widgets: Widgets by lazy {
        Widgets(repository, settings, AndroidWidgetHost(this), NextDayAlarm(this), ::now)
    }

    private val contactSource by lazy { AndroidContactSource(this) }

    override val contacts: ContactSync by lazy {
        ContactSync(repository, settings, contactSource, watch = { ContactsJob.watch(this, it) })
    }

    override val backups by lazy { Backups(repository, settings, ::now, onImported = contacts::refresh) }

    override val cloud by lazy {
        CloudBackup(
            backups, SecretFile(this), CLOUD_KEYS, PlayGoogleAccess(this), scheme = packageName, UrlHttp,
            schedule = { CloudJob.schedule(this, it) }, ::now,
        )
    }

    override val undo by lazy { Undo(repository) }

    override val notificationsAllowed: Boolean get() = NotificationAccess.allowed(this)

    override val contactsAllowed: Boolean get() = contactSource.allowed

    override fun onCreate() {
        super.onCreate()
        scope.launch { refreshAll() }
    }

    /** For every moment at which the day, an event or a widget may have changed unnoticed. */
    suspend fun refreshAll() {
        today.refresh()
        try {
            refreshRemindersAndWidgets()
        } finally {
            try {
                cloud.scheduleIfDue()
            } finally {
                // Last, as a slow look at the contacts must not hold up a reminder. What it changes is reported by itself.
                ContactsJob.watch(this, contacts.isFollowing())
                contacts.refresh()
            }
        }
    }

    private suspend fun eventsChanged() {
        try {
            refreshRemindersAndWidgets()
        } finally {
            cloud.eventsChanged()
        }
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
