package com.firmwarejourney.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "module_tasks",
    foreignKeys = [
        ForeignKey(
            entity = ModuleDayEntity::class,
            parentColumns = ["dayId"],
            childColumns = ["dayId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ModuleEntity::class,
            parentColumns = ["moduleId"],
            childColumns = ["moduleId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["dayId", "sortOrder"]),
        Index(value = ["moduleId", "isCompleted"])
    ]
)
data class ModuleTaskEntity(
    @PrimaryKey
    val taskId: String,
    val dayId: String,
    val moduleId: String,
    val title: String,
    val description: String?,
    val estimatedMinutes: Int?,
    val sortOrder: Int,
    val isCompleted: Boolean,
    val completedAt: Long?
)
