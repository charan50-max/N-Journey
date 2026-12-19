package com.firmwarejourney.app.ui.modules

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.firmwarejourney.app.domain.model.ModuleState
import com.firmwarejourney.app.domain.model.ModuleSummary
import com.firmwarejourney.app.ui.components.AnimatedProgressBar
import java.util.Locale

@Composable
fun ModulesScreen(
    modules: List<ModuleSummary>,
    onCreateModuleClick: () -> Unit,
    onOpenTemplateClick: () -> Unit = {},
    onSwitchActive: (String) -> Unit,
    onToggleArchive: (String, Boolean) -> Unit,
    onDeleteModule: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var pendingDelete by remember { mutableStateOf<ModuleSummary?>(null) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Modules",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Button(
                    onClick = onCreateModuleClick,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(imageVector = Icons.Outlined.Add, contentDescription = null)
                    Text(" Create Module")
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = onOpenTemplateClick,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Get .md Template & AI Roadmap Prompt")
            }
        }

        if (modules.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "No modules imported yet",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Tap '+ Create Module' to import a local .md roadmap file.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(modules, key = { it.module.moduleId }) { summary ->
                ModuleCard(
                    summary = summary,
                    onActivate = { onSwitchActive(summary.module.moduleId) },
                    onToggleArchive = {
                        onToggleArchive(summary.module.moduleId, !summary.module.isArchived)
                    },
                    onDeleteClick = { pendingDelete = summary }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    if (pendingDelete != null) {
        val target = pendingDelete!!
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete Module?") },
            text = {
                Text(
                    "Delete \"${target.module.name}\" and all of its local nodes and progress? Other modules will not be affected."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteModule(target.module.moduleId)
                        pendingDelete = null
                    }
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun ModuleCard(
    summary: ModuleSummary,
    onActivate: () -> Unit,
    onToggleArchive: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val isActive = summary.module.isActive && !summary.module.isArchived
    val stateLabel = when (summary.state) {
        ModuleState.READY -> "Ready"
        ModuleState.IN_PROGRESS -> "In Progress"
        ModuleState.COMPLETED -> "Completed"
        ModuleState.ARCHIVED -> "Archived"
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = summary.module.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = buildString {
                            if (isActive) append("ACTIVE • ")
                            append(stateLabel)
                            append(" • Node ${summary.currentDayNumber}/${summary.module.totalDays}")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isActive) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                Row {
                    IconButton(onClick = onToggleArchive) {
                        Icon(
                            imageVector = if (summary.module.isArchived) {
                                Icons.Outlined.Unarchive
                            } else {
                                Icons.Outlined.Archive
                            },
                            contentDescription = if (summary.module.isArchived) "Unarchive" else "Archive"
                        )
                    }
                    IconButton(onClick = onDeleteClick) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete module"
                        )
                    }
                }
            }

            AnimatedProgressBar(
                fraction = summary.overallFraction,
                label = "${summary.completedDays}/${summary.module.totalDays} nodes • ${summary.completedTasks}/${summary.module.totalTasks} tasks",
                trailingText = String.format(Locale.US, "%.1f%%", summary.overallPercentage)
            )

            if (!isActive && !summary.module.isArchived) {
                OutlinedButton(
                    onClick = onActivate,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Set as Active Module")
                }
            }
        }
    }
}
