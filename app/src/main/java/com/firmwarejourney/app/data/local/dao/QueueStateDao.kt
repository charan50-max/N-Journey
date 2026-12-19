package com.firmwarejourney.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.firmwarejourney.app.data.local.entity.QueueStateEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface QueueStateDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertQueueState(state: QueueStateEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertQueueStates(states: List<QueueStateEntity>)

    @Query("SELECT * FROM queue_state WHERE moduleId = :moduleId LIMIT 1")
    suspend fun getQueueState(moduleId: String): QueueStateEntity?

    @Query("SELECT * FROM queue_state WHERE moduleId = :moduleId LIMIT 1")
    fun observeQueueState(moduleId: String): Flow<QueueStateEntity?>

    @Query("SELECT * FROM queue_state")
    fun observeAllQueueStates(): Flow<List<QueueStateEntity>>

    @Query("SELECT * FROM queue_state")
    suspend fun getAllQueueStates(): List<QueueStateEntity>
}
