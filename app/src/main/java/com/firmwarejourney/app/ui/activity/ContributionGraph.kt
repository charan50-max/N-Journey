package com.firmwarejourney.app.ui.activity

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.firmwarejourney.app.domain.model.ContributionCell
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val CELL_SIZE = 12.dp
private val CELL_GAP = 3.dp
private val DATE_DISPLAY_FORMATTER = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.getDefault())

@Composable
fun ContributionGraphCard(
    weeks: List<List<ContributionCell?>>,
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    var selectedCell by remember { mutableStateOf<ContributionCell?>(null) }
    val scrollState = rememberScrollState()

    // Auto-scroll to the most recent week on first load
    LaunchedEffect(weeks.size) {
        if (weeks.isNotEmpty()) {
            scrollState.scrollTo(scrollState.maxValue)
        }
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Learning Activity",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                val totalEvents = remember(weeks) {
                    weeks.sumOf { week -> week.sumOf { it?.count ?: 0 } }
                }
                Text(
                    text = "$totalEvents tasks (365d)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (weeks.isEmpty()) {
                Text(
                    text = "Complete tasks to build your activity graph.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(modifier = Modifier.fillMaxWidth()) {
                    // Weekday labels column (Sun..Sat; display Mon, Wed, Fri cleanly)
                    Column(
                        modifier = Modifier.padding(top = 18.dp, end = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(CELL_GAP)
                    ) {
                        val labels = listOf("", "Mon", "", "Wed", "", "Fri", "")
                        labels.forEach { dayLabel ->
                            Box(
                                modifier = Modifier.height(CELL_SIZE),
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                if (dayLabel.isNotEmpty()) {
                                    Text(
                                        text = dayLabel,
                                        fontSize = 9.sp,
                                        lineHeight = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // Scrollable week columns with month headers
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(scrollState)
                    ) {
                        // Month labels row
                        Row(horizontalArrangement = Arrangement.spacedBy(CELL_GAP)) {
                            var lastShownMonth = -1
                            weeks.forEach { week ->
                                val firstNonNull = week.firstOrNull { it != null }
                                val monthLabel = if (firstNonNull != null && firstNonNull.date.monthValue != lastShownMonth) {
                                    lastShownMonth = firstNonNull.date.monthValue
                                    firstNonNull.date.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())
                                } else {
                                    ""
                                }
                                Box(
                                    modifier = Modifier
                                        .width(CELL_SIZE)
                                        .height(14.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    if (monthLabel.isNotEmpty()) {
                                        Text(
                                            text = monthLabel,
                                            fontSize = 9.sp,
                                            lineHeight = 10.sp,
                                            maxLines = 1,
                                            softWrap = false,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        // 7-row x N-week grid
                        Row(horizontalArrangement = Arrangement.spacedBy(CELL_GAP)) {
                            weeks.forEach { week ->
                                Column(verticalArrangement = Arrangement.spacedBy(CELL_GAP)) {
                                    week.forEach { cell ->
                                        if (cell == null) {
                                            Spacer(modifier = Modifier.size(CELL_SIZE))
                                        } else {
                                            val isSelected = selectedCell?.date == cell.date
                                            Box(
                                                modifier = Modifier
                                                    .size(CELL_SIZE)
                                                    .clip(RoundedCornerShape(3.dp))
                                                    .background(contributionColor(cell.level, isDark))
                                                    .then(
                                                        if (isSelected) {
                                                            Modifier.border(
                                                                1.5.dp,
                                                                MaterialTheme.colorScheme.onSurface,
                                                                RoundedCornerShape(3.dp)
                                                            )
                                                        } else {
                                                            Modifier
                                                        }
                                                    )
                                                    .clickable { selectedCell = cell }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Selected date tooltip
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

                // Legend row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Less",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    (0..4).forEach { level ->
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(contributionColor(level, isDark))
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                    }
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = "More",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun contributionColor(level: Int, isDark: Boolean): Color {
    return if (isDark) {
        when (level) {
            0 -> Color(0xFF1F242D)
            1 -> Color(0xFF0E4429)
            2 -> Color(0xFF006D32)
            3 -> Color(0xFF26A641)
            else -> Color(0xFF39D353)
        }
    } else {
        when (level) {
            0 -> Color(0xFFEBEDF0)
            1 -> Color(0xFF9BE9A8)
            2 -> Color(0xFF40C463)
            3 -> Color(0xFF30A14E)
            else -> Color(0xFF216E39)
        }
    }
}
