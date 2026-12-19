package com.firmwarejourney.app.domain.backup

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.firmwarejourney.app.data.local.FirmwareJourneyDatabase
import com.firmwarejourney.app.data.repository.FirmwareJourneyRepository
import com.firmwarejourney.app.data.storage.MarkdownFileStorage
import com.firmwarejourney.app.domain.parser.MarkdownModuleParser
import com.firmwarejourney.app.domain.parser.ParseResult
import com.firmwarejourney.app.domain.queue.QueueEngine
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class BackupManagerTest {

    private lateinit var context: Context
    private lateinit var database: FirmwareJourneyDatabase
    private lateinit var fileStorage: MarkdownFileStorage
    private lateinit var repository: FirmwareJourneyRepository
    private lateinit var queueEngine: QueueEngine
    private lateinit var backupManager: BackupManager
    private val parser = MarkdownModuleParser()

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, FirmwareJourneyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        fileStorage = MarkdownFileStorage(context)
        repository = FirmwareJourneyRepository(database, fileStorage, null)
        queueEngine = QueueEngine(
            database = database,
            localDateProvider = { LocalDate.of(2026, 12, 19) }
        )
        backupManager = BackupManager(database, fileStorage, null)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `full export and restore round-trip preserves modules, tasks, queue state, and completion events`() = runTest {
        val md = """
            # Module: Embedded Systems
            > Description: Local test roadmap
            ## Day 1 — C Fundamentals
            - [ ] Task A — 20 min
            - [ ] Task B — 20 min
            ## Day 2 — GPIO
            - [ ] Task C — 30 min
        """.trimIndent()
        val parsed = parser.parse(md, "embedded.md") as ParseResult.Success
        val module = repository.importParsedModule(parsed)

        // Complete Node 1 and confirm advancing so queue advances to Node 2 and logs 2 completion events
        val d1Tasks = database.taskDao().getTasksForDay(database.dayDao().getDay(module.moduleId, 1)!!.dayId)
        queueEngine.toggleTaskCompletion(d1Tasks[0].taskId)
        queueEngine.toggleTaskCompletion(d1Tasks[1].taskId)
        queueEngine.confirmAdvanceToNextNode(module.moduleId)

        val backupJson = backupManager.createBackupJson()

        // Wipe database completely
        database.completionEventDao().deleteAllEvents()
        database.moduleDao().deleteAllModules()
        assertEquals(0, database.moduleDao().getAllModules().size)

        // Validate and restore
        val validation = backupManager.validateBackupJson(backupJson)
        assertTrue("Expected valid backup, got $validation", validation is BackupValidationResult.Valid)
        val valid = validation as BackupValidationResult.Valid
        assertEquals(1, valid.preview.moduleCount)
        assertEquals(3, valid.preview.taskCount)
        assertEquals(2, valid.preview.completionEventCount)

        backupManager.restoreBackup(valid.preview.payload)

        // Verify exact state restored
        val restoredModule = database.moduleDao().getModuleById(module.moduleId)!!
        assertEquals("Embedded Systems", restoredModule.name)
        assertEquals(2, database.queueStateDao().getQueueState(module.moduleId)!!.currentDayNumber)
        assertEquals(2, database.taskDao().countCompletedTasks(module.moduleId))
        assertEquals(2, database.completionEventDao().getAllEvents().size)
        assertTrue(fileStorage.readPrivateCopy(restoredModule.sourceMarkdownPath)!!.contains("C Fundamentals"))
    }

    @Test
    fun `invalid or corrupt backups are rejected without modifying existing database`() = runTest {
        val md = """
            # Module: Existing Data
            ## Day 1 — Intro
            - [ ] Keep this safe
        """.trimIndent()
        val module = repository.importParsedModule(parser.parse(md, "keep.md") as ParseResult.Success)

        assertTrue(backupManager.validateBackupJson("") is BackupValidationResult.Invalid)
        assertTrue(backupManager.validateBackupJson("{not valid json") is BackupValidationResult.Invalid)
        assertTrue(
            backupManager.validateBackupJson(
                """{"schemaVersion":99,"exportedAt":1,"themeMode":"DARK","activeModuleId":null,"modules":[],"days":[],"tasks":[],"queueStates":[],"completionEvents":[]}"""
            ) is BackupValidationResult.Invalid
        )

        // Existing module remains completely untouched
        assertEquals(module.moduleId, database.moduleDao().getActiveModule()?.moduleId)
    }

    @Test
    fun `path traversal moduleId in malicious backup JSON is rejected`() = runTest {
        val maliciousJson = """
            {
              "schemaVersion": 1,
              "exportedAt": 1700000000000,
              "themeMode": "SYSTEM",
              "activeModuleId": "../../evil",
              "modules": [{
                "moduleId": "../../evil",
                "name": "Evil",
                "description": "",
                "totalDays": 1,
                "totalTasks": 1,
                "createdAt": 1700000000000,
                "isActive": true,
                "isArchived": false
              }],
              "days": [],
              "tasks": [],
              "queueStates": [],
              "completionEvents": []
            }
        """.trimIndent()

        val result = backupManager.validateBackupJson(maliciousJson)
        assertTrue("Expected Invalid for path traversal moduleId", result is BackupValidationResult.Invalid)
    }
}
