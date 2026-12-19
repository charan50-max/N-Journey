package com.firmwarejourney.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "modules")
data class ModuleEntity(
    @PrimaryKey
    val moduleId: String,
    val name: String,
    val description: String,
    val totalDays: Int,
    val totalTasks: Int,
    val createdAt: Long,
    val sourceMarkdownPath: String,
    val isActive: Boolean,
    val isArchived: Boolean
)
