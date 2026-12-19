package com.firmwarejourney.app.domain.backup

import kotlinx.serialization.Serializable

@Serializable
data class BackupPayload(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAt: Long,
    val themeMode: String,
    val activeModuleId: String?,
    val modules: List<BackupModule>,
    val days: List<BackupDay>,
    val tasks: List<BackupTask>,
    val queueStates: List<BackupQueueState>,
    val completionEvents: List<BackupCompletionEvent>,
    val markdownSources: Map<String, String> = emptyMap()
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

@Serializable
data class BackupModule(
    val moduleId: String,
    val name: String,
    val description: String,
    val totalDays: Int,
    val totalTasks: Int,
    val createdAt: Long,
    val isActive: Boolean,
    val isArchived: Boolean
)

@Serializable
data class BackupDay(
    val dayId: String,
    val moduleId: String,
    val dayNumber: Int,
    val title: String,
    val topic: String?,
    val estimatedMinutes: Int?,
    val status: String,
    val completedAt: Long?
)

@Serializable
data class BackupTask(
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

@Serializable
data class BackupQueueState(
    val moduleId: String,
    val currentDayNumber: Int,
    val isCompleted: Boolean,
    val lastUpdatedAt: Long
)

@Serializable
data class BackupCompletionEvent(
    val eventId: String,
    val moduleId: String,
    val taskId: String,
    val completedAt: Long,
    val localDate: String
)

data class BackupPreview(
    val payload: BackupPayload,
    val moduleCount: Int,
    val taskCount: Int,
    val completionEventCount: Int
)

sealed interface BackupValidationResult {
    data class Valid(val preview: BackupPreview) : BackupValidationResult
    data class Invalid(val message: String) : BackupValidationResult
}
