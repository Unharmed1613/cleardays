package eu.cleardays.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** Hidden birthdays and those of switched-off contacts are nowhere in the app. */
private const val VISIBLE = "(contactState IS NULL OR contactState IN ('FOLLOWING', 'LOST'))"

@Dao
interface EventDao {
    @Query("SELECT * FROM event WHERE $VISIBLE ORDER BY id")
    fun visible(): Flow<List<EventEntity>>

    @Query("SELECT * FROM event WHERE contactState = 'HIDDEN' ORDER BY id")
    fun hidden(): Flow<List<EventEntity>>

    /** Really all of them. */
    @Query("SELECT * FROM event ORDER BY id")
    suspend fun all(): List<EventEntity>

    @Query("SELECT * FROM event WHERE id = :id AND $VISIBLE")
    fun one(id: Long): Flow<EventEntity?>

    /** Id 0 gets a new one; any other is written as it is, whether it exists or not. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(event: EventEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putAll(events: List<EventEntity>)

    @Query("UPDATE event SET pinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean)

    /** Only for an event with a contact. */
    @Query("UPDATE event SET contactState = :state WHERE id = :id AND contactState IS NOT NULL")
    suspend fun setContactState(id: Long, state: String)

    @Query("DELETE FROM event WHERE id IN (:ids)")
    suspend fun deleteAll(ids: Set<Long>)

    @Query("DELETE FROM event WHERE id = :id")
    suspend fun delete(id: Long)
}
