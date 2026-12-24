package eu.cleardays.app.data

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [EventEntity::class],
    version = 3,
    // 2: pinned, 3: the link to a contact
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)],
)
abstract class EventsDb : RoomDatabase() {
    abstract fun events(): EventDao
}
