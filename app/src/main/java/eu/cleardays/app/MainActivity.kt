package eu.cleardays.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import eu.cleardays.app.reminders.ACTION_OPEN_EVENT
import eu.cleardays.app.reminders.EXTRA_EVENT_ID
import eu.cleardays.app.ui.AppNavigation
import eu.cleardays.app.ui.theme.ClearDaysTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    /** The event whose notification was tapped, until it shows. */
    private var openEventId by mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Rotating the device or coming back through the list of recent apps delivers the old intent again.
        val fromHistory = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (savedInstanceState == null && !fromHistory) openEventId = intent.eventId()
        enableEdgeToEdge()
        setContent {
            ClearDaysTheme { AppNavigation(openEventId, onEventOpened = { openEventId = null }) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.eventId()?.let { openEventId = it }
    }

    // The process may live on for days, so its start alone is not every start of the app.
    override fun onStart() {
        super.onStart()
        val app = application as App
        app.today.refresh()
        app.scope.launch { app.reminders.refresh() }
    }

    private fun Intent.eventId(): Long? =
        if (action == ACTION_OPEN_EVENT) getLongExtra(EXTRA_EVENT_ID, 0).takeIf { it != 0L } else null
}
