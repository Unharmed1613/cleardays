package eu.cleardays.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import eu.cleardays.app.core.ContactLink
import eu.cleardays.app.core.ContactState
import eu.cleardays.app.core.CountUnit
import eu.cleardays.app.core.Event
import eu.cleardays.app.core.EventDate
import eu.cleardays.app.core.EventType

/** All types of events in one table. Whether one is archived is computed, never stored. */
@Entity(tableName = "event")
data class EventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    /** The name of an [EventType]. */
    val type: String,
    val name: String,
    val day: Int,
    val month: Int,
    /** Null only for a birthday. */
    val year: Int?,
    /** The name of a [CountUnit]. */
    val unit: String,
    val countFirstDay: Boolean,
    val carryOn: Boolean,
    /** Days before, such as 0,3,14; empty for none. */
    val reminders: String,
    val color: String,
    val symbol: String,
    val note: String,
    @ColumnInfo(defaultValue = "0") val pinned: Boolean,
    // All three null without a contact.
    val contactId: Long?,
    val contactKey: String?,
    /** The name of a [ContactState]. */
    val contactState: String?,
    /** Entered by hand and linked later. */
    @ColumnInfo(defaultValue = "0") val contactOwn: Boolean,
)

internal fun EventEntity.toEvent() = Event(
    id = id,
    type = EventType.valueOf(type),
    name = name,
    date = EventDate(day, month, year),
    unit = CountUnit.valueOf(unit),
    countFirstDay = countFirstDay,
    carryOn = carryOn,
    reminders = reminders.split(",").filter { it.isNotEmpty() }.map { it.toInt() }.toSet(),
    colorKey = color,
    symbolKey = symbol,
    note = note,
    pinned = pinned,
    contact = contactState?.let { ContactLink(contactId!!, contactKey!!, ContactState.valueOf(it), contactOwn) },
)

internal fun Event.toEntity() = EventEntity(
    id = id,
    type = type.name,
    name = name,
    day = date.day,
    month = date.month,
    year = date.year,
    unit = unit.name,
    countFirstDay = countFirstDay,
    carryOn = carryOn,
    reminders = reminders.sorted().joinToString(","),
    color = colorKey,
    symbol = symbolKey,
    note = note,
    pinned = pinned,
    contactId = contact?.id,
    contactKey = contact?.key,
    contactState = contact?.state?.name,
    contactOwn = contact?.own ?: false,
)
