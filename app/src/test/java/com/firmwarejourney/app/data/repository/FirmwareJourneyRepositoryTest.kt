package com.firmwarejourney.app.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.firmwarejourney.app.data.local.FirmwareJourneyDatabase
import com.firmwarejourney.app.data.local.entity.DayStatus
import com.firmwarejourney.app.data.storage.MarkdownFileStorage
import com.firmwarejourney.app.domain.parser.MarkdownModuleParser
import com.firmwarejourney.app.domain.parser.ParseResult
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class FirmwareJourneyRepositoryTest {

    private lateinit var context: Context
    private lateinit var database: FirmwareJourneyDatabase
    private lateinit var fileStorage: MarkdownFileStorage
    private lateinit var repository: FirmwareJourneyRepository
    private val parser = MarkdownModuleParser()

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, FirmwareJourneyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        fileStorage = MarkdownFileStorage(context)
        repository = FirmwareJourneyRepository(
            database = database,
            fileStorage = fileStorage,
            preferences = null,
            clock = { 1_700_000_000_000L }
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun generateModuleMarkdown(title: String, days: Int, tasksPerDay: Int = 4): ParseResult.Success {
        val md = buildString {
            appendLine("# Module: $title")
            appendLine("> Description: Offline roadmap for $title")
            appendLine("> Total Days: $days")
            appendLine()
            for (d in 1..days) {
                appendLine("## Day $d — Day $d Topic")
                for (t in 1..tasksPerDay) {
                    appendLine("- [ ] Task $t for Day $d — 25 min")
                }
                appendLine()
            }
        }
        return parser.parse(md, "${title.lowercase().replace(' ', '_')}.md") as ParseResult.Success
    }

    @Test
    fun `atomic import of 365-day module populates all days, tasks, private file, and Day 1 unlocked`() = runTest {
        val parsed = generateModuleMarkdown("Embedded Firmware 365", days = 365, tasksPerDay = 4)

        val module = repository.importParsedModule(parsed)

        assertEquals("Embedded Firmware 365", module.name)
        assertEquals(365, module.totalDays)
        assertEquals(1460, module.totalTasks)
        assertTrue(module.isActive)
        assertTrue(File(module.sourceMarkdownPath).exists())

        val days = database.dayDao().getDaysForModule(module.moduleId)
        assertEquals(365, days.size)
        assertEquals(DayStatus.UNLOCKED, days.first().status)
        assertTrue(days.drop(1).all { it.status == DayStatus.LOCKED })

        val totalTasks = database.taskDao().countTotalTasks(module.moduleId)
        assertEquals(1460, totalTasks)
        assertEquals(0, database.taskDao().countCompletedTasks(module.moduleId))

        val queue = database.queueStateDao().getQueueState(module.moduleId)
        assertNotNull(queue)
        assertEquals(1, queue!!.currentDayNumber)
        assertFalse(queue.isCompleted)
    }

    @Test
    fun `multiple modules remain independent and switching never mutates progress`() = runTest {
        val m1 = repository.importParsedModule(generateModuleMarkdown("Module One", days = 3, tasksPerDay = 2))
        val m2 = repository.importParsedModule(generateModuleMarkdown("Module Two", days = 5, tasksPerDay = 3))

        // m2 is active; complete one task in m1 directly and verify switching doesn't alter it
        val m1Day1 = database.dayDao().getDay(m1.moduleId, 1)!!
        val m1Tasks = database.taskDao().getTasksForDay(m1Day1.dayId)
        database.taskDao().updateTaskCompletion(m1Tasks[0].taskId, true, 123456L)

        repository.switchActiveModule(m1.moduleId)
        assertEquals(m1.moduleId, repository.getActiveModule()?.moduleId)
        assertEquals(1, database.taskDao().countCompletedTasks(m1.moduleId))
        assertEquals(0, database.taskDao().countCompletedTasks(m2.moduleId))

        repository.switchActiveModule(m2.moduleId)
        assertEquals(m2.moduleId, repository.getActiveModule()?.moduleId)
        assertEquals(1, database.taskDao().countCompletedTasks(m1.moduleId))
        assertEquals(0, database.taskDao().countCompletedTasks(m2.moduleId))
    }

    @Test
    fun `deleting one module removes only its database rows and private file`() = runTest {
        val m1 = repository.importParsedModule(generateModuleMarkdown("Keep Me", days = 2, tasksPerDay = 2))
        val m2 = repository.importParsedModule(generateModuleMarkdown("Delete Me", days = 2, tasksPerDay = 2))

        val m2File = File(m2.sourceMarkdownPath)
        assertTrue(m2File.exists())

        repository.deleteModule(m2.moduleId)

        assertNull(database.moduleDao().getModuleById(m2.moduleId))
        assertEquals(0, database.dayDao().getDaysForModule(m2.moduleId).size)
        assertEquals(0, database.taskDao().countTotalTasks(m2.moduleId))
        assertFalse(m2File.exists())

        // m1 is completely intact and promoted to active
        assertNotNull(database.moduleDao().getModuleById(m1.moduleId))
        assertEquals(2, database.dayDao().getDaysForModule(m1.moduleId).size)
        assertEquals(4, database.taskDao().countTotalTasks(m1.moduleId))
        assertEquals(m1.moduleId, repository.getActiveModule()?.moduleId)
    }
}
