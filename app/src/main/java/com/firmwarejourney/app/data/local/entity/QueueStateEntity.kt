package com.firmwarejourney.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

@Entity(
    tableName = "queue_state",
    foreignKeys = [
        ForeignKey(
            entity = ModuleEntity::class,
            parentColumns = ["moduleId"],
            childColumns = ["moduleId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class QueueStateEntity(
    @PrimaryKey
    val moduleId: String,
    val currentDayNumber: Int,
    val isCompleted: Boolean,
    val lastUpdatedAt: Long
)
