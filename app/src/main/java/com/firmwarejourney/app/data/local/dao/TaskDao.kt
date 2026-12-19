package com.firmwarejourney.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.firmwarejourney.app.data.local.entity.ModuleTaskEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTasks(tasks: List<ModuleTaskEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTasksReplace(tasks: List<ModuleTaskEntity>)

    @Query("SELECT * FROM module_tasks WHERE taskId = :taskId LIMIT 1")
    suspend fun getTaskById(taskId: String): ModuleTaskEntity?

    @Query("SELECT * FROM module_tasks WHERE dayId = :dayId ORDER BY sortOrder ASC")
    suspend fun getTasksForDay(dayId: String): List<ModuleTaskEntity>

    @Query("SELECT * FROM module_tasks WHERE dayId = :dayId ORDER BY sortOrder ASC")
    fun observeTasksForDay(dayId: String): Flow<List<ModuleTaskEntity>>

    @Query("SELECT * FROM module_tasks WHERE moduleId = :moduleId ORDER BY dayId ASC, sortOrder ASC")
    suspend fun getTasksForModule(moduleId: String): List<ModuleTaskEntity>

    @Query("SELECT * FROM module_tasks ORDER BY moduleId ASC, dayId ASC, sortOrder ASC")
    suspend fun getAllTasks(): List<ModuleTaskEntity>

    @Query("UPDATE module_tasks SET isCompleted = :isCompleted, completedAt = :completedAt WHERE taskId = :taskId")
    suspend fun updateTaskCompletion(taskId: String, isCompleted: Boolean, completedAt: Long?)

    @Query("UPDATE module_tasks SET isCompleted = 0, completedAt = NULL WHERE moduleId = :moduleId")
    suspend fun resetTasksForModule(moduleId: String)

    @Query("SELECT COUNT(*) FROM module_tasks WHERE moduleId = :moduleId AND isCompleted = 1")
    suspend fun countCompletedTasks(moduleId: String): Int

    @Query("SELECT COUNT(*) FROM module_tasks WHERE moduleId = :moduleId AND isCompleted = 1")
    fun observeCompletedTaskCount(moduleId: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM module_tasks WHERE moduleId = :moduleId")
    suspend fun countTotalTasks(moduleId: String): Int
}
