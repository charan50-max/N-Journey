package com.firmwarejourney.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.firmwarejourney.app.data.local.entity.ModuleEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ModuleDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertModule(module: ModuleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertModules(modules: List<ModuleEntity>)

    @Query("SELECT * FROM modules ORDER BY isArchived ASC, isActive DESC, createdAt DESC")
    fun observeAllModules(): Flow<List<ModuleEntity>>

    @Query("SELECT * FROM modules WHERE isActive = 1 AND isArchived = 0 LIMIT 1")
    fun observeActiveModule(): Flow<ModuleEntity?>

    @Query("SELECT * FROM modules WHERE isActive = 1 AND isArchived = 0 LIMIT 1")
    suspend fun getActiveModule(): ModuleEntity?

    @Query("SELECT * FROM modules WHERE moduleId = :moduleId LIMIT 1")
    suspend fun getModuleById(moduleId: String): ModuleEntity?

    @Query("SELECT * FROM modules ORDER BY createdAt DESC")
    suspend fun getAllModules(): List<ModuleEntity>

    @Query("SELECT * FROM modules WHERE isArchived = 0 ORDER BY createdAt DESC LIMIT 1")
    suspend fun getMostRecentNonArchivedModule(): ModuleEntity?

    @Query("UPDATE modules SET isActive = 0")
    suspend fun clearActiveFlags()

    @Query("UPDATE modules SET isActive = 1, isArchived = 0 WHERE moduleId = :moduleId")
    suspend fun markActive(moduleId: String)

    @Query("UPDATE modules SET isArchived = :archived, isActive = CASE WHEN :archived = 1 THEN 0 ELSE isActive END WHERE moduleId = :moduleId")
    suspend fun setArchived(moduleId: String, archived: Boolean)

    @Query("DELETE FROM modules WHERE moduleId = :moduleId")
    suspend fun deleteModuleById(moduleId: String)

    @Query("DELETE FROM modules")
    suspend fun deleteAllModules()
}
