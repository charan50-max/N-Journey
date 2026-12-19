package com.firmwarejourney.app.domain.queue

import com.firmwarejourney.app.data.local.dao.CompletionEventDao
import com.firmwarejourney.app.data.local.dao.DailyCompletionCountRow
import com.firmwarejourney.app.domain.model.ContributionCell
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * Computes the offline 365-day GitHub-style contribution calendar grid
 * from CompletionEventEntity history.
 *
 * Purely historical visualization; never controls queue unlocking.
 */
class ContributionGraphCalculator(
    private val completionEventDao: CompletionEventDao,
    private val localDateProvider: () -> LocalDate = { LocalDate.now() }
) {

    /**
     * Returns a list of weeks (each week is a 7-item list Sunday..Saturday)
     * covering at least the previous 365 calendar days ending on [today].
     * Days after [today] in the final week are represented as null.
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
