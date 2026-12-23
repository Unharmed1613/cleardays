package eu.cleardays.app.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import eu.cleardays.app.core.Event
import eu.cleardays.app.reminders.AlarmSetter
import eu.cleardays.app.reminders.refreshAll
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first

/** The widget that shows one event. What it shows comes from [Widgets]. */
class EventWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refreshAll(context)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        refreshAll(context)

    override fun onDeleted(context: Context, ids: IntArray) =
        refreshAll(context) { settings.removeWidgets(ids.toSet()) }

    override fun onRestored(context: Context, oldIds: IntArray, newIds: IntArray) =
        refreshAll(context) {
            settings.renumberWidgets(oldIds, newIds)
            // Until told so, the home screen shows a placeholder and asks to set up the widget again.
            // Without an event it is right to ask.
            val restored = Bundle().apply { putBoolean(AppWidgetManager.OPTION_APPWIDGET_RESTORE_COMPLETED, true) }
            val manager = AppWidgetManager.getInstance(context)
            for (id in newIds.toSet() intersect settings.widgetEvents.first().keys) manager.updateAppWidgetOptions(id, restored)
        }
}

/** A new day has begun. */
class NextDayReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = refreshAll(context)
}

class AndroidWidgetHost(private val context: Context) : WidgetHost {
    /** Null on devices that have no widgets. */
    private val manager: AppWidgetManager? = context.getSystemService(AppWidgetManager::class.java)

    override fun widgetIds(): Set<Int> =
        manager?.getAppWidgetIds(ComponentName(context, EventWidget::class.java))?.toSet().orEmpty()

    override fun show(widgetId: Int, event: Event?, today: LocalDate) {
        val manager = manager ?: return
        val content = widgetContent(context.resources, event, today)
        val views = widgetViews(context, widgetId, content, event?.id, manager.getAppWidgetOptions(widgetId))
        manager.updateAppWidget(widgetId, views)
    }
}

/**
 * Up to ten minutes late, as exact alarms need a permission of their own; set() could be hours late.
 * It does not wake the device: nobody sees the widget before the device wakes up, and then the alarm comes at once.
 */
class NextDayAlarm(private val context: Context) : AlarmSetter {
    private val manager = context.getSystemService(AlarmManager::class.java)

    override fun set(at: Instant?) {
        val newDay = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, NextDayReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (at == null) manager.cancel(newDay)
        else manager.setWindow(AlarmManager.RTC, at.toEpochMilli(), WINDOW.toMillis(), newDay)
    }

    private companion object {
        val WINDOW: Duration = Duration.ofMinutes(10)
    }
}
