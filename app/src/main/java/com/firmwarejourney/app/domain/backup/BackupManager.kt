package com.firmwarejourney.app.domain.backup

import androidx.room.withTransaction
import com.firmwarejourney.app.data.local.FirmwareJourneyDatabase
import com.firmwarejourney.app.data.local.entity.CompletionEventEntity
import com.firmwarejourney.app.data.local.entity.ModuleDayEntity
import com.firmwarejourney.app.data.local.entity.ModuleEntity
import com.firmwarejourney.app.data.local.entity.ModuleTaskEntity
import com.firmwarejourney.app.data.local.entity.QueueStateEntity
import com.firmwarejourney.app.data.preferences.AppPreferences
import com.firmwarejourney.app.data.preferences.ThemeMode
import com.firmwarejourney.app.data.storage.MarkdownFileStorage
import com.firmwarejourney.app.domain.parser.MarkdownModuleParser
import com.firmwarejourney.app.domain.queue.WidgetRefreshCallback
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class BackupManager(
    private val database: FirmwareJourneyDatabase,
    private val fileStorage: MarkdownFileStorage,
    private val preferences: AppPreferences? = null,
    private val widgetRefreshCallback: WidgetRefreshCallback = WidgetRefreshCallback.NoOp,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = false
        encodeDefaults = true
    }

    suspend fun createBackupJson(): String {
        val modules = database.moduleDao().getAllModules()
        val days = database.dayDao().getAllDays()
        val tasks = database.taskDao().getAllTasks()
        val queueStates = database.queueStateDao().getAllQueueStates()
        val events = database.completionEventDao().getAllEvents()
        val theme = preferences?.getThemeModeSnapshot() ?: ThemeMode.SYSTEM
        val activeModuleId = preferences?.getActiveModuleIdSnapshot()
            ?: modules.firstOrNull { it.isActive && !it.isArchived }?.moduleId

        val markdownSources = buildMap {
            modules.forEach { module ->
                val raw = fileStorage.readPrivateCopy(module.sourceMarkdownPath)
                if (raw != null) {
                    put(module.moduleId, raw)
                }
            }
        }

        val payload = BackupPayload(
            schemaVersion = BackupPayload.CURRENT_SCHEMA_VERSION,
            exportedAt = clock(),
            themeMode = theme.name,
            activeModuleId = activeModuleId,
            modules = modules.map {
                BackupModule(
                    moduleId = it.moduleId,
                    name = it.name,
                    description = it.description,
                    totalDays = it.totalDays,
                    totalTasks = it.totalTasks,
                    createdAt = it.createdAt,
                    isActive = it.isActive,
                    isArchived = it.isArchived
                )
            },
            days = days.map {
                BackupDay(
                    dayId = it.dayId,
                    moduleId = it.moduleId,
                    dayNumber = it.dayNumber,
                    title = it.title,
                    topic = it.topic,
                    estimatedMinutes = it.estimatedMinutes,
                    status = it.status,
                    completedAt = it.completedAt
                )
            },
            tasks = tasks.map {
                BackupTask(
                    taskId = it.taskId,
                    dayId = it.dayId,
                    moduleId = it.moduleId,
                    title = it.title,
                    description = it.description,
                    estimatedMinutes = it.estimatedMinutes,
                    sortOrder = it.sortOrder,
                    isCompleted = it.isCompleted,
                    completedAt = it.completedAt
                )
            },
            queueStates = queueStates.map {
                BackupQueueState(
                    moduleId = it.moduleId,
                    currentDayNumber = it.currentDayNumber,
                    isCompleted = it.isCompleted,
                    lastUpdatedAt = it.lastUpdatedAt
                )
            },
            completionEvents = events.map {
                BackupCompletionEvent(
                    eventId = it.eventId,
                    moduleId = it.moduleId,
                    taskId = it.taskId,
                    completedAt = it.completedAt,
                    localDate = it.localDate
                )
            },
            markdownSources = markdownSources
        )

        return json.encodeToString(payload)
    }

    fun validateBackupJson(rawJson: String): BackupValidationResult {
        if (rawJson.isBlank()) {
            return BackupValidationResult.Invalid("Backup file is empty.")
        }
        val payload = try {
            json.decodeFromString<BackupPayload>(rawJson)
        } catch (e: Exception) {
            return BackupValidationResult.Invalid("Invalid backup JSON format: ${e.message ?: "parse error"}")
        }

        if (payload.schemaVersion != BackupPayload.CURRENT_SCHEMA_VERSION) {
            return BackupValidationResult.Invalid(
                "Unsupported backup schema version (${payload.schemaVersion}). Expected version ${BackupPayload.CURRENT_SCHEMA_VERSION}."
            )
        }

        val moduleIds = payload.modules.map { it.moduleId }.toSet()
        if (moduleIds.size != payload.modules.size || moduleIds.any { !fileStorage.isSafeModuleId(it) }) {
            return BackupValidationResult.Invalid("Backup contains duplicate or invalid module IDs.")
        }

        val dayIds = payload.days.map { it.dayId }.toSet()
        if (dayIds.size != payload.days.size) {
            return BackupValidationResult.Invalid("Backup contains duplicate day IDs.")
        }

        if (payload.days.any { it.moduleId !in moduleIds }) {
            return BackupValidationResult.Invalid("Backup contains a day referencing a missing module.")
        }

        if (payload.tasks.any { it.moduleId !in moduleIds || it.dayId !in dayIds }) {
            return BackupValidationResult.Invalid("Backup contains a task referencing a missing day or module.")
        }

        val tasksPerDay = payload.tasks.groupBy { it.dayId }
        val overloadedDay = tasksPerDay.entries.firstOrNull { it.value.size > MarkdownModuleParser.MAX_TASKS_PER_DAY }
        if (overloadedDay != null) {
            return BackupValidationResult.Invalid(
                "Backup day ${overloadedDay.key} exceeds maximum of ${MarkdownModuleParser.MAX_TASKS_PER_DAY} tasks."
            )
        }

        if (payload.queueStates.any { it.moduleId !in moduleIds }) {
            return BackupValidationResult.Invalid("Backup contains a queue state referencing a missing module.")
        }

        return BackupValidationResult.Valid(
            BackupPreview(
                payload = payload,
                moduleCount = payload.modules.size,
                taskCount = payload.tasks.size,
                completionEventCount = payload.completionEvents.size
            )
        )
    }

    /**
     * Atomically restores a validated backup into Room.
     * If any step fails, the Room transaction rolls back and existing data is preserved.
     */
    suspend fun restoreBackup(payload: BackupPayload) {
        val savedPaths = mutableMapOf<String, String>()
        for (module in payload.modules) {
            val rawMd = payload.markdownSources[module.moduleId]
            val path = if (rawMd != null) {
                fileStorage.savePrivateCopy(module.moduleId, rawMd)
            } else {
                ""
            }
            savedPaths[module.moduleId] = path
        }

        val moduleEntities = payload.modules.map {
            ModuleEntity(
                moduleId = it.moduleId,
                name = it.name,
                description = it.description,
                totalDays = it.totalDays,
                totalTasks = it.totalTasks,
                createdAt = it.createdAt,
                sourceMarkdownPath = savedPaths[it.moduleId].orEmpty(),
                isActive = it.isActive,
                isArchived = it.isArchived
            )
        }
        val dayEntities = payload.days.map {
            ModuleDayEntity(
                dayId = it.dayId,
                moduleId = it.moduleId,
                dayNumber = it.dayNumber,
                title = it.title,
                topic = it.topic,
                estimatedMinutes = it.estimatedMinutes,
                status = it.status,
                completedAt = it.completedAt
            )
        }
        val taskEntities = payload.tasks.map {
            ModuleTaskEntity(
                taskId = it.taskId,
                dayId = it.dayId,
                moduleId = it.moduleId,
                title = it.title,
                description = it.description,
                estimatedMinutes = it.estimatedMinutes,
                sortOrder = it.sortOrder,
                isCompleted = it.isCompleted,
                completedAt = it.completedAt
            )
        }
        val queueEntities = payload.queueStates.map {
            QueueStateEntity(
                moduleId = it.moduleId,
                currentDayNumber = it.currentDayNumber,
                isCompleted = it.isCompleted,
                lastUpdatedAt = it.lastUpdatedAt
            )
        }
        val eventEntities = payload.completionEvents.map {
            CompletionEventEntity(
                eventId = it.eventId,
                moduleId = it.moduleId,
                taskId = it.taskId,
                completedAt = it.completedAt,
                localDate = it.localDate
            )
        }

        database.withTransaction {
            database.completionEventDao().deleteAllEvents()
            database.moduleDao().deleteAllModules() // CASCADE clears days, tasks, queue_state

            if (moduleEntities.isNotEmpty()) {
                database.moduleDao().insertModules(moduleEntities)
            }
            if (dayEntities.isNotEmpty()) {
                database.dayDao().insertDaysReplace(dayEntities)
            }
            if (taskEntities.isNotEmpty()) {
                database.taskDao().insertTasksReplace(taskEntities)
            }
            if (queueEntities.isNotEmpty()) {
                database.queueStateDao().upsertQueueStates(queueEntities)
            }
            if (eventEntities.isNotEmpty()) {
                database.completionEventDao().insertEvents(eventEntities)
            }
        }

        // Remove any stale private .md files that no longer belong to restored modules
        fileStorage.pruneOrphanedFiles(payload.modules.map { it.moduleId }.toSet())

        preferences?.setThemeMode(ThemeMode.fromString(payload.themeMode))
        preferences?.setActiveModuleId(payload.activeModuleId)
        widgetRefreshCallback.refreshAllWidgets()
    }
}
