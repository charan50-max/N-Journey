package com.firmwarejourney.app.domain.queue

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.firmwarejourney.app.data.local.FirmwareJourneyDatabase
import com.firmwarejourney.app.data.local.dao.DailyCompletionCountRow
import com.firmwarejourney.app.data.repository.FirmwareJourneyRepository
import com.firmwarejourney.app.data.storage.MarkdownFileStorage
import com.firmwarejourney.app.domain.model.ContributionCell
import com.firmwarejourney.app.domain.model.DailyProgress
import com.firmwarejourney.app.domain.model.OverallProgress
import com.firmwarejourney.app.domain.parser.MarkdownModuleParser
import com.firmwarejourney.app.domain.parser.ParseResult
import kotlinx.coroutines.flow.first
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
class ProgressAndContributionTest {

    private lateinit var context: Context
    private lateinit var database: FirmwareJourneyDatabase
    private lateinit var repository: FirmwareJourneyRepository
    private val parser = MarkdownModuleParser()

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, FirmwareJourneyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = FirmwareJourneyRepository(
            database = database,
            fileStorage = MarkdownFileStorage(context),
            preferences = null
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `daily and overall progress calculations handle normal and empty edge cases`() {
        assertEquals(0f, DailyProgress(0, 0).percentage, 0.001f)
        assertEquals(50f, DailyProgress(2, 4).percentage, 0.001f)
        assertEquals(100f, DailyProgress(3, 3).percentage, 0.001f)

        val overall = OverallProgress(
            completedDays = 42,
            totalDays = 365,
            completedTasks = 165,
            totalTasks = 1460,
            currentDayNumber = 43,
            isModuleCompleted = false
        )
        assertEquals(11.30f, overall.percentage, 0.05f)
        assertEquals(1295, overall.remainingTasks)

        val emptyOverall = OverallProgress(0, 0, 0, 0, 1, false)
        assertEquals(0f, emptyOverall.percentage, 0.001f)
        assertEquals(0, emptyOverall.remainingTasks)
    }

    @Test
    fun `contribution level thresholds match 0, 1, 2, 3, and 4+`() {
        val date = LocalDate.of(2026, 12, 19)
        assertEquals(0, ContributionCell(date, 0).level)
        assertEquals(1, ContributionCell(date, 1).level)
        assertEquals(2, ContributionCell(date, 2).level)
        assertEquals(3, ContributionCell(date, 3).level)
        assertEquals(4, ContributionCell(date, 4).level)
        assertEquals(4, ContributionCell(date, 9).level)
    }

    @Test
    fun `completion events record by localDate, reverse on uncheck, and never inflate on reads`() = runTest {
        var fakeDate = LocalDate.of(2026, 12, 18)
        var fakeClock = 1_700_000_000_000L
        val engine = QueueEngine(
            database = database,
            clock = { fakeClock++ },
            localDateProvider = { fakeDate }
        )
        val md = """
            # Module: Firmware
            ## Day 1 — C Basics
            - [ ] Task 1
            - [ ] Task 2
            - [ ] Task 3
            - [ ] Task 4
        """.trimIndent()
        val parsed = parser.parse(md, "fw.md") as ParseResult.Success
        val module = repository.importParsedModule(parsed)
        val tasks = database.taskDao().getTasksForDay(database.dayDao().getDay(module.moduleId, 1)!!.dayId)

        // Day A: complete 2 tasks
        engine.toggleTaskCompletion(tasks[0].taskId)
        engine.toggleTaskCompletion(tasks[1].taskId)

        // Uncheck Task 1 on next day -> reverses the Dec 18 event, then re-complete logs on Dec 19
        fakeDate = LocalDate.of(2026, 12, 19)
        engine.toggleTaskCompletion(tasks[0].taskId) // uncheck (-1 event from Dec 18)
        engine.toggleTaskCompletion(tasks[0].taskId) // re-complete (+1 event on Dec 19)
        engine.toggleTaskCompletion(tasks[2].taskId) // complete (+1 event on Dec 19)

        // Multiple reads must never inflate events
        engine.getActiveModuleDashboardSnapshot()
        engine.getActiveModuleDashboardSnapshot()

        val calc = ContributionGraphCalculator(
            completionEventDao = database.completionEventDao(),
            localDateProvider = { LocalDate.of(2026, 12, 19) }
        )
        val weeks = calc.observeContributionWeeks().first()
        val allCells = weeks.flatten().filterNotNull()

        assertTrue("Expected at least 365 days in grid, got ${allCells.size}", allCells.size >= 365)
        assertEquals(1, allCells.first { it.date == LocalDate.of(2026, 12, 18) }.count)
        assertEquals(2, allCells.first { it.date == LocalDate.of(2026, 12, 19) }.count)
        assertEquals(0, allCells.first { it.date == LocalDate.of(2026, 12, 17) }.count)
    }

    @Test
    fun `undoing all tasks reverses calendar activity back to zero even after repeated toggles`() = runTest {
        val today = LocalDate.of(2026, 12, 19)
        var fakeClock = 1_700_000_000_000L
        val engine = QueueEngine(
            database = database,
            clock = { fakeClock++ },
            localDateProvider = { today }
        )
        val md = """
            # Module: Firmware
            ## Node 1 — C Basics
            - [ ] Task 1
            - [ ] Task 2
            - [ ] Task 3
        """.trimIndent()
        val parsed = parser.parse(md, "fw.md") as ParseResult.Success
        val module = repository.importParsedModule(parsed)
        val tasks = database.taskDao().getTasksForDay(database.dayDao().getDay(module.moduleId, 1)!!.dayId)

        val calc = ContributionGraphCalculator(
            completionEventDao = database.completionEventDao(),
            localDateProvider = { today }
        )

        // Toggle check/uncheck repeatedly (9 total completions, all subsequently undone)
        repeat(3) {
            tasks.forEach { engine.toggleTaskCompletion(it.taskId) }
            tasks.forEach { engine.toggleTaskCompletion(it.taskId) }
        }

        assertEquals(0, database.taskDao().countCompletedTasks(module.moduleId))
        assertEquals(0, database.completionEventDao().getAllEvents().size)

        val months = calc.observeMonthlyCalendars(today).first()
        val todayCell = months.flatMap { it.weeks }.flatten().filterNotNull().first { it.date == today }
        assertEquals(0, todayCell.count)
        assertEquals(0, todayCell.level)
    }

    @Test
    fun `undoing a task after history-preserving reset only removes the latest event`() = runTest {
        var fakeDate = LocalDate.of(2026, 12, 18)
        var fakeClock = 1_700_000_000_000L
        val engine = QueueEngine(
            database = database,
            clock = { fakeClock++ },
            localDateProvider = { fakeDate }
        )
        val md = """
            # Module: Firmware
            ## Node 1 — C Basics
            - [ ] Task 1
            - [ ] Task 2
        """.trimIndent()
        val parsed = parser.parse(md, "fw.md") as ParseResult.Success
        val module = repository.importParsedModule(parsed)
        val tasks = database.taskDao().getTasksForDay(database.dayDao().getDay(module.moduleId, 1)!!.dayId)

        // Complete Node 1 on Dec 18, then reset while preserving historical events
        engine.toggleTaskCompletion(tasks[0].taskId)
        engine.toggleTaskCompletion(tasks[1].taskId)
        engine.confirmAdvanceToNextNode(module.moduleId)
        engine.resetModuleProgress(module.moduleId, clearContributionHistory = false)

        // On Dec 19, check and immediately undo Task 1
        fakeDate = LocalDate.of(2026, 12, 19)
        engine.toggleTaskCompletion(tasks[0].taskId)
        engine.toggleTaskCompletion(tasks[0].taskId)

        val calc = ContributionGraphCalculator(
            completionEventDao = database.completionEventDao(),
            localDateProvider = { LocalDate.of(2026, 12, 19) }
        )
        val months = calc.observeMonthlyCalendars(LocalDate.of(2026, 12, 18)).first()
        val cells = months.flatMap { it.weeks }.flatten().filterNotNull()
        assertEquals(2, cells.first { it.date == LocalDate.of(2026, 12, 18) }.count)
        assertEquals(0, cells.first { it.date == LocalDate.of(2026, 12, 19) }.count)
    }

    @Test
    fun `contribution grid aligns weeks cleanly to 7-day columns`() {
        val calc = ContributionGraphCalculator(
            completionEventDao = database.completionEventDao(),
            localDateProvider = { LocalDate.of(2026, 12, 19) }
        )
        val grid = calc.buildWeeksGrid(
            rows = listOf(DailyCompletionCountRow("2026-12-19", 5)),
            today = LocalDate.of(2026, 12, 19)
        )
        assertTrue(grid.all { it.size == 7 })
        val dec19 = grid.flatten().filterNotNull().first { it.date == LocalDate.of(2026, 12, 19) }
        assertEquals(5, dec19.count)
        assertEquals(4, dec19.level)
    }

    @Test
    fun `monthly Flo-style calendar starts from firstLaunchDate month through current month`() {
        val calc = ContributionGraphCalculator(
            completionEventDao = database.completionEventDao(),
            localDateProvider = { LocalDate.of(2027, 1, 10) }
        )
        val months = calc.buildMonthlyCalendars(
            rows = listOf(
                DailyCompletionCountRow("2026-12-19", 3),
                DailyCompletionCountRow("2027-01-05", 4)
            ),
            firstLaunchDate = LocalDate.of(2026, 12, 19),
            today = LocalDate.of(2027, 1, 10)
        )
        assertEquals(2, months.size)
        assertEquals(java.time.YearMonth.of(2026, 12), months[0].yearMonth)
        assertEquals(java.time.YearMonth.of(2027, 1), months[1].yearMonth)
        assertTrue(months.all { m -> m.weeks.all { it.size == 7 } })
        val dec19 = months[0].weeks.flatten().filterNotNull().first { it.date == LocalDate.of(2026, 12, 19) }
        assertEquals(3, dec19.count)
        assertEquals(3, dec19.level)
    }
}
