package eu.cleardays.app

import android.app.PendingIntent
import android.content.Context
import android.content.Intent

/** The action of the intent that opens [MainActivity] on the event in [EXTRA_EVENT_ID]. */
const val ACTION_OPEN_EVENT = "eu.cleardays.app.OPEN_EVENT"
const val EXTRA_EVENT_ID = "eu.cleardays.app.EVENT_ID"

/** The id also tells the intents of two events apart, which extras alone do not. */
fun openEventIntent(context: Context, eventId: Long): PendingIntent = PendingIntent.getActivity(
    context,
    eventId.toInt(),
    Intent(context, MainActivity::class.java)
        .setAction(ACTION_OPEN_EVENT)
        .putExtra(EXTRA_EVENT_ID, eventId)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
)
