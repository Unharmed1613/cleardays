package eu.cleardays.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import eu.cleardays.app.App
import eu.cleardays.app.MainActivity
import eu.cleardays.app.ui.list.ListViewModel
import eu.cleardays.app.ui.theme.ClearDaysTheme
import kotlinx.coroutines.launch

/** Where the launcher sends people when they place the widget or want another event in it. */
class WidgetSetupActivity : ComponentActivity() {
    private val app get() = application as App

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Until something is chosen; the launcher then does not place the widget.
        setResult(RESULT_CANCELED)
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (!isOurs(widgetId)) {
            finish()
            return
        }
        enableEdgeToEdge()
        setContent {
            ClearDaysTheme {
                WidgetSetupScreen(
                    model = viewModel { ListViewModel(app.repository, app.today) },
                    onChoose = { choose(widgetId, it) },
                    onAdd = {
                        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        finish()
                    },
                    onCancel = ::finish,
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        app.today.refresh()
    }

    /** Any app can start this activity, with any number. */
    private fun isOurs(widgetId: Int): Boolean =
        getSystemService(AppWidgetManager::class.java)?.getAppWidgetInfo(widgetId)?.provider ==
            ComponentName(this, EventWidget::class.java)

    private fun choose(widgetId: Int, eventId: Long) {
        lifecycleScope.launch {
            app.settings.setWidgetEvent(widgetId, eventId)
            app.widgets.refresh()
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
            finish()
        }
    }
}

/** For a widget without an event. */
fun chooseEventIntent(context: Context, widgetId: Int): PendingIntent = PendingIntent.getActivity(
    context,
    // Tells the intents of two widgets apart, which extras alone do not.
    widgetId,
    Intent(context, WidgetSetupActivity::class.java)
        .setAction(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        // Not the choice for another widget that was left open.
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
)
