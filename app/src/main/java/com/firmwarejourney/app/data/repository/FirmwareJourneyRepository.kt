package com.firmwarejourney.app.data.repository

import androidx.room.withTransaction
import com.firmwarejourney.app.data.local.FirmwareJourneyDatabase
import com.firmwarejourney.app.data.local.entity.DayStatus
import com.firmwarejourney.app.data.local.entity.ModuleDayEntity
import com.firmwarejourney.app.data.local.entity.ModuleEntity
import com.firmwarejourney.app.data.local.entity.ModuleTaskEntity
import com.firmwarejourney.app.data.local.entity.QueueStateEntity
import com.firmwarejourney.app.data.preferences.AppPreferences
import com.firmwarejourney.app.data.storage.MarkdownFileStorage
import com.firmwarejourney.app.domain.model.ModuleSummary
import com.firmwarejourney.app.domain.parser.ModuleIdGenerator
import com.firmwarejourney.app.domain.parser.ParseResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.util.UUID

class FirmwareJourneyRepository(
    private val database: FirmwareJourneyDatabase,
    private val fileStorage: MarkdownFileStorage,
    private val preferences: AppPreferences? = null,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {

    private val moduleDao = database.moduleDao()
    private val dayDao = database.dayDao()
    private val taskDao = database.taskDao()
    private val queueStateDao = database.queueStateDao()
    private val completionEventDao = database.completionEventDao()

    fun observeActiveModule(): Flow<ModuleEntity?> = moduleDao.observeActiveModule()

    fun observeAllModules(): Flow<List<ModuleEntity>> = moduleDao.observeAllModules()

    fun observeModuleSummaries(): Flow<List<ModuleSummary>> {
        return combine(
            moduleDao.observeAllModules(),
            queueStateDao.observeAllQueueStates()
        ) { modules, queueStates ->
            val queueByModule = queueStates.associateBy { it.moduleId }
            modules.map { module ->
                val queue = queueByModule[module.moduleId]
                val completedDays = dayDao.countCompletedDays(module.moduleId)
                val completedTasks = taskDao.countCompletedTasks(module.moduleId)
                ModuleSummary(
                    module = module,
                    completedDays = completedDays,
                    completedTasks = completedTasks,
                    currentDayNumber = queue?.currentDayNumber ?: 1,
                    isCompleted = queue?.isCompleted ?: false
                )
            }
        }
    }

    /**
     * Atomically converts a validated Markdown parse result into local Room records
     * and stores a private copy of the original `.md` file.
     *
     * If any step fails, no partial module is created and existing progress is untouched.
     */
    suspend fun importParsedModule(
        parsed: ParseResult.Success,
        activateImmediately: Boolean = true
    ): ModuleEntity {
        val now = clock()
        val moduleId = "module_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val savedPath = fileStorage.savePrivateCopy(moduleId, parsed.rawMarkdown)

        val moduleEntity = ModuleEntity(
            moduleId = moduleId,
            name = parsed.module.title,
            description = parsed.module.description,
            totalDays = parsed.module.totalDays,
            totalTasks = parsed.module.totalTasks,
            createdAt = now,
            sourceMarkdownPath = savedPath,
            isActive = activateImmediately,
            isArchived = false
        )

        val dayEntities = mutableListOf<ModuleDayEntity>()
        val taskEntities = mutableListOf<ModuleTaskEntity>()

        for (day in parsed.module.days) {
            val dayId = ModuleIdGenerator.dayId(moduleId, day.dayNumber)
            dayEntities += ModuleDayEntity(
                dayId = dayId,
                moduleId = moduleId,
                dayNumber = day.dayNumber,
                title = day.title,
                topic = day.topic,
                estimatedMinutes = day.estimatedMinutes,
                status = if (day.dayNumber == 1) DayStatus.UNLOCKED else DayStatus.LOCKED,
                completedAt = null
            )

            for (task in day.tasks) {
                val taskId = ModuleIdGenerator.taskId(moduleId, day.dayNumber, task.sortOrder)
                taskEntities += ModuleTaskEntity(
                    taskId = taskId,
                    dayId = dayId,
                    moduleId = moduleId,
                    title = task.title,
                    description = task.description,
                    estimatedMinutes = task.estimatedMinutes,
                    sortOrder = task.sortOrder,
                    isCompleted = false,
                    completedAt = null
                )
            }
        }

        val initialQueue = QueueStateEntity(
            moduleId = moduleId,
            currentDayNumber = 1,
            isCompleted = false,
            lastUpdatedAt = now
        )

        try {
            database.withTransaction {
                if (activateImmediately) {
                    moduleDao.clearActiveFlags()
                }
                moduleDao.insertModule(moduleEntity)
                dayDao.insertDays(dayEntities)
                taskDao.insertTasks(taskEntities)
                queueStateDao.upsertQueueState(initialQueue)
            }
            if (activateImmediately) {
                preferences?.setActiveModuleId(moduleId)
            }
            return moduleEntity
        } catch (e: Exception) {
            // Rollback private file copy if DB transaction fails
            fileStorage.deletePrivateCopy(savedPath)
            throw e
        }
    }

    /**
     * Switches the active module without modifying any other module's progress.
     */
    suspend fun switchActiveModule(moduleId: String) {
        val target = moduleDao.getModuleById(moduleId) ?: return
        database.withTransaction {
            moduleDao.clearActiveFlags()
            moduleDao.markActive(target.moduleId)
        }
        preferences?.setActiveModuleId(target.moduleId)
    }

    suspend fun setModuleArchived(moduleId: String, archived: Boolean) {
        var newActiveId: String? = null
        database.withTransaction {
            val target = moduleDao.getModuleById(moduleId) ?: return@withTransaction
            moduleDao.setArchived(moduleId, archived)
            if (archived && target.isActive) {
                val fallback = moduleDao.getMostRecentNonArchivedModule()
                if (fallback != null) {
                    moduleDao.markActive(fallback.moduleId)
                    newActiveId = fallback.moduleId
                } else {
                    newActiveId = null
                }
            } else if (!archived && moduleDao.getActiveModule() == null) {
                moduleDao.markActive(moduleId)
                newActiveId = moduleId
            } else {
                newActiveId = moduleDao.getActiveModule()?.moduleId
            }
        }
        preferences?.setActiveModuleId(newActiveId)
    }

    /**
     * Deletes a single module and its private Markdown copy without touching other modules.
     */
    suspend fun deleteModule(moduleId: String) {
        var sourcePath: String? = null
        var newActiveId: String? = null
        database.withTransaction {
            val target = moduleDao.getModuleById(moduleId) ?: return@withTransaction
            sourcePath = target.sourceMarkdownPath
            moduleDao.deleteModuleById(moduleId)
            if (target.isActive) {
                val fallback = moduleDao.getMostRecentNonArchivedModule()
                if (fallback != null) {
                    moduleDao.markActive(fallback.moduleId)
                    newActiveId = fallback.moduleId
                }
            } else {
                newActiveId = moduleDao.getActiveModule()?.moduleId
            }
        }
        sourcePath?.let { fileStorage.deletePrivateCopy(it) }
        preferences?.setActiveModuleId(newActiveId)
    }

    fun observeCompletedDays(moduleId: String): Flow<List<ModuleDayEntity>> =
        dayDao.observeCompletedDays(moduleId)

    suspend fun getTasksForDay(dayId: String): List<ModuleTaskEntity> =
        taskDao.getTasksForDay(dayId)

    suspend fun getActiveModule(): ModuleEntity? = moduleDao.getActiveModule()

    suspend fun getDay(moduleId: String, dayNumber: Int): ModuleDayEntity? =
        dayDao.getDay(moduleId, dayNumber)

    suspend fun getQueueState(moduleId: String): QueueStateEntity? =
        queueStateDao.getQueueState(moduleId)

    suspend fun getAllEvents() = completionEventDao.getAllEvents()
}
