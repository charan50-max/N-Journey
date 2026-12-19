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
    data class ReadyToAdvance(
        val moduleId: String,
        val currentNodeNumber: Int,
        val nextNodeNumber: Int?,
        val moduleName: String
    ) : TaskToggleResult
    data class Ignored(val reason: String) : TaskToggleResult
}

sealed interface AdvanceNodeResult {
    data class Advanced(val completedNodeNumber: Int, val unlockedNodeNumber: Int) : AdvanceNodeResult
    data class ModuleCompleted(val moduleName: String, val totalNodes: Int) : AdvanceNodeResult
    data class NotReady(val reason: String) : AdvanceNodeResult
}

/**
 * Core sequential learning queue engine backed directly by Room transactions.
 *
 * Rules:
 * - Only the current queue Node's tasks are interactive.
 * - Future Nodes remain locked; calendar dates never unlock Nodes.
 * - Checking the final task of a Node does NOT auto-advance, protecting against
 *   accidental taps so the user can uncheck if needed.
 * - Once all tasks in the current Node are checked, the user explicitly confirms
 *   advancing to unlock the next Node (or complete the module).
 * - Every false -> true transition logs a CompletionEventEntity for the contribution graph,
 *   and every true -> false transition (undo) removes the latest CompletionEventEntity for
 *   that task so activity calendar counts are reversed accurately.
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
     *
     * Note: A Node whose tasks are all checked stays UNLOCKED (awaiting explicit user
     * confirmation to proceed) unless it was already marked COMPLETED.
     */
    suspend fun reconcileQueueState(moduleId: String): QueueStateEntity? {
        return database.withTransaction {
            reconcileQueueStateLocked(moduleId)
        }
    }

    private suspend fun reconcileQueueStateLocked(moduleId: String): QueueStateEntity? {
        if (moduleDao.getModuleById(moduleId) == null) return null
        val nodes = dayDao.getDaysForModule(moduleId)
        if (nodes.isEmpty()) return null

        val tasksByNode = taskDao.getTasksForModule(moduleId).groupBy { it.dayId }
        val now = clock()

        var activeNodeNumber: Int? = null
        for (node in nodes) {
            val nodeTasks = tasksByNode[node.dayId].orEmpty()
            val allDone = nodeTasks.isNotEmpty() && nodeTasks.all { it.isCompleted }
            if (activeNodeNumber == null) {
                if (allDone && node.status == DayStatus.COMPLETED) {
                    // Confirmed completed node
                    continue
                } else {
                    // Either incomplete OR 4/4 waiting for explicit "Proceed" confirmation
                    activeNodeNumber = node.dayNumber
                    if (node.status != DayStatus.UNLOCKED) {
                        dayDao.updateDayStatus(node.dayId, DayStatus.UNLOCKED, null)
                    }
                }
            } else {
                if (node.status != DayStatus.LOCKED) {
                    dayDao.updateDayStatus(node.dayId, DayStatus.LOCKED, null)
                }
            }
        }

        val existing = queueStateDao.getQueueState(moduleId)
        val reconciled = if (activeNodeNumber == null) {
            QueueStateEntity(
                moduleId = moduleId,
                currentDayNumber = nodes.last().dayNumber,
                isCompleted = true,
                lastUpdatedAt = existing?.lastUpdatedAt ?: now
            )
        } else {
            QueueStateEntity(
                moduleId = moduleId,
                currentDayNumber = activeNodeNumber,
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
     * Toggles a task's completion status inside a Room transaction, recording a completion
     * event on false -> true transitions and removing the latest completion event for that
     * task on true -> false transitions (undo).
     *
     * When all tasks in the current Node become checked, returns [TaskToggleResult.ReadyToAdvance]
     * without auto-advancing so the user can confirm or undo an accidental tap.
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

            val currentNode = dayDao.getDay(module.moduleId, queue.currentDayNumber)
                ?: return@withTransaction TaskToggleResult.Ignored("Current node not found.")

            if (task.dayId != currentNode.dayId) {
                return@withTransaction TaskToggleResult.Ignored(
                    "Only tasks in the current unlocked node (Node ${queue.currentDayNumber}) can be toggled."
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
            } else {
                completionEventDao.deleteLatestEventForTask(
                    moduleId = module.moduleId,
                    taskId = task.taskId
                )
            }

            queueStateDao.upsertQueueState(queue.copy(lastUpdatedAt = now))

            val updatedTasks = taskDao.getTasksForDay(currentNode.dayId)
            val allChecked = updatedTasks.isNotEmpty() && updatedTasks.all { it.isCompleted }

            if (allChecked && newCompleted) {
                val nextNode = dayDao.getDay(module.moduleId, currentNode.dayNumber + 1)
                TaskToggleResult.ReadyToAdvance(
                    moduleId = module.moduleId,
                    currentNodeNumber = currentNode.dayNumber,
                    nextNodeNumber = nextNode?.dayNumber,
                    moduleName = module.name
                )
            } else {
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
     * Explicitly advances the queue from the current Node to the next Node (or completes
     * the module on the final Node) after the user confirms.
     */
    suspend fun confirmAdvanceToNextNode(moduleId: String): AdvanceNodeResult {
        val result = database.withTransaction {
            val module = moduleDao.getModuleById(moduleId)
                ?: return@withTransaction AdvanceNodeResult.NotReady("Module not found.")
            val queue = reconcileQueueStateLocked(moduleId)
                ?: return@withTransaction AdvanceNodeResult.NotReady("Queue state unavailable.")
            if (queue.isCompleted) {
                return@withTransaction AdvanceNodeResult.NotReady("Module is already completed.")
            }

            val currentNode = dayDao.getDay(moduleId, queue.currentDayNumber)
                ?: return@withTransaction AdvanceNodeResult.NotReady("Current node not found.")
            val tasks = taskDao.getTasksForDay(currentNode.dayId)
            if (tasks.isEmpty() || !tasks.all { it.isCompleted }) {
                return@withTransaction AdvanceNodeResult.NotReady(
                    "Complete all tasks in Node ${currentNode.dayNumber} before proceeding."
                )
            }

            val now = clock()
            dayDao.updateDayStatus(currentNode.dayId, DayStatus.COMPLETED, now)

            val nextNodeNumber = currentNode.dayNumber + 1
            val nextNode = dayDao.getDay(moduleId, nextNodeNumber)
            if (nextNode != null) {
                dayDao.updateDayStatus(nextNode.dayId, DayStatus.UNLOCKED, null)
                queueStateDao.upsertQueueState(
                    QueueStateEntity(
                        moduleId = moduleId,
                        currentDayNumber = nextNodeNumber,
                        isCompleted = false,
                        lastUpdatedAt = now
                    )
                )
                AdvanceNodeResult.Advanced(
                    completedNodeNumber = currentNode.dayNumber,
                    unlockedNodeNumber = nextNodeNumber
                )
            } else {
                queueStateDao.upsertQueueState(
                    QueueStateEntity(
                        moduleId = moduleId,
                        currentDayNumber = currentNode.dayNumber,
                        isCompleted = true,
                        lastUpdatedAt = now
                    )
                )
                AdvanceNodeResult.ModuleCompleted(
                    moduleName = module.name,
                    totalNodes = module.totalDays
                )
            }
        }

        if (result !is AdvanceNodeResult.NotReady) {
            widgetRefreshCallback.refreshAllWidgets()
        }
        return result
    }

    /**
     * Explicit confirmation-protected reset of an entire module back to Node 1.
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

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeActiveModuleDashboard(): Flow<ActiveModuleDashboard?> {
        return moduleDao.observeActiveModule().flatMapLatest { activeModule ->
            if (activeModule == null) {
                flowOf(null)
            } else {
                queueStateDao.observeQueueState(activeModule.moduleId).flatMapLatest { queueState ->
                    val currentNodeNum = queueState?.currentDayNumber ?: 1
                    val isModuleCompleted = queueState?.isCompleted ?: false
                    dayDao.observeDay(activeModule.moduleId, currentNodeNum).flatMapLatest { currentNode ->
                        val tasksFlow = if (currentNode != null) {
                            taskDao.observeTasksForDay(currentNode.dayId)
                        } else {
                            flowOf(emptyList())
                        }
                        combine(
                            tasksFlow,
                            dayDao.observeCompletedDayCount(activeModule.moduleId),
                            taskDao.observeCompletedTaskCount(activeModule.moduleId)
                        ) { currentNodeTasks, completedNodes, completedTasks ->
                            val nodeCompleted = currentNodeTasks.count { it.isCompleted }
                            val nodeTotal = currentNodeTasks.size
                            ActiveModuleDashboard(
                                module = activeModule,
                                currentDay = currentNode,
                                currentDayTasks = currentNodeTasks,
                                dailyProgress = DailyProgress(
                                    completedTasks = nodeCompleted,
                                    totalTasks = nodeTotal
                                ),
                                overallProgress = OverallProgress(
                                    completedDays = completedNodes,
                                    totalDays = activeModule.totalDays,
                                    completedTasks = completedTasks,
                                    totalTasks = activeModule.totalTasks,
                                    currentDayNumber = currentNodeNum,
                                    isModuleCompleted = isModuleCompleted
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    suspend fun getActiveModuleDashboardSnapshot(): ActiveModuleDashboard? {
        val activeModule = moduleDao.getActiveModule() ?: return null
        val queue = queueStateDao.getQueueState(activeModule.moduleId)
            ?: reconcileQueueState(activeModule.moduleId)
            ?: return null
        val currentNode = dayDao.getDay(activeModule.moduleId, queue.currentDayNumber)
            ?: reconcileQueueState(activeModule.moduleId)?.let { dayDao.getDay(activeModule.moduleId, it.currentDayNumber) }
        val currentNodeTasks = if (currentNode != null) {
            taskDao.getTasksForDay(currentNode.dayId)
        } else {
            emptyList()
        }
        val completedNodes = dayDao.countCompletedDays(activeModule.moduleId)
        val completedTasks = taskDao.countCompletedTasks(activeModule.moduleId)

        return ActiveModuleDashboard(
            module = activeModule,
            currentDay = currentNode,
            currentDayTasks = currentNodeTasks,
            dailyProgress = DailyProgress(
                completedTasks = currentNodeTasks.count { it.isCompleted },
                totalTasks = currentNodeTasks.size
            ),
            overallProgress = OverallProgress(
                completedDays = completedNodes,
                totalDays = activeModule.totalDays,
                completedTasks = completedTasks,
                totalTasks = activeModule.totalTasks,
                currentDayNumber = queue.currentDayNumber,
                isModuleCompleted = queue.isCompleted
            )
        )
    }
}
