package eu.cleardays.app.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(entities = [EventEntity::class], version = 1)
abstract class EventsDb : RoomDatabase() {
    abstract fun events(): EventDao
}
