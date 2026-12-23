package eu.cleardays.app.reminders

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import eu.cleardays.app.App
import kotlinx.coroutines.launch

/** The alarm has gone off. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = refreshAll(context)
}

/**
 * The alarms are gone or wrong: after a restart or an app update, or when time or time zone changed.
 * Or the widgets speak the old language.
 */
// Not exported, so nobody but the system can send it anything.
@SuppressLint("UnsafeProtectedBroadcastReceiver")
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = refreshAll(context)
}

/** Keeps the process alive until reminders and widgets are up to date, after what comes [first]. */
fun BroadcastReceiver.refreshAll(context: Context, first: suspend App.() -> Unit = {}) {
    val app = context.applicationContext as App
    // Null the second time: a restored widget is reported as restored and as updated in one go.
    val pending: BroadcastReceiver.PendingResult? = goAsync()
    app.scope.launch {
        try {
            app.first()
            app.refreshAll()
        } finally {
            pending?.finish()
        }
    }
}
