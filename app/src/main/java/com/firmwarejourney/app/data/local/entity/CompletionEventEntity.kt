package com.firmwarejourney.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "completion_events",
    indices = [
        Index(value = ["localDate"]),
        Index(value = ["moduleId", "localDate"])
    ]
)
data class CompletionEventEntity(
    @PrimaryKey
    val eventId: String,
    val moduleId: String,
    val taskId: String,
    val completedAt: Long,
    val localDate: String // ISO-8601 local date: YYYY-MM-DD
)
