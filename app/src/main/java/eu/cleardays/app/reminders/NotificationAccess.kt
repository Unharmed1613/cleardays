package eu.cleardays.app.reminders

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.provider.Settings

object NotificationAccess {
    /** Whether the permission is there and neither the app nor the [channel] is switched off. */
    fun allowed(context: Context, channel: String = CHANNEL): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)
        // There is no channel before the first notification.
        val importance = manager.getNotificationChannel(channel)?.importance
        return manager.areNotificationsEnabled() && importance != NotificationManager.IMPORTANCE_NONE
    }

    /** The system's page for the app's notifications. */
    fun settingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
}
