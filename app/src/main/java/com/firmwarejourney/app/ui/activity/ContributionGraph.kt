package com.firmwarejourney.app.ui.activity

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.firmwarejourney.app.domain.model.ContributionCell
import com.firmwarejourney.app.domain.queue.MonthlyContributionCalendar
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val MONTH_HEADER_FORMATTER = DateTimeFormatter.ofPattern("MMMM, yyyy", Locale.getDefault())
private val DATE_DISPLAY_FORMATTER = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.getDefault())
private val WEEKDAY_HEADERS = listOf("S", "M", "T", "W", "T", "F", "S")

@Composable
fun ContributionGraphCard(
    months: List<MonthlyContributionCalendar>,
    firstLaunchDate: LocalDate,
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val today = remember { LocalDate.now() }
    var selectedDate by remember { mutableStateOf<LocalDate?>(null) }
    val selectedCell = remember(months, selectedDate) {
        selectedDate?.let { date ->
            months.asSequence()
                .flatMap { it.weeks.asSequence() }
                .flatten()
                .filterNotNull()
                .firstOrNull { it.date == date }
        }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Title + GitHub-style intensity legend
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Learning Activity",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Since ${firstLaunchDate.format(DATE_DISPLAY_FORMATTER)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Less",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    (0..4).forEach { level ->
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(githubGreenShade(level, isDark))
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                    }
                    Text(
                        text = "More",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Sticky-style S M T W T F S header row (Flo style)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                WEEKDAY_HEADERS.forEach { dayLetter ->
                    Text(
                        text = dayLetter,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Selected date inspection banner
            selectedCell?.let { cell ->
                val taskWord = if (cell.count == 1) "task" else "tasks"
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "${cell.date.format(DATE_DISPLAY_FORMATTER)} — ${cell.count} $taskWord completed",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            // Monthly calendar grids (most recent month first, or chronological starting from install date)
            months.forEachIndexed { index, monthCal ->
                if (index > 0) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }

                Text(
                    text = monthCal.yearMonth.format(MONTH_HEADER_FORMATTER),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    monthCal.weeks.forEach { week ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            week.forEach { cell ->
                                if (cell == null) {
                                    Spacer(modifier = Modifier.weight(1f))
                                } else {
                                    val isToday = cell.date == today
                                    val isFuture = cell.date.isAfter(today)
                                    val isBeforeInstall = cell.date.isBefore(firstLaunchDate)
                                    val isSelected = selectedDate == cell.date

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        if (isToday) {
                                            Text(
                                                text = "TODAY",
                                                fontSize = 8.sp,
                                                lineHeight = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                        }

                                        val bgColor = when {
                                            isFuture || isBeforeInstall -> Color.Transparent
                                            else -> githubGreenShade(cell.level, isDark)
                                        }

                                        val textColor = when {
                                            isFuture || isBeforeInstall ->
                                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                            cell.level >= 2 -> Color.White
                                            cell.level == 1 && !isDark -> Color(0xFF064E3B)
                                            else -> MaterialTheme.colorScheme.onSurface
                                        }

                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(1f)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(bgColor)
                                                .then(
                                                    when {
                                                        isSelected -> Modifier.border(
                                                            1.8.dp,
                                                            MaterialTheme.colorScheme.onSurface,
                                                            RoundedCornerShape(8.dp)
                                                        )
                                                        isToday -> Modifier.border(
                                                            1.5.dp,
                                                            MaterialTheme.colorScheme.primary,
                                                            RoundedCornerShape(8.dp)
                                                        )
                                                        else -> Modifier
                                                    }
                                                )
                                                .then(
                                                    if (!isFuture && !isBeforeInstall) {
                                                        Modifier.clickable { selectedDate = cell.date }
                                                    } else {
                                                        Modifier
                                                    }
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = cell.date.dayOfMonth.toString(),
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = if (isToday || cell.level > 0) {
                                                    FontWeight.SemiBold
                                                } else {
                                                    FontWeight.Normal
                                                },
                                                color = textColor
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun githubGreenShade(level: Int, isDark: Boolean): Color {
    return if (isDark) {
        when (level) {
            0 -> Color(0xFF1A1E26)
            1 -> Color(0xFF0E4429)
            2 -> Color(0xFF006D32)
            3 -> Color(0xFF26A641)
            else -> Color(0xFF39D353)
        }
    } else {
        when (level) {
            0 -> Color(0xFFF1F5F9)
            1 -> Color(0xFF9BE9A8)
            2 -> Color(0xFF40C463)
            3 -> Color(0xFF30A14E)
            else -> Color(0xFF216E39)
        }
    }
}
