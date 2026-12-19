package com.firmwarejourney.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.firmwarejourney.app.data.local.entity.CompletionEventEntity
import kotlinx.coroutines.flow.Flow

data class DailyCompletionCountRow(
    val localDate: String,
    val count: Int
)

@Dao
interface CompletionEventDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertEvent(event: CompletionEventEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvents(events: List<CompletionEventEntity>)

    @Query(
        """
        SELECT localDate, COUNT(*) AS count
        FROM completion_events
        WHERE localDate >= :startDate
        GROUP BY localDate
        ORDER BY localDate ASC
        """
    )
    fun observeDailyCountsSince(startDate: String): Flow<List<DailyCompletionCountRow>>

    @Query("SELECT * FROM completion_events WHERE localDate = :localDate ORDER BY completedAt DESC")
    suspend fun getEventsForDate(localDate: String): List<CompletionEventEntity>

    @Query("SELECT * FROM completion_events ORDER BY completedAt ASC")
    suspend fun getAllEvents(): List<CompletionEventEntity>

    @Query(
        """
        DELETE FROM completion_events
        WHERE eventId = (
            SELECT eventId FROM completion_events
            WHERE moduleId = :moduleId AND taskId = :taskId
            ORDER BY completedAt DESC, rowid DESC
            LIMIT 1
        )
        """
    )
    suspend fun deleteLatestEventForTask(moduleId: String, taskId: String)

    @Query("DELETE FROM completion_events WHERE moduleId = :moduleId")
    suspend fun deleteEventsForModule(moduleId: String)

    @Query("DELETE FROM completion_events")
    suspend fun deleteAllEvents()
}
