package eu.cleardays.app.contacts

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.CancellationSignal
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.Data
import eu.cleardays.app.core.ContactLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A phone answers in much less. Longer, and Android would stop the receiver that waits for it. */
private const val LIMIT_MILLIS = 5_000L

/** The only place that asks Android for contacts. */
class AndroidContactSource(private val context: Context) : ContactSource {
    override val allowed: Boolean
        get() = context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    override suspend fun rows(): List<ContactRow> = reading { signal ->
        val columns = arrayOf(Data._ID, Data.CONTACT_ID, Data.LOOKUP_KEY, Data.DISPLAY_NAME_PRIMARY, Event.START_DATE)
        val birthdays = "${Data.MIMETYPE} = '${Event.CONTENT_ITEM_TYPE}' AND ${Event.TYPE} = ${Event.TYPE_BIRTHDAY}"
        val cursor = context.contentResolver.query(Data.CONTENT_URI, columns, birthdays, null, Data._ID, signal)
        checkNotNull(cursor) { "No answer from the contacts" }.use {
            buildList {
                while (it.moveToNext()) {
                    // Without a key there is nothing to follow; Android gives one to every contact.
                    val key = it.getString(2) ?: continue
                    add(ContactRow(it.getLong(0), it.getLong(1), key, it.getString(3), it.getString(4)))
                }
            }
        }
    }

    override suspend fun find(link: ContactLink): Long? = withContext(Dispatchers.IO) {
        Contacts.lookupContact(context.contentResolver, Contacts.getLookupUri(link.id, link.key))?.lastPathSegment?.toLong()
    }

    /** Throws when it takes too long. */
    private suspend fun <T> reading(read: (CancellationSignal) -> T): T = coroutineScope {
        val signal = CancellationSignal()
        val limit = launch {
            delay(LIMIT_MILLIS)
            signal.cancel()
        }
        try {
            withContext(Dispatchers.IO) { read(signal) }
        } finally {
            limit.cancel()
        }
    }
}
