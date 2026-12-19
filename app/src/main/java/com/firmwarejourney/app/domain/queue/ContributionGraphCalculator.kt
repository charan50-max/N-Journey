package com.firmwarejourney.app.domain.queue

import com.firmwarejourney.app.data.local.dao.CompletionEventDao
import com.firmwarejourney.app.data.local.dao.DailyCompletionCountRow
import com.firmwarejourney.app.domain.model.ContributionCell
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

data class MonthlyContributionCalendar(
    val yearMonth: YearMonth,
    val weeks: List<List<ContributionCell?>>
)

/**
 * Computes offline contribution calendars from CompletionEventEntity history.
 *
 * Purely historical visualization; never controls queue unlocking.
 */
class ContributionGraphCalculator(
    private val completionEventDao: CompletionEventDao,
    private val localDateProvider: () -> LocalDate = { LocalDate.now() }
) {

    /**
     * Flo-style monthly calendar starting from the month the user first installed
     * the app ([firstLaunchDate]) up to the current month, with 7-column Sunday..Saturday
     * rows and GitHub-style rounded square intensity levels.
     */
    fun observeMonthlyCalendars(firstLaunchDate: LocalDate): Flow<List<MonthlyContributionCalendar>> {
        val today = localDateProvider()
        val effectiveStart = if (firstLaunchDate.isAfter(today)) today else firstLaunchDate
        val queryStart = effectiveStart.withDayOfMonth(1)
        return completionEventDao.observeDailyCountsSince(queryStart.toString()).map { rows ->
            buildMonthlyCalendars(
                rows = rows,
                firstLaunchDate = effectiveStart,
                today = today
            )
        }
    }

    fun buildMonthlyCalendars(
        rows: List<DailyCompletionCountRow>,
        firstLaunchDate: LocalDate,
        today: LocalDate
    ): List<MonthlyContributionCalendar> {
        val countsByDate = rows.associate { it.localDate to it.count }
        val startMonth = YearMonth.from(if (firstLaunchDate.isAfter(today)) today else firstLaunchDate)
        val endMonth = YearMonth.from(today)

        val result = mutableListOf<MonthlyContributionCalendar>()
        var monthCursor = startMonth
        while (!monthCursor.isAfter(endMonth)) {
            val firstDayOfMonth = monthCursor.atDay(1)
            val daysInMonth = monthCursor.lengthOfMonth()
            // Sunday = 0, Monday = 1, ..., Saturday = 6
            val leadingBlanks = firstDayOfMonth.dayOfWeek.value % 7

            val flatCells = mutableListOf<ContributionCell?>()
            repeat(leadingBlanks) { flatCells += null }
            for (dayNum in 1..daysInMonth) {
                val date = monthCursor.atDay(dayNum)
                val count = countsByDate[date.toString()] ?: 0
                flatCells += ContributionCell(date = date, count = count)
            }
            while (flatCells.size % 7 != 0) {
                flatCells += null
            }

            result += MonthlyContributionCalendar(
                yearMonth = monthCursor,
                weeks = flatCells.chunked(7)
            )
            monthCursor = monthCursor.plusMonths(1)
        }
        return result
    }

    /**
     * Legacy 365-day continuous weeks grid (retained for analytics & test coverage).
     */
    fun observeContributionWeeks(): Flow<List<List<ContributionCell?>>> {
        val today = localDateProvider()
        val startDate = computeGridStartDate(today)
        return completionEventDao.observeDailyCountsSince(startDate.toString()).map { rows ->
            buildWeeksGrid(rows = rows, today = today)
        }
    }

    fun computeGridStartDate(today: LocalDate): LocalDate {
        val yearAgo = today.minusDays(364)
        return yearAgo.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))
    }

    fun buildWeeksGrid(
        rows: List<DailyCompletionCountRow>,
        today: LocalDate
    ): List<List<ContributionCell?>> {
        val countsByDate = rows.associate { it.localDate to it.count }
        val gridStart = computeGridStartDate(today)
        val gridEnd = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY))

        val weeks = mutableListOf<List<ContributionCell?>>()
        var cursor = gridStart
        while (!cursor.isAfter(gridEnd)) {
            val week = mutableListOf<ContributionCell?>()
            for (dayOffset in 0 until 7) {
                val date = cursor.plusDays(dayOffset.toLong())
                if (date.isAfter(today)) {
                    week += null
                } else {
                    val count = countsByDate[date.toString()] ?: 0
                    week += ContributionCell(date = date, count = count)
                }
            }
            weeks += week
            cursor = cursor.plusWeeks(1)
        }
        return weeks
    }
}
