package eu.cleardays.app.data

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [EventEntity::class],
    version = 2,
    // 2: pinned
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class EventsDb : RoomDatabase() {
    abstract fun events(): EventDao
}
