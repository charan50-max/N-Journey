package com.firmwarejourney.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.firmwarejourney.app.ui.activity.ActivityScreen
import com.firmwarejourney.app.ui.components.ImportErrorDialog
import com.firmwarejourney.app.ui.components.ImportPreviewDialog
import com.firmwarejourney.app.ui.home.HomeScreen
import com.firmwarejourney.app.ui.modules.ModulesScreen
import com.firmwarejourney.app.ui.settings.SettingsScreen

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
    viewModel: MainViewModel,
    onExportBackupClick: () -> Unit = { viewModel.emitMessage("Backup export will be enabled in Phase 7.") },
    onRestoreBackupClick: () -> Unit = { viewModel.emitMessage("Backup restore will be enabled in Phase 7.") }
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val dashboard by viewModel.activeDashboard.collectAsStateWithLifecycle()
    val modules by viewModel.moduleSummaries.collectAsStateWithLifecycle()
    val contributionWeeks by viewModel.contributionWeeks.collectAsStateWithLifecycle()
    val completedDays by viewModel.completedDaysForActiveModule.collectAsStateWithLifecycle()
    val selectedCompletedDayTasks by viewModel.selectedCompletedDayTasks.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val importDialogState by viewModel.importDialogState.collectAsStateWithLifecycle()
    val isImporting by viewModel.isImporting.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.snackbarMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // SAF picker for .md files (strict .md extension check enforced in MarkdownFileValidator)
    val markdownPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.handlePickedMarkdownUri(uri)
        }
    }

    val launchMarkdownPicker = {
        markdownPickerLauncher.launch(arrayOf("*/*"))
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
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
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = TopLevelDestination.HOME.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(TopLevelDestination.HOME.route) {
                HomeScreen(
                    dashboard = dashboard,
                    completedDays = completedDays,
                    selectedCompletedDayTasks = selectedCompletedDayTasks,
                    onToggleTask = viewModel::toggleTask,
                    onCreateModuleClick = launchMarkdownPicker,
                    onOpenCompletedDay = viewModel::openCompletedDayDetails,
                    onCloseCompletedDay = viewModel::closeCompletedDayDetails
                )
            }

            composable(TopLevelDestination.MODULES.route) {
                ModulesScreen(
                    modules = modules,
                    onCreateModuleClick = launchMarkdownPicker,
                    onSwitchActive = viewModel::switchActiveModule,
                    onToggleArchive = viewModel::setModuleArchived,
                    onDeleteModule = viewModel::deleteModule
                )
            }

            composable(TopLevelDestination.ACTIVITY.route) {
                ActivityScreen(
                    dashboard = dashboard,
                    contributionWeeks = contributionWeeks
                )
            }

            composable(TopLevelDestination.SETTINGS.route) {
                SettingsScreen(
                    themeMode = themeMode,
                    activeModuleName = dashboard?.module?.name,
                    onThemeSelected = viewModel::setThemeMode,
                    onExportBackupClick = onExportBackupClick,
                    onRestoreBackupClick = onRestoreBackupClick,
                    onResetActiveModule = viewModel::resetActiveModule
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
}
