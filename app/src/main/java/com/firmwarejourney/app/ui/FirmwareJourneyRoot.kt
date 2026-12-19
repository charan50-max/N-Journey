package com.firmwarejourney.app.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.firmwarejourney.app.ui.activity.ActivityScreen
import com.firmwarejourney.app.ui.components.ActivityLoadingSkeleton
import com.firmwarejourney.app.ui.components.HomeLoadingSkeleton
import com.firmwarejourney.app.ui.components.ImportErrorDialog
import com.firmwarejourney.app.ui.components.ImportPreviewDialog
import com.firmwarejourney.app.ui.components.ModulesLoadingSkeleton
import com.firmwarejourney.app.ui.components.TemplateAndPromptDialog
import com.firmwarejourney.app.ui.home.HomeScreen
import com.firmwarejourney.app.ui.modules.ModulesScreen
import com.firmwarejourney.app.ui.onboarding.OnboardingWalkthrough
import com.firmwarejourney.app.ui.settings.SettingsScreen
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private enum class TopLevelDestination(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    HOME("home", "Home", Icons.Outlined.CheckBox),
    MODULES("modules", "Modules", Icons.Outlined.FolderCopy),
    ACTIVITY("activity", "Activity", Icons.Outlined.BarChart),
    SETTINGS("settings", "Settings", Icons.Outlined.Settings)
}

@Composable
fun FirmwareJourneyRoot(
    viewModel: MainViewModel
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val dashboardState by viewModel.activeDashboardState.collectAsStateWithLifecycle()
    val modulesState by viewModel.moduleSummariesState.collectAsStateWithLifecycle()
    val monthlyCalendarsState by viewModel.monthlyContributionCalendarsState.collectAsStateWithLifecycle()
    val firstLaunchDate by viewModel.firstLaunchDate.collectAsStateWithLifecycle()
    val completedDays by viewModel.completedDaysForActiveModule.collectAsStateWithLifecycle()
    val selectedCompletedDayTasks by viewModel.selectedCompletedDayTasks.collectAsStateWithLifecycle()
    val importDialogState by viewModel.importDialogState.collectAsStateWithLifecycle()
    val isImporting by viewModel.isImporting.collectAsStateWithLifecycle()
    val restoreDialogState by viewModel.restoreDialogState.collectAsStateWithLifecycle()
    val advancePromptState by viewModel.advancePromptState.collectAsStateWithLifecycle()
    val availableUpdate by viewModel.availableUpdate.collectAsStateWithLifecycle()
    val onboardingState by viewModel.onboardingCompletedState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showTemplateDialog by remember { mutableStateOf(false) }

    // Show interactive onboarding walkthrough on first launch (or when replayed from Settings)
    if (onboardingState is UiLoadState.Ready && !(onboardingState as UiLoadState.Ready<Boolean>).data) {
        OnboardingWalkthrough(onFinish = viewModel::completeOnboarding)
        return
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // SAF picker for .md module creation (strict .md extension enforced in MarkdownFileValidator)
    val markdownPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.handlePickedMarkdownUri(uri)
        }
    }

    // SAF saver for local JSON progress backup (strictly under Settings, not module creation)
    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.exportBackupToUri(uri)
        }
    }

    // SAF picker for restoring local JSON progress backup
    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.inspectBackupUriForRestore(uri)
        }
    }

    val launchMarkdownPicker = {
        markdownPickerLauncher.launch(arrayOf("*/*"))
    }

    val launchExportBackup = {
        val dateStamp = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)
        exportBackupLauncher.launch("firmware_journey_backup_$dateStamp.json")
    }

    val launchRestoreBackup = {
        restoreBackupLauncher.launch(arrayOf("application/json", "*/*"))
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            Column {
                availableUpdate?.let { update ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Update available: N-Journey v${update.latestVersion}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "Download directly from GitHub",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                )
                            }
                            TextButton(
                                onClick = {
                                    runCatching {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(update.downloadUrl))
                                        context.startActivity(intent)
                                    }
                                }
                            ) {
                                Text("Update", fontWeight = FontWeight.Bold)
                            }
                            IconButton(onClick = viewModel::dismissUpdateBanner) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Dismiss update banner",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }
                NavigationBar {
                    TopLevelDestination.entries.forEach { destination ->
                        NavigationBarItem(
                            selected = currentRoute == destination.route,
                            onClick = {
                                navController.navigate(destination.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(destination.icon, contentDescription = destination.label) },
                            label = { Text(destination.label) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = TopLevelDestination.HOME.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(TopLevelDestination.HOME.route) {
                when (val state = dashboardState) {
                    is UiLoadState.Loading -> HomeLoadingSkeleton()
                    is UiLoadState.Ready -> HomeScreen(
                        dashboard = state.data,
                        completedDays = completedDays,
                        selectedCompletedDayTasks = selectedCompletedDayTasks,
                        onToggleTask = viewModel::toggleTask,
                        onProceedToNextNode = viewModel::requestAdvanceFromButton,
                        onCreateModuleClick = launchMarkdownPicker,
                        onOpenTemplateClick = { showTemplateDialog = true },
                        onOpenCompletedDay = viewModel::openCompletedDayDetails,
                        onCloseCompletedDay = viewModel::closeCompletedDayDetails
                    )
                }
            }

            composable(TopLevelDestination.MODULES.route) {
                when (val state = modulesState) {
                    is UiLoadState.Loading -> ModulesLoadingSkeleton()
                    is UiLoadState.Ready -> ModulesScreen(
                        modules = state.data,
                        onCreateModuleClick = launchMarkdownPicker,
                        onOpenTemplateClick = { showTemplateDialog = true },
                        onSwitchActive = viewModel::switchActiveModule,
                        onToggleArchive = viewModel::setModuleArchived,
                        onDeleteModule = viewModel::deleteModule
                    )
                }
            }

            composable(TopLevelDestination.ACTIVITY.route) {
                when (val calState = monthlyCalendarsState) {
                    is UiLoadState.Loading -> ActivityLoadingSkeleton()
                    is UiLoadState.Ready -> ActivityScreen(
                        dashboard = (dashboardState as? UiLoadState.Ready)?.data,
                        monthlyCalendars = calState.data,
                        firstLaunchDate = firstLaunchDate
                    )
                }
            }

            composable(TopLevelDestination.SETTINGS.route) {
                SettingsScreen(
                    activeModuleName = (dashboardState as? UiLoadState.Ready)?.data?.module?.name,
                    onExportBackupClick = launchExportBackup,
                    onRestoreBackupClick = launchRestoreBackup,
                    onResetActiveModule = viewModel::resetActiveModule,
                    onReplayWalkthroughClick = viewModel::replayOnboarding,
                    onShareAppClick = {
                        runCatching {
                            val shareText = "Check out N-Journey — an offline, self-paced Markdown learning roadmap & home-screen widget app for Android!\n\nDownload here: https://github.com/charan50-max/F-journey/releases/latest"
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "N-Journey Android App")
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            context.startActivity(Intent.createChooser(intent, "Share N-Journey"))
                        }
                    }
                )
            }
        }
    }

    when (val state = importDialogState) {
        is ImportDialogState.Idle -> Unit
        is ImportDialogState.Preview -> {
            ImportPreviewDialog(
                preview = state.parsed.preview,
                isImporting = isImporting,
                onCancel = viewModel::dismissImportDialog,
                onConfirm = viewModel::confirmImport
            )
        }
        is ImportDialogState.Error -> {
            ImportErrorDialog(
                errors = state.errors,
                onDismiss = viewModel::dismissImportDialog
            )
        }
    }

    when (val state = restoreDialogState) {
        is RestoreBackupDialogState.Idle -> Unit
        is RestoreBackupDialogState.Confirm -> {
            val preview = state.preview
            AlertDialog(
                onDismissRequest = viewModel::dismissRestoreDialog,
                title = { Text("Restore Local Backup?") },
                text = {
                    Text(
                        "Backup validated:\n" +
                            "• ${preview.moduleCount} module(s)\n" +
                            "• ${preview.taskCount} task(s)\n" +
                            "• ${preview.completionEventCount} activity event(s)\n\n" +
                            "Restoring will replace your current local progress."
                    )
                },
                confirmButton = {
                    Button(onClick = viewModel::confirmRestoreBackup) {
                        Text("Restore")
                    }
                },
                dismissButton = {
                    TextButton(onClick = viewModel::dismissRestoreDialog) {
                        Text("Cancel")
                    }
                }
            )
        }
        is RestoreBackupDialogState.Error -> {
            AlertDialog(
                onDismissRequest = viewModel::dismissRestoreDialog,
                title = { Text("Backup Restore Failed") },
                text = { Text(state.message) },
                confirmButton = {
                    Button(onClick = viewModel::dismissRestoreDialog) {
                        Text("OK")
                    }
                }
            )
        }
    }

    if (showTemplateDialog) {
        TemplateAndPromptDialog(
            onDismiss = { showTemplateDialog = false },
            onCopied = { msg -> viewModel.emitMessage(msg) }
        )
    }

    advancePromptState?.let { prompt ->
        val next = prompt.nextNodeNumber
        AlertDialog(
            onDismissRequest = viewModel::dismissAdvancePrompt,
            title = {
                Text(
                    if (next != null) "Node ${prompt.currentNodeNumber} Complete!"
                    else "Final Node Complete!"
                )
            },
            text = {
                Text(
                    if (next != null) {
                        "All tasks in Node ${prompt.currentNodeNumber} are checked. Do you want to proceed to Node $next? If you tapped by accident, choose Stay Here to uncheck a task."
                    } else {
                        "All tasks in the final node of \"${prompt.moduleName}\" are checked. Mark this module as completed?"
                    }
                )
            },
            confirmButton = {
                Button(onClick = viewModel::confirmAdvanceToNextNode) {
                    Text(if (next != null) "Proceed to Node $next" else "Complete Module")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissAdvancePrompt) {
                    Text("Stay Here")
                }
            }
        )
    }
}
