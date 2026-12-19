package com.firmwarejourney.app.domain.queue

import androidx.room.withTransaction
import com.firmwarejourney.app.data.local.FirmwareJourneyDatabase
import com.firmwarejourney.app.data.local.entity.CompletionEventEntity
import com.firmwarejourney.app.data.local.entity.DayStatus
import com.firmwarejourney.app.data.local.entity.QueueStateEntity
import com.firmwarejourney.app.domain.model.ActiveModuleDashboard
import com.firmwarejourney.app.domain.model.DailyProgress
import com.firmwarejourney.app.domain.model.OverallProgress
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import java.time.LocalDate
import java.util.UUID

sealed interface TaskToggleResult {
    data class TaskUpdated(val taskId: String, val isCompleted: Boolean) : TaskToggleResult
    data class DayCompleted(val completedDayNumber: Int, val unlockedDayNumber: Int) : TaskToggleResult
    data class ModuleCompleted(val moduleName: String, val totalDays: Int) : TaskToggleResult
    data class Ignored(val reason: String) : TaskToggleResult
}

/**
 * Core sequential learning queue engine backed directly by Room transactions.
 *
 * Rules:
 * - Only the current queue day's tasks are interactive.
 * - Future days remain locked; calendar dates never unlock days.
 * - Completing ALL tasks in the current day immediately marks the day completed
 *   and unlocks the next day (or marks the module completed after the final day).
 * - Every false -> true transition logs a CompletionEventEntity for the contribution graph.
 */
class QueueEngine(
    private val database: FirmwareJourneyDatabase,
    private val widgetRefreshCallback: WidgetRefreshCallback = WidgetRefreshCallback.NoOp,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val localDateProvider: () -> LocalDate = { LocalDate.now() }
) {

    private val moduleDao = database.moduleDao()
    private val dayDao = database.dayDao()
    private val taskDao = database.taskDao()
    private val queueStateDao = database.queueStateDao()
    private val completionEventDao = database.completionEventDao()

    /**
     * Validates and reconciles the stored queue pointer against actual task completion
     * rows in Room so queue state can never drift out of sync.
     */
    suspend fun reconcileQueueState(moduleId: String): QueueStateEntity? {
        return database.withTransaction {
            reconcileQueueStateLocked(moduleId)
        }
    }

    private suspend fun reconcileQueueStateLocked(moduleId: String): QueueStateEntity? {
        val module = moduleDao.getModuleById(moduleId) ?: return null
        val days = dayDao.getDaysForModule(moduleId)
        if (days.isEmpty()) return null

        val tasksByDay = taskDao.getTasksForModule(moduleId).groupBy { it.dayId }
        val now = clock()

        var firstIncompleteDayNumber: Int? = null
        for (day in days) {
            val dayTasks = tasksByDay[day.dayId].orEmpty()
            val allDone = dayTasks.isNotEmpty() && dayTasks.all { it.isCompleted }
            if (firstIncompleteDayNumber == null) {
                if (allDone) {
                    if (day.status != DayStatus.COMPLETED) {
                        dayDao.updateDayStatus(day.dayId, DayStatus.COMPLETED, day.completedAt ?: now)
                    }
                } else {
                    firstIncompleteDayNumber = day.dayNumber
                    if (day.status != DayStatus.UNLOCKED) {
                        dayDao.updateDayStatus(day.dayId, DayStatus.UNLOCKED, null)
                    }
                }
            } else {
                if (day.status != DayStatus.LOCKED) {
                    dayDao.updateDayStatus(day.dayId, DayStatus.LOCKED, null)
                }
            }
        }

        val existing = queueStateDao.getQueueState(moduleId)
        val reconciled = if (firstIncompleteDayNumber == null) {
            QueueStateEntity(
                moduleId = moduleId,
                currentDayNumber = days.last().dayNumber,
                isCompleted = true,
                lastUpdatedAt = existing?.lastUpdatedAt ?: now
            )
        } else {
            QueueStateEntity(
                moduleId = moduleId,
                currentDayNumber = firstIncompleteDayNumber,
                isCompleted = false,
                lastUpdatedAt = existing?.lastUpdatedAt ?: now
            )
        }

        if (existing == null ||
            existing.currentDayNumber != reconciled.currentDayNumber ||
            existing.isCompleted != reconciled.isCompleted
        ) {
            queueStateDao.upsertQueueState(reconciled.copy(lastUpdatedAt = now))
        }
        return reconciled
    }

    /**
     * Toggles a task's completion status inside a Room transaction, records a completion
     * event on false -> true transitions, advances the queue when all tasks in the current
     * day are completed, and refreshes all widget instances.
     */
    suspend fun toggleTaskCompletion(taskId: String): TaskToggleResult {
        val result = database.withTransaction {
            val task = taskDao.getTaskById(taskId)
                ?: return@withTransaction TaskToggleResult.Ignored("Task not found.")
            val module = moduleDao.getModuleById(task.moduleId)
                ?: return@withTransaction TaskToggleResult.Ignored("Module not found.")

            val queue = reconcileQueueStateLocked(module.moduleId)
                ?: return@withTransaction TaskToggleResult.Ignored("Queue state unavailable.")

            if (queue.isCompleted) {
                return@withTransaction TaskToggleResult.Ignored("Module is already completed.")
            }

            val currentDay = dayDao.getDay(module.moduleId, queue.currentDayNumber)
                ?: return@withTransaction TaskToggleResult.Ignored("Current day not found.")

            if (task.dayId != currentDay.dayId) {
                return@withTransaction TaskToggleResult.Ignored(
                    "Only tasks in the current unlocked day (Day ${queue.currentDayNumber}) can be toggled."
                )
            }

            val now = clock()
            val newCompleted = !task.isCompleted
            taskDao.updateTaskCompletion(
                taskId = task.taskId,
                isCompleted = newCompleted,
                completedAt = if (newCompleted) now else null
            )

            if (newCompleted) {
                completionEventDao.insertEvent(
                    CompletionEventEntity(
                        eventId = UUID.randomUUID().toString(),
                        moduleId = module.moduleId,
                        taskId = task.taskId,
                        completedAt = now,
                        localDate = localDateProvider().toString()
                    )
                )
            }

            val updatedTasks = taskDao.getTasksForDay(currentDay.dayId)
            val isDayComplete = updatedTasks.isNotEmpty() && updatedTasks.all { it.isCompleted }

            if (isDayComplete) {
                dayDao.updateDayStatus(currentDay.dayId, DayStatus.COMPLETED, now)
                val nextDayNumber = currentDay.dayNumber + 1
                val nextDay = dayDao.getDay(module.moduleId, nextDayNumber)
                if (nextDay != null) {
                    dayDao.updateDayStatus(nextDay.dayId, DayStatus.UNLOCKED, null)
                    queueStateDao.upsertQueueState(
                        QueueStateEntity(
                            moduleId = module.moduleId,
                            currentDayNumber = nextDayNumber,
                            isCompleted = false,
                            lastUpdatedAt = now
                        )
                    )
                    TaskToggleResult.DayCompleted(
                        completedDayNumber = currentDay.dayNumber,
                        unlockedDayNumber = nextDayNumber
                    )
                } else {
                    queueStateDao.upsertQueueState(
                        QueueStateEntity(
                            moduleId = module.moduleId,
                            currentDayNumber = currentDay.dayNumber,
                            isCompleted = true,
                            lastUpdatedAt = now
                        )
                    )
                    TaskToggleResult.ModuleCompleted(
                        moduleName = module.name,
                        totalDays = module.totalDays
                    )
                }
            } else {
                queueStateDao.upsertQueueState(
                    queue.copy(lastUpdatedAt = now)
                )
                TaskToggleResult.TaskUpdated(
                    taskId = task.taskId,
                    isCompleted = newCompleted
                )
            }
        }

        if (result !is TaskToggleResult.Ignored) {
            widgetRefreshCallback.refreshAllWidgets()
        }
        return result
    }

    /**
     * Explicit confirmation-protected reset of an entire module back to Day 1.
     */
    suspend fun resetModuleProgress(
        moduleId: String,
        clearContributionHistory: Boolean = false
    ) {
        val now = clock()
        database.withTransaction {
            if (moduleDao.getModuleById(moduleId) == null) return@withTransaction
            taskDao.resetTasksForModule(moduleId)
            dayDao.resetDaysForModule(moduleId)
            queueStateDao.upsertQueueState(
                QueueStateEntity(
                    moduleId = moduleId,
                    currentDayNumber = 1,
                    isCompleted = false,
                    lastUpdatedAt = now
                )
            )
            if (clearContributionHistory) {
                completionEventDao.deleteEventsForModule(moduleId)
            }
        }
        widgetRefreshCallback.refreshAllWidgets()
    }

    /**
     * Reactive dashboard stream for the currently active module, calculated
     * live from Room database records.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeActiveModuleDashboard(): Flow<ActiveModuleDashboard?> {
        return moduleDao.observeActiveModule().flatMapLatest { activeModule ->
            if (activeModule == null) {
                flowOf(null)
            } else {
                queueStateDao.observeQueueState(activeModule.moduleId).flatMapLatest { queueState ->
                    val currentDayNum = queueState?.currentDayNumber ?: 1
                    val isModuleCompleted = queueState?.isCompleted ?: false
                    dayDao.observeDay(activeModule.moduleId, currentDayNum).flatMapLatest { currentDay ->
                        val tasksFlow = if (currentDay != null) {
                            taskDao.observeTasksForDay(currentDay.dayId)
                        } else {
                            flowOf(emptyList())
                        }
                        combine(
                            tasksFlow,
                            dayDao.observeCompletedDayCount(activeModule.moduleId),
                            taskDao.observeCompletedTaskCount(activeModule.moduleId)
                        ) { currentDayTasks, completedDays, completedTasks ->
                            val dailyCompleted = currentDayTasks.count { it.isCompleted }
                            val dailyTotal = currentDayTasks.size
                            ActiveModuleDashboard(
                                module = activeModule,
                                currentDay = currentDay,
                                currentDayTasks = currentDayTasks,
                                dailyProgress = DailyProgress(
                                    completedTasks = dailyCompleted,
                                    totalTasks = dailyTotal
                                ),
                                overallProgress = OverallProgress(
                                    completedDays = completedDays,
                                    totalDays = activeModule.totalDays,
                                    completedTasks = completedTasks,
                                    totalTasks = activeModule.totalTasks,
                                    currentDayNumber = currentDayNum,
                                    isModuleCompleted = isModuleCompleted
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    /**
     * Synchronous snapshot for home-screen widget rendering from the exact same Room DB.
     */
    suspend fun getActiveModuleDashboardSnapshot(): ActiveModuleDashboard? {
        val activeModule = moduleDao.getActiveModule() ?: return null
        val queue = reconcileQueueState(activeModule.moduleId) ?: return null
        val currentDay = dayDao.getDay(activeModule.moduleId, queue.currentDayNumber)
        val currentDayTasks = if (currentDay != null) {
            taskDao.getTasksForDay(currentDay.dayId)
        } else {
            emptyList()
        }
        val completedDays = dayDao.countCompletedDays(activeModule.moduleId)
        val completedTasks = taskDao.countCompletedTasks(activeModule.moduleId)

        return ActiveModuleDashboard(
            module = activeModule,
            currentDay = currentDay,
            currentDayTasks = currentDayTasks,
            dailyProgress = DailyProgress(
                completedTasks = currentDayTasks.count { it.isCompleted },
                totalTasks = currentDayTasks.size
            ),
            overallProgress = OverallProgress(
                completedDays = completedDays,
                totalDays = activeModule.totalDays,
                completedTasks = completedTasks,
                totalTasks = activeModule.totalTasks,
                currentDayNumber = queue.currentDayNumber,
                isModuleCompleted = queue.isCompleted
            )
        )
    }
}
