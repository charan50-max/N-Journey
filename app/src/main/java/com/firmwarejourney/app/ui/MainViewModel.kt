package com.firmwarejourney.app.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.firmwarejourney.app.BuildConfig
import com.firmwarejourney.app.data.local.entity.ModuleDayEntity
import com.firmwarejourney.app.data.local.entity.ModuleTaskEntity
import com.firmwarejourney.app.di.AppContainer
import com.firmwarejourney.app.domain.backup.BackupPreview
import com.firmwarejourney.app.domain.backup.BackupValidationResult
import com.firmwarejourney.app.domain.model.ActiveModuleDashboard
import com.firmwarejourney.app.domain.model.ModuleSummary
import com.firmwarejourney.app.domain.parser.ParseResult
import com.firmwarejourney.app.domain.parser.ParseValidationError
import com.firmwarejourney.app.domain.queue.AdvanceNodeResult
import com.firmwarejourney.app.domain.queue.MonthlyContributionCalendar
import com.firmwarejourney.app.domain.queue.TaskToggleResult
import com.firmwarejourney.app.domain.update.AppUpdateInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

sealed interface UiLoadState<out T> {
    data object Loading : UiLoadState<Nothing>
    data class Ready<T>(val data: T) : UiLoadState<T>
}

sealed interface ImportDialogState {
    data object Idle : ImportDialogState
    data class Preview(val parsed: ParseResult.Success) : ImportDialogState
    data class Error(val errors: List<ParseValidationError>) : ImportDialogState
}

sealed interface RestoreBackupDialogState {
    data object Idle : RestoreBackupDialogState
    data class Confirm(val preview: BackupPreview) : RestoreBackupDialogState
    data class Error(val message: String) : RestoreBackupDialogState
}

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val container: AppContainer
) : ViewModel() {

    val activeDashboardState: StateFlow<UiLoadState<ActiveModuleDashboard?>> =
        container.queueEngine.observeActiveModuleDashboard()
            .map<ActiveModuleDashboard?, UiLoadState<ActiveModuleDashboard?>> { UiLoadState.Ready(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiLoadState.Loading)

    val moduleSummariesState: StateFlow<UiLoadState<List<ModuleSummary>>> =
        container.repository.observeModuleSummaries()
            .map<List<ModuleSummary>, UiLoadState<List<ModuleSummary>>> { UiLoadState.Ready(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiLoadState.Loading)

    val firstLaunchDate: StateFlow<LocalDate> = container.preferences.firstLaunchDate
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LocalDate.now())

    val onboardingCompletedState: StateFlow<UiLoadState<Boolean>> =
        container.preferences.hasCompletedOnboarding
            .map<Boolean, UiLoadState<Boolean>> { UiLoadState.Ready(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiLoadState.Loading)

    val monthlyContributionCalendarsState: StateFlow<UiLoadState<List<MonthlyContributionCalendar>>> =
        container.preferences.firstLaunchDate
            .flatMapLatest { startDate ->
                container.contributionGraphCalculator.observeMonthlyCalendars(startDate)
            }
            .map<List<MonthlyContributionCalendar>, UiLoadState<List<MonthlyContributionCalendar>>> {
                UiLoadState.Ready(it)
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiLoadState.Loading)

    private val _availableUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    val availableUpdate: StateFlow<AppUpdateInfo?> = _availableUpdate.asStateFlow()

    init {
        viewModelScope.launch {
            container.preferences.ensureFirstLaunchDateRecorded()
        }
        viewModelScope.launch {
            val update = withContext(Dispatchers.IO) {
                container.updateChecker.checkForUpdate(BuildConfig.VERSION_NAME)
            }
            if (update != null) {
                _availableUpdate.value = update
            }
        }
    }

    fun dismissUpdateBanner() {
        _availableUpdate.value = null
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            container.preferences.setOnboardingCompleted(true)
        }
    }

    fun replayOnboarding() {
        viewModelScope.launch {
            container.preferences.setOnboardingCompleted(false)
        }
    }

    val completedDaysForActiveModule: StateFlow<List<ModuleDayEntity>> =
        container.repository.observeActiveModule()
            .flatMapLatest { module ->
                if (module == null) flowOf(emptyList())
                else container.repository.observeCompletedDays(module.moduleId)
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _importDialogState = MutableStateFlow<ImportDialogState>(ImportDialogState.Idle)
    val importDialogState: StateFlow<ImportDialogState> = _importDialogState.asStateFlow()

    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    private val _selectedCompletedDayTasks = MutableStateFlow<Pair<ModuleDayEntity, List<ModuleTaskEntity>>?>(null)
    val selectedCompletedDayTasks: StateFlow<Pair<ModuleDayEntity, List<ModuleTaskEntity>>?> =
        _selectedCompletedDayTasks.asStateFlow()

    private val _restoreDialogState = MutableStateFlow<RestoreBackupDialogState>(RestoreBackupDialogState.Idle)
    val restoreDialogState: StateFlow<RestoreBackupDialogState> = _restoreDialogState.asStateFlow()

    private val _advancePromptState = MutableStateFlow<TaskToggleResult.ReadyToAdvance?>(null)
    val advancePromptState: StateFlow<TaskToggleResult.ReadyToAdvance?> = _advancePromptState.asStateFlow()

    fun exportBackupToUri(uri: Uri) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val backupJson = container.backupManager.createBackupJson()
                    container.fileStorage.writeTextToUri(uri, backupJson)
                }
                _snackbarMessages.tryEmit("Local progress backup exported.")
            } catch (e: Exception) {
                _snackbarMessages.tryEmit("Backup export failed: ${e.message ?: "Unknown error"}")
            }
        }
    }

    fun inspectBackupUriForRestore(uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    val rawJson = container.fileStorage.readTextFromUri(uri)
                    container.backupManager.validateBackupJson(rawJson)
                } catch (e: Exception) {
                    BackupValidationResult.Invalid("Could not read backup file: ${e.message ?: "Unknown error"}")
                }
            }
            _restoreDialogState.value = when (result) {
                is BackupValidationResult.Valid -> RestoreBackupDialogState.Confirm(result.preview)
                is BackupValidationResult.Invalid -> RestoreBackupDialogState.Error(result.message)
            }
        }
    }

    fun confirmRestoreBackup() {
        val current = _restoreDialogState.value as? RestoreBackupDialogState.Confirm ?: return
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    container.backupManager.restoreBackup(current.preview.payload)
                }
                _restoreDialogState.value = RestoreBackupDialogState.Idle
                _snackbarMessages.tryEmit("Progress backup restored (${current.preview.moduleCount} module(s)).")
            } catch (e: Exception) {
                _restoreDialogState.value = RestoreBackupDialogState.Error(
                    "Restore failed; existing local data was preserved. (${e.message ?: "Unknown error"})"
                )
            }
        }
    }

    fun dismissRestoreDialog() {
        _restoreDialogState.value = RestoreBackupDialogState.Idle
    }

    fun handlePickedMarkdownUri(uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    val displayName = container.fileStorage.resolveDisplayName(uri).orEmpty()
                    val content = container.fileStorage.readTextFromUri(uri)
                    container.markdownParser.parse(content, displayName)
                } catch (e: Exception) {
                    ParseResult.Failure(
                        listOf(
                            ParseValidationError(
                                lineNumber = null,
                                message = e.message ?: "Failed to read the selected file."
                            )
                        )
                    )
                }
            }
            _importDialogState.value = when (result) {
                is ParseResult.Success -> ImportDialogState.Preview(result)
                is ParseResult.Failure -> ImportDialogState.Error(result.errors)
            }
        }
    }

    fun dismissImportDialog() {
        _importDialogState.value = ImportDialogState.Idle
    }

    fun confirmImport() {
        val current = _importDialogState.value as? ImportDialogState.Preview ?: return
        if (_isImporting.value) return
        viewModelScope.launch {
            _isImporting.value = true
            try {
                val imported = withContext(Dispatchers.IO) {
                    container.repository.importParsedModule(
                        parsed = current.parsed,
                        activateImmediately = true
                    )
                }
                container.widgetRefreshCallback.refreshAllWidgets()
                _importDialogState.value = ImportDialogState.Idle
                _snackbarMessages.tryEmit("Imported \"${imported.name}\" (${imported.totalDays} nodes).")
            } catch (e: Exception) {
                _importDialogState.value = ImportDialogState.Error(
                    listOf(
                        ParseValidationError(
                            lineNumber = null,
                            message = "Database import failed: ${e.message ?: "Unknown error"}"
                        )
                    )
                )
            } finally {
                _isImporting.value = false
            }
        }
    }

    fun toggleTask(taskId: String) {
        viewModelScope.launch {
            when (val res = container.queueEngine.toggleTaskCompletion(taskId)) {
                is TaskToggleResult.ReadyToAdvance -> {
                    _advancePromptState.value = res
                }
                is TaskToggleResult.TaskUpdated -> {
                    // If user unchecked a task, clear any pending advance prompt
                    if (!res.isCompleted) {
                        _advancePromptState.value = null
                    }
                }
                is TaskToggleResult.Ignored -> Unit
            }
        }
    }

    fun requestAdvanceFromButton() {
        val dashboard = (activeDashboardState.value as? UiLoadState.Ready)?.data ?: return
        if (dashboard.dailyProgress.totalTasks > 0 &&
            dashboard.dailyProgress.completedTasks == dashboard.dailyProgress.totalTasks &&
            !dashboard.overallProgress.isModuleCompleted
        ) {
            val currentNum = dashboard.overallProgress.currentDayNumber
            val nextNum = if (currentNum < dashboard.overallProgress.totalDays) currentNum + 1 else null
            _advancePromptState.value = TaskToggleResult.ReadyToAdvance(
                moduleId = dashboard.module.moduleId,
                currentNodeNumber = currentNum,
                nextNodeNumber = nextNum,
                moduleName = dashboard.module.name
            )
        }
    }

    fun dismissAdvancePrompt() {
        _advancePromptState.value = null
    }

    fun confirmAdvanceToNextNode() {
        val prompt = _advancePromptState.value ?: return
        viewModelScope.launch {
            _advancePromptState.value = null
            when (val res = container.queueEngine.confirmAdvanceToNextNode(prompt.moduleId)) {
                is AdvanceNodeResult.Advanced -> {
                    _snackbarMessages.tryEmit(
                        "Node ${res.completedNodeNumber} completed. Node ${res.unlockedNodeNumber} unlocked!"
                    )
                }
                is AdvanceNodeResult.ModuleCompleted -> {
                    _snackbarMessages.tryEmit(
                        "Module \"${res.moduleName}\" completed (${res.totalNodes} nodes)!"
                    )
                }
                is AdvanceNodeResult.NotReady -> {
                    _snackbarMessages.tryEmit(res.reason)
                }
            }
        }
    }

    fun switchActiveModule(moduleId: String) {
        viewModelScope.launch {
            container.repository.switchActiveModule(moduleId)
            container.widgetRefreshCallback.refreshAllWidgets()
            _snackbarMessages.tryEmit("Switched active module.")
        }
    }

    fun setModuleArchived(moduleId: String, archived: Boolean) {
        viewModelScope.launch {
            container.repository.setModuleArchived(moduleId, archived)
            container.widgetRefreshCallback.refreshAllWidgets()
            _snackbarMessages.tryEmit(if (archived) "Module archived." else "Module restored.")
        }
    }

    fun deleteModule(moduleId: String) {
        viewModelScope.launch {
            container.repository.deleteModule(moduleId)
            container.widgetRefreshCallback.refreshAllWidgets()
            _snackbarMessages.tryEmit("Module deleted.")
        }
    }

    fun resetActiveModule(clearContributionHistory: Boolean = false) {
        val active = (activeDashboardState.value as? UiLoadState.Ready)?.data?.module ?: return
        viewModelScope.launch {
            container.queueEngine.resetModuleProgress(
                moduleId = active.moduleId,
                clearContributionHistory = clearContributionHistory
            )
            _snackbarMessages.tryEmit("Reset \"${active.name}\" back to Node 1.")
        }
    }

    fun openCompletedDayDetails(day: ModuleDayEntity) {
        viewModelScope.launch {
            val tasks = withContext(Dispatchers.IO) {
                container.repository.getTasksForDay(day.dayId)
            }
            _selectedCompletedDayTasks.value = day to tasks
        }
    }

    fun closeCompletedDayDetails() {
        _selectedCompletedDayTasks.value = null
    }

    fun emitMessage(message: String) {
        _snackbarMessages.tryEmit(message)
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(container) as T
        }
    }
}
