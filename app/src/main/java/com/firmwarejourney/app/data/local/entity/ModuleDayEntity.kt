package com.firmwarejourney.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

object DayStatus {
    const val LOCKED = "LOCKED"
    const val UNLOCKED = "UNLOCKED"
    const val COMPLETED = "COMPLETED"
}

@Entity(
    tableName = "module_days",
    foreignKeys = [
        ForeignKey(
            entity = ModuleEntity::class,
            parentColumns = ["moduleId"],
            childColumns = ["moduleId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["moduleId", "dayNumber"], unique = true),
        Index(value = ["moduleId", "status"])
    ]
)
data class ModuleDayEntity(
    @PrimaryKey
    val dayId: String,
    val moduleId: String,
    val dayNumber: Int,
    val title: String,
    val topic: String?,
    val estimatedMinutes: Int?,
    val status: String,
    val completedAt: Long?
)
