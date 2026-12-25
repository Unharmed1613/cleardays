package eu.cleardays.app.contacts

import android.content.ContentProvider
import android.content.ContentResolver
import android.content.ContentValues
import android.content.ContextWrapper
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleardays.app.core.ContactLink
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Against a provider of its own, never against the contacts on the phone. */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 29)
class AndroidContactSourceTest {
    private var answer: (Array<out String>) -> Cursor? = { null }

    private val provider = object : ContentProvider() {
        override fun onCreate() = true
        override fun query(uri: Uri, columns: Array<out String>?, where: String?, args: Array<out String>?, order: String?) =
            answer(columns!!)
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri = error("only read")
        override fun delete(uri: Uri, where: String?, args: Array<out String>?): Int = error("only read")
        override fun update(uri: Uri, values: ContentValues?, where: String?, args: Array<out String>?): Int = error("only read")
    }

    private val source = AndroidContactSource(
        object : ContextWrapper(InstrumentationRegistry.getInstrumentation().targetContext) {
            override fun getContentResolver(): ContentResolver = ContentResolver.wrap(provider)
        },
    )
    private val link = ContactLink(5, "key5")
    private val rows = listOf(ContactRow(1, 5, "key5", "Mama", "1967-02-13"), ContactRow(2, 6, "key6", null, null))

    private fun MatrixCursor.with(rows: List<ContactRow>) = apply {
        for (row in rows) addRow(arrayOf<Any?>(row.rowId, row.contactId, row.key, row.name, row.date))
    }

    @Test
    fun birthdaysAreRead() = runBlocking {
        answer = { MatrixCursor(it).with(rows) }
        assertEquals(rows, source.rows())
        answer = { MatrixCursor(it) }
        assertEquals(emptyList<ContactRow>(), source.rows())
    }

    @Test
    fun noAnswerIsNotAnEmptyList() = runBlocking {
        answer = { null }
        assertTrue(runCatching { source.rows() }.isFailure)
    }

    @Test
    fun anAnswerThatBreaksOffIsNone() = runBlocking {
        answer = {
            object : MatrixCursor(it) {
                override fun onMove(from: Int, to: Int) = to < 1
            }.with(rows)
        }
        assertTrue(runCatching { source.rows() }.isFailure)
    }

    @Test
    fun aContactIsFoundOrGone() = runBlocking {
        answer = { MatrixCursor(it).apply { addRow(arrayOf(9)) } }
        assertEquals(9L, source.find(link))
        answer = { MatrixCursor(it) }
        assertNull(source.find(link))
    }

    @Test
    fun noAnswerDoesNotMeanGone() = runBlocking {
        answer = { null }
        assertTrue(runCatching { source.find(link) }.isFailure)
    }
}
