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

    private suspend fun importSample(title: String = "Firmware Test", nodes: Int = 3, tasksPerNode: Int = 4): String {
        val md = buildString {
            appendLine("# Module: $title")
            appendLine("> Total Nodes: $nodes")
            appendLine()
            for (n in 1..nodes) {
                appendLine("## Node $n — Node $n Topic")
                for (t in 1..tasksPerNode) {
                    appendLine("- [ ] Node $n Task $t")
                }
                appendLine()
            }
        }
        val parsed = parser.parse(md, "test.md") as ParseResult.Success
        return repository.importParsedModule(parsed).moduleId
    }

    @Test
    fun `1_and_2_Node 1 unlocks on import and future nodes remain locked and non-interactive`() = runTest {
        val moduleId = importSample(nodes = 3, tasksPerNode = 4)

        val node1 = database.dayDao().getDay(moduleId, 1)!!
        val node2 = database.dayDao().getDay(moduleId, 2)!!
        assertEquals(DayStatus.UNLOCKED, node1.status)
        assertEquals(DayStatus.LOCKED, node2.status)

        val node2Tasks = database.taskDao().getTasksForDay(node2.dayId)
        val result = queueEngine.toggleTaskCompletion(node2Tasks.first().taskId)
        assertTrue(result is TaskToggleResult.Ignored)
        assertEquals(0, database.taskDao().countCompletedTasks(moduleId))
        assertEquals(0, widgetRefreshCount)
    }

    @Test
    fun `3_and_4_partial completion does not advance queue and blocks confirmAdvance`() = runTest {
        val moduleId = importSample(nodes = 3, tasksPerNode = 4)
        val node1 = database.dayDao().getDay(moduleId, 1)!!
        val tasks = database.taskDao().getTasksForDay(node1.dayId)

        queueEngine.toggleTaskCompletion(tasks[0].taskId)
        queueEngine.toggleTaskCompletion(tasks[1].taskId)
        val r3 = queueEngine.toggleTaskCompletion(tasks[2].taskId)
        assertTrue(r3 is TaskToggleResult.TaskUpdated)
        assertEquals(1, database.queueStateDao().getQueueState(moduleId)!!.currentDayNumber)

        val earlyAdvance = queueEngine.confirmAdvanceToNextNode(moduleId)
        assertTrue(earlyAdvance is AdvanceNodeResult.NotReady)
        assertEquals(DayStatus.LOCKED, database.dayDao().getDay(moduleId, 2)!!.status)
    }

    @Test
    fun `5_and_6_accidental 4th task tap stays on Node 1 for undo until explicitly confirmed`() = runTest {
        val moduleId = importSample(nodes = 3, tasksPerNode = 4)
        val node1 = database.dayDao().getDay(moduleId, 1)!!
        val tasks = database.taskDao().getTasksForDay(node1.dayId)

        queueEngine.toggleTaskCompletion(tasks[0].taskId)
        queueEngine.toggleTaskCompletion(tasks[1].taskId)
        queueEngine.toggleTaskCompletion(tasks[2].taskId)
        val fourthResult = queueEngine.toggleTaskCompletion(tasks[3].taskId)

        // Must NOT auto-advance! Returns ReadyToAdvance while staying on Node 1
        assertTrue(fourthResult is TaskToggleResult.ReadyToAdvance)
        val ready = fourthResult as TaskToggleResult.ReadyToAdvance
        assertEquals(1, ready.currentNodeNumber)
        assertEquals(2, ready.nextNodeNumber)
        assertEquals(1, database.queueStateDao().getQueueState(moduleId)!!.currentDayNumber)
        assertEquals(DayStatus.UNLOCKED, database.dayDao().getDay(moduleId, 1)!!.status)
        assertEquals(DayStatus.LOCKED, database.dayDao().getDay(moduleId, 2)!!.status)

        // Accidental tap recovery: user can uncheck the 4th task cleanly!
        val undoResult = queueEngine.toggleTaskCompletion(tasks[3].taskId)
        assertEquals(TaskToggleResult.TaskUpdated(tasks[3].taskId, false), undoResult)
        assertEquals(3, database.taskDao().countCompletedTasks(moduleId))

        // Re-check 4th task and explicitly confirm advancing -> Node 2 unlocks immediately
        queueEngine.toggleTaskCompletion(tasks[3].taskId)
        val advanceResult = queueEngine.confirmAdvanceToNextNode(moduleId)
        assertEquals(AdvanceNodeResult.Advanced(completedNodeNumber = 1, unlockedNodeNumber = 2), advanceResult)
        assertEquals(DayStatus.COMPLETED, database.dayDao().getDay(moduleId, 1)!!.status)
        assertEquals(DayStatus.UNLOCKED, database.dayDao().getDay(moduleId, 2)!!.status)
        assertEquals(2, database.queueStateDao().getQueueState(moduleId)!!.currentDayNumber)

        val snapshot = queueEngine.getActiveModuleDashboardSnapshot()!!
        assertEquals(2, snapshot.currentDay!!.dayNumber)
        assertEquals(0, snapshot.dailyProgress.completedTasks)
        assertEquals(4, snapshot.overallProgress.completedTasks)
        assertEquals(1, snapshot.overallProgress.completedDays)
    }

    @Test
    fun `7_reconcile preserves unconfirmed 4_of_4 node and restores confirmed node after pointer drift`() = runTest {
        val moduleId = importSample(nodes = 3, tasksPerNode = 2)
        val node1 = database.dayDao().getDay(moduleId, 1)!!
        val tasks = database.taskDao().getTasksForDay(node1.dayId)
        queueEngine.toggleTaskCompletion(tasks[0].taskId)
        queueEngine.toggleTaskCompletion(tasks[1].taskId)

        // Before confirmation, reconcile must NOT auto-advance to Node 2
        assertEquals(1, queueEngine.reconcileQueueState(moduleId)!!.currentDayNumber)

        // After confirmation, even if pointer drifts back to 1, reconcile restores Node 2
        queueEngine.confirmAdvanceToNextNode(moduleId)
        val corrupted = database.queueStateDao().getQueueState(moduleId)!!.copy(currentDayNumber = 1)
        database.queueStateDao().upsertQueueState(corrupted)
        assertEquals(2, queueEngine.reconcileQueueState(moduleId)!!.currentDayNumber)
    }

    @Test
    fun `8_multiple modules maintain independent queue positions`() = runTest {
        val m1 = importSample(title = "Module A", nodes = 3, tasksPerNode = 2)
        val m2 = importSample(title = "Module B", nodes = 3, tasksPerNode = 2)

        val m1Tasks = database.taskDao().getTasksForDay(database.dayDao().getDay(m1, 1)!!.dayId)
        queueEngine.toggleTaskCompletion(m1Tasks[0].taskId)
        queueEngine.toggleTaskCompletion(m1Tasks[1].taskId)
        queueEngine.confirmAdvanceToNextNode(m1)

        assertEquals(2, database.queueStateDao().getQueueState(m1)!!.currentDayNumber)
        assertEquals(1, database.queueStateDao().getQueueState(m2)!!.currentDayNumber)
    }

    @Test
    fun `9_confirming final node marks module completed`() = runTest {
        val moduleId = importSample(title = "Short Course", nodes = 2, tasksPerNode = 2)

        val n1Tasks = database.taskDao().getTasksForDay(database.dayDao().getDay(moduleId, 1)!!.dayId)
        queueEngine.toggleTaskCompletion(n1Tasks[0].taskId)
        queueEngine.toggleTaskCompletion(n1Tasks[1].taskId)
        queueEngine.confirmAdvanceToNextNode(moduleId)

        val n2Tasks = database.taskDao().getTasksForDay(database.dayDao().getDay(moduleId, 2)!!.dayId)
        queueEngine.toggleTaskCompletion(n2Tasks[0].taskId)
        val readyFinal = queueEngine.toggleTaskCompletion(n2Tasks[1].taskId)
        assertTrue(readyFinal is TaskToggleResult.ReadyToAdvance)
        assertEquals(null, (readyFinal as TaskToggleResult.ReadyToAdvance).nextNodeNumber)

        val result = queueEngine.confirmAdvanceToNextNode(moduleId)
        assertEquals(AdvanceNodeResult.ModuleCompleted("Short Course", 2), result)
        val queue = database.queueStateDao().getQueueState(moduleId)!!
        assertTrue(queue.isCompleted)

        val snapshot = queueEngine.getActiveModuleDashboardSnapshot()!!
        assertTrue(snapshot.overallProgress.isModuleCompleted)
        assertEquals(100f, snapshot.overallProgress.percentage, 0.01f)
        assertEquals(0, snapshot.overallProgress.remainingTasks)
    }

    @Test
    fun `10_calendar date changes never unlock nodes and multiple nodes can complete on same date`() = runTest {
        val moduleId = importSample(nodes = 3, tasksPerNode = 2)

        currentLocalDate = currentLocalDate.plusDays(10)
        assertEquals(1, queueEngine.getActiveModuleDashboardSnapshot()!!.currentDay!!.dayNumber)
        assertEquals(DayStatus.LOCKED, database.dayDao().getDay(moduleId, 2)!!.status)

        val n1Tasks = database.taskDao().getTasksForDay(database.dayDao().getDay(moduleId, 1)!!.dayId)
        queueEngine.toggleTaskCompletion(n1Tasks[0].taskId)
        queueEngine.toggleTaskCompletion(n1Tasks[1].taskId)
        queueEngine.confirmAdvanceToNextNode(moduleId)

        val n2Tasks = database.taskDao().getTasksForDay(database.dayDao().getDay(moduleId, 2)!!.dayId)
        queueEngine.toggleTaskCompletion(n2Tasks[0].taskId)
        queueEngine.toggleTaskCompletion(n2Tasks[1].taskId)
        queueEngine.confirmAdvanceToNextNode(moduleId)

        assertEquals(3, database.queueStateDao().getQueueState(moduleId)!!.currentDayNumber)
        assertNotNull(database.dayDao().getDay(moduleId, 2)!!.completedAt)
    }

    @Test
    fun `11_module reset restores Node 1 cleanly`() = runTest {
        val moduleId = importSample(nodes = 2, tasksPerNode = 2)
        val n1Tasks = database.taskDao().getTasksForDay(database.dayDao().getDay(moduleId, 1)!!.dayId)
        queueEngine.toggleTaskCompletion(n1Tasks[0].taskId)
        queueEngine.toggleTaskCompletion(n1Tasks[1].taskId)
        queueEngine.confirmAdvanceToNextNode(moduleId)
        assertEquals(2, database.queueStateDao().getQueueState(moduleId)!!.currentDayNumber)

        queueEngine.resetModuleProgress(moduleId)
        assertEquals(1, database.queueStateDao().getQueueState(moduleId)!!.currentDayNumber)
        assertEquals(0, database.taskDao().countCompletedTasks(moduleId))
        assertEquals(DayStatus.UNLOCKED, database.dayDao().getDay(moduleId, 1)!!.status)
        assertEquals(DayStatus.LOCKED, database.dayDao().getDay(moduleId, 2)!!.status)
    }
}
