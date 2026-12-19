package com.firmwarejourney.app.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.firmwarejourney.app.data.local.entity.ModuleDayEntity
import com.firmwarejourney.app.data.local.entity.ModuleTaskEntity
import com.firmwarejourney.app.domain.model.ActiveModuleDashboard
import com.firmwarejourney.app.ui.components.AnimatedProgressBar
import com.firmwarejourney.app.ui.components.TaskChecklistRow
import com.firmwarejourney.app.ui.welcome.WelcomeScreen
import java.util.Locale

@Composable
fun HomeScreen(
    dashboard: ActiveModuleDashboard?,
    completedDays: List<ModuleDayEntity>,
    selectedCompletedDayTasks: Pair<ModuleDayEntity, List<ModuleTaskEntity>>?,
    onToggleTask: (String) -> Unit,
    onProceedToNextNode: () -> Unit = {},
    onCreateModuleClick: () -> Unit,
    onOpenTemplateClick: () -> Unit = {},
    onOpenCompletedDay: (ModuleDayEntity) -> Unit,
    onCloseCompletedDay: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (dashboard == null) {
        WelcomeScreen(
            onCreateModuleClick = onCreateModuleClick,
            onOpenTemplateClick = onOpenTemplateClick,
            modifier = modifier
        )
        return
    }

    var showHistoryDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = dashboard.module.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    if (dashboard.module.description.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = dashboard.module.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2
                        )
                    }
                }
                if (completedDays.isNotEmpty()) {
                    TextButton(onClick = { showHistoryDialog = true }) {
                        Icon(
                            imageVector = Icons.Outlined.History,
                            contentDescription = "Completed days"
                        )
                        Spacer(modifier = Modifier.padding(horizontal = 2.dp))
                        Text("History (${completedDays.size})")
                    }
                }
            }
        }

        if (dashboard.overallProgress.isModuleCompleted) {
            item {
                ModuleCompletedCard(dashboard = dashboard)
            }
        } else {
            val currentDay = dashboard.currentDay
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "NODE ${dashboard.overallProgress.currentDayNumber} / ${dashboard.overallProgress.totalDays}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (currentDay?.estimatedMinutes != null) {
                                Text(
                                    text = "~${currentDay.estimatedMinutes} min",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Text(
                            text = currentDay?.title ?: "Current Node",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )

                        AnimatedProgressBar(
                            fraction = dashboard.dailyProgress.fraction,
                            label = "Node Progress",
                            trailingText = "${dashboard.dailyProgress.completedTasks}/${dashboard.dailyProgress.totalTasks} • ${kotlin.math.round(dashboard.dailyProgress.percentage).toInt()}%"
                        )
                    }
                }
            }

            items(
                items = dashboard.currentDayTasks,
                key = { it.taskId }
            ) { task ->
                TaskChecklistRow(
                    task = task,
                    onToggle = { onToggleTask(task.taskId) }
                )
            }

            // Explicit confirmation button when all tasks in the current Node are checked
            val allCurrentTasksChecked = dashboard.dailyProgress.totalTasks > 0 &&
                dashboard.dailyProgress.completedTasks == dashboard.dailyProgress.totalTasks
            if (allCurrentTasksChecked) {
                item {
                    val isFinalNode = dashboard.overallProgress.currentDayNumber >= dashboard.overallProgress.totalDays
                    val nextNodeNum = dashboard.overallProgress.currentDayNumber + 1
                    Button(
                        onClick = onProceedToNextNode,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Text(
                            text = if (isFinalNode) "Complete Module ✓" else "Proceed to Node $nextNodeNum →",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val overall = dashboard.overallProgress
                    val pct = String.format(Locale.US, "%.1f%%", overall.percentage)
                    AnimatedProgressBar(
                        fraction = overall.fraction,
                        label = "Overall Module Progress",
                        trailingText = pct
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Nodes: ${overall.completedDays} / ${overall.totalDays}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Tasks: ${overall.completedTasks} / ${overall.totalTasks}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showHistoryDialog = false },
            title = { Text("Completed Nodes (Read-Only)") },
            text = {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(completedDays, key = { it.dayId }) { day ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showHistoryDialog = false
                                    onOpenCompletedDay(day)
                                }
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Node ${day.dayNumber}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = day.title,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = "Completed",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        HorizontalDivider()
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHistoryDialog = false }) {
                    Text("Close")
                }
            }
        )
    }

    if (selectedCompletedDayTasks != null) {
        val (day, tasks) = selectedCompletedDayTasks
        AlertDialog(
            onDismissRequest = onCloseCompletedDay,
            title = { Text("Node ${day.dayNumber} — ${day.title}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    tasks.forEach { task ->
                        TaskChecklistRow(
                            task = task,
                            onToggle = {},
                            readOnly = true
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onCloseCompletedDay) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun ModuleCompletedCard(dashboard: ActiveModuleDashboard) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Outlined.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Module Completed",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "You completed all ${dashboard.overallProgress.totalDays} nodes and ${dashboard.overallProgress.totalTasks} tasks in ${dashboard.module.name}.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
