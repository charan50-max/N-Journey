package com.firmwarejourney.app.domain.model

import com.firmwarejourney.app.data.local.entity.ModuleDayEntity
import com.firmwarejourney.app.data.local.entity.ModuleEntity
import com.firmwarejourney.app.data.local.entity.ModuleTaskEntity
import java.time.LocalDate

enum class ModuleState {
    READY,
    IN_PROGRESS,
    COMPLETED,
    ARCHIVED
}

data class DailyProgress(
    val completedTasks: Int,
    val totalTasks: Int
) {
    val percentage: Float
        get() = if (totalTasks <= 0) 0f else (completedTasks.toFloat() / totalTasks.toFloat()) * 100f

    val fraction: Float
        get() = if (totalTasks <= 0) 0f else (completedTasks.toFloat() / totalTasks.toFloat()).coerceIn(0f, 1f)
}

data class OverallProgress(
    val completedDays: Int,
    val totalDays: Int,
    val completedTasks: Int,
    val totalTasks: Int,
    val currentDayNumber: Int,
    val isModuleCompleted: Boolean
) {
    val remainingTasks: Int
        get() = (totalTasks - completedTasks).coerceAtLeast(0)

    val percentage: Float
        get() = if (totalTasks <= 0) 0f else (completedTasks.toFloat() / totalTasks.toFloat()) * 100f

    val fraction: Float
        get() = if (totalTasks <= 0) 0f else (completedTasks.toFloat() / totalTasks.toFloat()).coerceIn(0f, 1f)
}

data class ModuleSummary(
    val module: ModuleEntity,
    val completedDays: Int,
    val completedTasks: Int,
    val currentDayNumber: Int,
    val isCompleted: Boolean
) {
    val overallPercentage: Float
        get() = if (module.totalTasks <= 0) 0f else (completedTasks.toFloat() / module.totalTasks.toFloat()) * 100f

    val overallFraction: Float
        get() = if (module.totalTasks <= 0) 0f else (completedTasks.toFloat() / module.totalTasks.toFloat()).coerceIn(0f, 1f)

    val state: ModuleState
        get() = when {
            module.isArchived -> ModuleState.ARCHIVED
            isCompleted -> ModuleState.COMPLETED
            completedTasks > 0 -> ModuleState.IN_PROGRESS
            else -> ModuleState.READY
        }
}

data class ActiveModuleDashboard(
    val module: ModuleEntity,
    val currentDay: ModuleDayEntity?,
    val currentDayTasks: List<ModuleTaskEntity>,
    val dailyProgress: DailyProgress,
    val overallProgress: OverallProgress
)

data class ContributionCell(
    val date: LocalDate,
    val count: Int
) {
    val level: Int
        get() = when {
            count <= 0 -> 0
            count == 1 -> 1
            count == 2 -> 2
            count == 3 -> 3
            else -> 4
        }
}
