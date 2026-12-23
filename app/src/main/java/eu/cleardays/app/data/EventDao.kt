package eu.cleardays.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface EventDao {
    @Query("SELECT * FROM event ORDER BY id")
    fun all(): Flow<List<EventEntity>>

    @Query("SELECT * FROM event WHERE id = :id")
    fun one(id: Long): Flow<EventEntity?>

    /** Id 0 gets a new one; any other is written as it is, whether it exists or not. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(event: EventEntity): Long

    @Query("UPDATE event SET pinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean)

    @Query("DELETE FROM event WHERE id = :id")
    suspend fun delete(id: Long)
}
