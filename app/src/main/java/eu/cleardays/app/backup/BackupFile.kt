package eu.cleardays.app.backup

import eu.cleardays.app.core.ContactLink
import eu.cleardays.app.core.ContactState
import eu.cleardays.app.core.CountUnit
import eu.cleardays.app.core.Event
import eu.cleardays.app.core.EventDate
import eu.cleardays.app.core.EventType
import eu.cleardays.app.core.REMINDER_CHOICES
import eu.cleardays.app.core.exists
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.time.Instant
import java.time.LocalTime
import java.time.format.DateTimeParseException
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** What an export and a backup hold. The ids of the events mean nothing outside the phone they come from. */
data class BackupContent(val events: List<Event>, val reminderTime: LocalTime, val birthdayReminders: Boolean)

enum class FileProblem { NOT_A_BACKUP, TOO_NEW }

class BackupFileException(val problem: FileProblem) : Exception(problem.name)

/** Far more than thousands of events take; anything larger is no backup and must not fill the memory. */
const val MAX_BACKUP_BYTES = 8 * 1024 * 1024

private const val APP = "cleardays"
private const val VERSION = 1
private const val ENTRY = "cleardays.json"

/** A ZIP file, so that a later version can put photos beside the data. */
fun writeBackup(content: BackupContent, createdAt: Instant): ByteArray {
    val json = JSONObject()
        .put("app", APP)
        .put("version", VERSION)
        .put("created", createdAt.toString())
        .put(
            "settings",
            JSONObject()
                .put("reminderTime", content.reminderTime.toString())
                .put("birthdayReminders", content.birthdayReminders),
        )
        .put("events", JSONArray(content.events.map { it.toJson() }))
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use {
        it.putNextEntry(ZipEntry(ENTRY))
        it.write(json.toString(2).toByteArray())
        it.closeEntry()
    }
    return out.toByteArray()
}

/** All or nothing: one event that cannot be read makes the file unusable, rather than losing it silently. */
fun readBackup(file: ByteArray): BackupContent {
    try {
        val json = JSONObject(unzip(file).decodeToString())
        if (json.optString("app") != APP) throw BackupFileException(FileProblem.NOT_A_BACKUP)
        if (json.getInt("version") > VERSION) throw BackupFileException(FileProblem.TOO_NEW)
        val settings = json.getJSONObject("settings")
        val events = json.getJSONArray("events")
        return BackupContent(
            events = List(events.length()) { events.getJSONObject(it).toEvent() },
            reminderTime = LocalTime.parse(settings.getString("reminderTime")),
            birthdayReminders = settings.getBoolean("birthdayReminders"),
        )
    } catch (_: JSONException) {
        throw BackupFileException(FileProblem.NOT_A_BACKUP)
    } catch (_: IOException) {
        throw BackupFileException(FileProblem.NOT_A_BACKUP)
    } catch (_: DateTimeParseException) {
        throw BackupFileException(FileProblem.NOT_A_BACKUP)
    } catch (_: IllegalArgumentException) {
        throw BackupFileException(FileProblem.NOT_A_BACKUP)
    }
}

/** Null when there is more than [MAX_BACKUP_BYTES]. */
fun InputStream.readLimited(): ByteArray? {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(64 * 1024)
    while (true) {
        val count = read(buffer)
        if (count < 0) return out.toByteArray()
        if (out.size() + count > MAX_BACKUP_BYTES) return null
        out.write(buffer, 0, count)
    }
}

private fun unzip(file: ByteArray): ByteArray {
    ZipInputStream(ByteArrayInputStream(file)).use { zip ->
        while (true) {
            val entry = zip.nextEntry ?: break
            if (entry.name == ENTRY) return zip.readLimited() ?: break
        }
    }
    throw BackupFileException(FileProblem.NOT_A_BACKUP)
}

private fun Event.toJson(): JSONObject = JSONObject()
    .put("type", type.name)
    .put("name", name)
    .put("day", date.day)
    .put("month", date.month)
    // Left out when null, as put does with every null.
    .put("year", date.year)
    .put("unit", unit.name)
    .put("countFirstDay", countFirstDay)
    .put("carryOn", carryOn)
    .put("reminders", JSONArray(reminders.sorted()))
    .put("color", colorKey)
    .put("symbol", symbolKey)
    .put("note", note)
    .put("pinned", pinned)
    .put("contact", contact?.let { JSONObject().put("id", it.id).put("key", it.key).put("state", it.state.name).put("own", it.own) })

private fun JSONObject.toEvent(): Event {
    val type = EventType.valueOf(getString("type"))
    val date = EventDate(getInt("day"), getInt("month"), if (has("year")) getInt("year") else null)
    require(date.exists() && (date.year != null || type == EventType.BIRTHDAY))
    val reminders = getJSONArray("reminders").let { days -> List(days.length()) { days.getInt(it) } }.toSet()
    require(REMINDER_CHOICES.containsAll(reminders))
    val contact = optJSONObject("contact")?.let {
        require(type == EventType.BIRTHDAY)
        ContactLink(it.getLong("id"), it.getString("key"), ContactState.valueOf(it.getString("state")), it.getBoolean("own"))
    }
    return Event(
        type = type,
        name = getString("name").also { require(it.isNotBlank()) },
        date = date,
        unit = CountUnit.valueOf(getString("unit")),
        countFirstDay = getBoolean("countFirstDay"),
        carryOn = getBoolean("carryOn"),
        reminders = reminders,
        // Unknown ones fall back when they are shown.
        colorKey = getString("color"),
        symbolKey = getString("symbol"),
        note = getString("note"),
        pinned = getBoolean("pinned"),
        contact = contact,
    )
}
