package com.firmwarejourney.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.firmwarejourney.app.data.local.entity.DayStatus
import com.firmwarejourney.app.data.local.entity.ModuleDayEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DayDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertDays(days: List<ModuleDayEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDaysReplace(days: List<ModuleDayEntity>)

    @Query("SELECT * FROM module_days WHERE moduleId = :moduleId AND dayNumber = :dayNumber LIMIT 1")
    suspend fun getDay(moduleId: String, dayNumber: Int): ModuleDayEntity?

    @Query("SELECT * FROM module_days WHERE moduleId = :moduleId AND dayNumber = :dayNumber LIMIT 1")
    fun observeDay(moduleId: String, dayNumber: Int): Flow<ModuleDayEntity?>

    @Query("SELECT * FROM module_days WHERE moduleId = :moduleId ORDER BY dayNumber ASC")
    suspend fun getDaysForModule(moduleId: String): List<ModuleDayEntity>

    @Query("SELECT * FROM module_days ORDER BY moduleId ASC, dayNumber ASC")
    suspend fun getAllDays(): List<ModuleDayEntity>

    @Query("SELECT * FROM module_days WHERE moduleId = :moduleId AND status = 'COMPLETED' ORDER BY dayNumber DESC")
    fun observeCompletedDays(moduleId: String): Flow<List<ModuleDayEntity>>

    @Query("UPDATE module_days SET status = :status, completedAt = :completedAt WHERE dayId = :dayId")
    suspend fun updateDayStatus(dayId: String, status: String, completedAt: Long?)

    @Query(
        """
        UPDATE module_days
        SET status = CASE WHEN dayNumber = 1 THEN '${DayStatus.UNLOCKED}' ELSE '${DayStatus.LOCKED}' END,
            completedAt = NULL
        WHERE moduleId = :moduleId
        """
    )
    suspend fun resetDaysForModule(moduleId: String)

    @Query("SELECT COUNT(*) FROM module_days WHERE moduleId = :moduleId AND status = '${DayStatus.COMPLETED}'")
    suspend fun countCompletedDays(moduleId: String): Int

    @Query("SELECT COUNT(*) FROM module_days WHERE moduleId = :moduleId AND status = '${DayStatus.COMPLETED}'")
    fun observeCompletedDayCount(moduleId: String): Flow<Int>
}
