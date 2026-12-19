package com.firmwarejourney.app.domain.queue

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.firmwarejourney.app.data.local.FirmwareJourneyDatabase
import com.firmwarejourney.app.data.local.entity.DayStatus
import com.firmwarejourney.app.data.repository.FirmwareJourneyRepository
import com.firmwarejourney.app.data.storage.MarkdownFileStorage
import com.firmwarejourney.app.domain.parser.MarkdownModuleParser
import com.firmwarejourney.app.domain.parser.ParseResult
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class QueueEngineTest {

    private lateinit var context: Context
    private lateinit var database: FirmwareJourneyDatabase
    private lateinit var repository: FirmwareJourneyRepository
    private lateinit var queueEngine: QueueEngine
    private val parser = MarkdownModuleParser()

    private var currentMillis = 1_700_000_000_000L
    private var currentLocalDate = LocalDate.of(2026, 12, 19)
    private var widgetRefreshCount = 0

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, FirmwareJourneyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = FirmwareJourneyRepository(
            database = database,
            fileStorage = MarkdownFileStorage(context),
            preferences = null,
            clock = { currentMillis }
        )
        widgetRefreshCount = 0
        queueEngine = QueueEngine(
            database = database,
            widgetRefreshCallback = { widgetRefreshCount++ },
            clock = { currentMillis },
            localDateProvider = { currentLocalDate }
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    private suspend fun importSample(title: String = "Firmware Test", days: Int = 3, tasksPerDay: Int = 4): String {
        val md = buildString {
            appendLine("# Module: $title")
            appendLine("> Total Days: $days")
            appendLine()
            for (d in 1..days) {
                appendLine("## Day $d — Day $d Topic")
                for (t in 1..tasksPerDay) {
                    appendLine("- [ ] Day $d Task $t — 25 min")
                }
                appendLine()
            }
        }
        val parsed = parser.parse(md, "test.md") as ParseResult.Success
        return repository.importParsedModule(parsed).moduleId
    }

    @Test
    fun `1_and_2_Day 1 unlocks on import and future days remain locked and non-interactive`() = runTest {
        val moduleId = importSample(days = 3, tasksPerDay = 4)

        val day1 = database.dayDao().getDay(moduleId, 1)!!
        val day2 = database.dayDao().getDay(moduleId, 2)!!
        assertEquals(DayStatus.UNLOCKED, day1.status)
        assertEquals(DayStatus.LOCKED, day2.status)

        // Attempting to toggle a locked Day 2 task must be ignored
        val day2Tasks = database.taskDao().getTasksForDay(day2.dayId)
        val result = queueEngine.toggleTaskCompletion(day2Tasks.first().taskId)
        assertTrue(result is TaskToggleResult.Ignored)
        assertEquals(0, database.taskDao().countCompletedTasks(moduleId))
        assertEquals(0, widgetRefreshCount)
    }

    @Test
    fun `3_and_4_partial completion (1 of 4 and 3 of 4) does not advance queue`() = runTest {
        val moduleId = importSample(days = 3, tasksPerDay = 4)
        val day1 = database.dayDao().getDay(moduleId, 1)!!
        val tasks = database.taskDao().getTasksForDay(day1.dayId)

        // Complete 1 of 4
        val r1 = queueEngine.toggleTaskCompletion(tasks[0].taskId)
        assertTrue(r1 is TaskToggleResult.TaskUpdated)
        assertEquals(1, database.queueStateDao().getQueueState(moduleId)!!.currentDayNumber)
        assertEquals(DayStatus.LOCKED, database.dayDao().getDay(moduleId, 2)!!.status)

        // Complete 2 and 3 of 4
        queueEngine.toggleTaskCompletion(tasks[1].taskId)
        val r3 = queueEngine.toggleTaskCompletion(tasks[2].taskId)
        assertTrue(r3 is TaskToggleResult.TaskUpdated)
        assertEquals(1, database.queueStateDao().getQueueState(moduleId)!!.currentDayNumber)
        assertEquals(DayStatus.LOCKED, database.dayDao().getDay(moduleId, 2)!!.status)

        val snapshot = queueEngine.getActiveModuleDashboardSnapshot()!!
        assertEquals(3, snapshot.dailyProgress.completedTasks)
        assertEquals(4, snapshot.dailyProgress.totalTasks)
        assertEquals(75f, snapshot.dailyProgress.percentage, 0.01f)
    }

    @Test
    fun `5_and_6_completing fourth task immediately marks Day 1 done and unlocks Day 2`() = runTest {
        val moduleId = importSample(days = 3, tasksPerDay = 4)
        val day1 = database.dayDao().getDay(moduleId, 1)!!
        val tasks = database.taskDao().getTasksForDay(day1.dayId)

        queueEngine.toggleTaskCompletion(tasks[0].taskId)
        queueEngine.toggleTaskCompletion(tasks[1].taskId)
        queueEngine.toggleTaskCompletion(tasks[2].taskId)
        val finalResult = queueEngine.toggleTaskCompletion(tasks[3].taskId)

        assertEquals(TaskToggleResult.DayCompleted(completedDayNumber = 1, unlockedDayNumber = 2), finalResult)
        assertEquals(DayStatus.COMPLETED, database.dayDao().getDay(moduleId, 1)!!.status)
        assertEquals(DayStatus.UNLOCKED, database.dayDao().getDay(moduleId, 2)!!.status)
        assertEquals(DayStatus.LOCKED, database.dayDao().getDay(moduleId, 3)!!.status)
        assertEquals(2, database.queueStateDao().getQueueState(moduleId)!!.currentDayNumber)
        assertEquals(4, widgetRefreshCount)

        // Snapshot immediately shows Day 2's checklist at 0/4
        val snapshot = queueEngine.getActiveModuleDashboardSnapshot()!!
        assertEquals(2, snapshot.currentDay!!.dayNumber)
        assertEquals(0, snapshot.dailyProgress.completedTasks)
        assertEquals(4, snapshot.overallProgress.completedTasks)
        assertEquals(1, snapshot.overallProgress.completedDays)
    }

    @Test
    fun `7_queue state reconciles accurately after simulated restart or pointer drift`() = runTest {
        val moduleId = importSample(days = 3, tasksPerDay = 2)
        val day1 = database.dayDao().getDay(moduleId, 1)!!
        val tasks = database.taskDao().getTasksForDay(day1.dayId)
        queueEngine.toggleTaskCompletion(tasks[0].taskId)
        queueEngine.toggleTaskCompletion(tasks[1].taskId)

        // Corrupt queue pointer back to Day 1 artificially
        val corrupted = database.queueStateDao().getQueueState(moduleId)!!.copy(currentDayNumber = 1)
        database.queueStateDao().upsertQueueState(corrupted)

        // Reconciliation restores true position (Day 2) from actual task completion rows
        val reconciled = queueEngine.reconcileQueueState(moduleId)!!
        assertEquals(2, reconciled.currentDayNumber)
        assertFalse(reconciled.isCompleted)
    }

    @Test
    fun `8_multiple modules maintain independent queue positions`() = runTest {
        val m1 = importSample(title = "Module A", days = 3, tasksPerDay = 2)
        val m2 = importSample(title = "Module B", days = 3, tasksPerDay = 2)

        // Complete Day 1 of Module A
        val m1Day1Tasks = database.taskDao().getTasksForDay(database.dayDao().getDay(m1, 1)!!.dayId)
        queueEngine.toggleTaskCompletion(m1Day1Tasks[0].taskId)
        queueEngine.toggleTaskCompletion(m1Day1Tasks[1].taskId)

        assertEquals(2, database.queueStateDao().getQueueState(m1)!!.currentDayNumber)
        assertEquals(1, database.queueStateDao().getQueueState(m2)!!.currentDayNumber)
    }

    @Test
    fun `9_completing final day marks module completed`() = runTest {
        val moduleId = importSample(title = "Short Course", days = 2, tasksPerDay = 2)

        // Complete Day 1
        val d1Tasks = database.taskDao().getTasksForDay(database.dayDao().getDay(moduleId, 1)!!.dayId)
        queueEngine.toggleTaskCompletion(d1Tasks[0].taskId)
        queueEngine.toggleTaskCompletion(d1Tasks[1].taskId)

        // Complete Day 2 (final day)
        val d2Tasks = database.taskDao().getTasksForDay(database.dayDao().getDay(moduleId, 2)!!.dayId)
        queueEngine.toggleTaskCompletion(d2Tasks[0].taskId)
        val result = queueEngine.toggleTaskCompletion(d2Tasks[1].taskId)

        assertEquals(TaskToggleResult.ModuleCompleted("Short Course", 2), result)
        val queue = database.queueStateDao().getQueueState(moduleId)!!
        assertTrue(queue.isCompleted)
        assertEquals(2, queue.currentDayNumber)

        val snapshot = queueEngine.getActiveModuleDashboardSnapshot()!!
        assertTrue(snapshot.overallProgress.isModuleCompleted)
        assertEquals(100f, snapshot.overallProgress.percentage, 0.01f)
        assertEquals(0, snapshot.overallProgress.remainingTasks)
    }

    @Test
    fun `10_calendar date changes never unlock days and multiple queue days can complete on same date`() = runTest {
        val moduleId = importSample(days = 3, tasksPerDay = 2)

        // Advance calendar by 10 days without completing tasks -> still on Day 1
        currentLocalDate = currentLocalDate.plusDays(10)
        val snapshotAfterWait = queueEngine.getActiveModuleDashboardSnapshot()!!
        assertEquals(1, snapshotAfterWait.currentDay!!.dayNumber)
        assertEquals(DayStatus.LOCKED, database.dayDao().getDay(moduleId, 2)!!.status)

        // Complete Day 1 AND Day 2 on the exact same calendar date
        val d1Tasks = database.taskDao().getTasksForDay(database.dayDao().getDay(moduleId, 1)!!.dayId)
        queueEngine.toggleTaskCompletion(d1Tasks[0].taskId)
        queueEngine.toggleTaskCompletion(d1Tasks[1].taskId)

        val d2Tasks = database.taskDao().getTasksForDay(database.dayDao().getDay(moduleId, 2)!!.dayId)
        queueEngine.toggleTaskCompletion(d2Tasks[0].taskId)
        queueEngine.toggleTaskCompletion(d2Tasks[1].taskId)

        assertEquals(3, database.queueStateDao().getQueueState(moduleId)!!.currentDayNumber)
        assertNotNull(database.dayDao().getDay(moduleId, 2)!!.completedAt)
    }

    @Test
    fun `11_unchecking a task on current day updates progress and module reset restores Day 1`() = runTest {
        val moduleId = importSample(days = 2, tasksPerDay = 2)
        val d1Tasks = database.taskDao().getTasksForDay(database.dayDao().getDay(moduleId, 1)!!.dayId)

        queueEngine.toggleTaskCompletion(d1Tasks[0].taskId)
        assertEquals(1, database.taskDao().countCompletedTasks(moduleId))

        // Uncheck
        val uncheck = queueEngine.toggleTaskCompletion(d1Tasks[0].taskId)
        assertEquals(TaskToggleResult.TaskUpdated(d1Tasks[0].taskId, false), uncheck)
        assertEquals(0, database.taskDao().countCompletedTasks(moduleId))

        // Complete Day 1, then reset module
        queueEngine.toggleTaskCompletion(d1Tasks[0].taskId)
        queueEngine.toggleTaskCompletion(d1Tasks[1].taskId)
        assertEquals(2, database.queueStateDao().getQueueState(moduleId)!!.currentDayNumber)

        queueEngine.resetModuleProgress(moduleId)
        assertEquals(1, database.queueStateDao().getQueueState(moduleId)!!.currentDayNumber)
        assertEquals(0, database.taskDao().countCompletedTasks(moduleId))
        assertEquals(DayStatus.UNLOCKED, database.dayDao().getDay(moduleId, 1)!!.status)
        assertEquals(DayStatus.LOCKED, database.dayDao().getDay(moduleId, 2)!!.status)
    }
}
