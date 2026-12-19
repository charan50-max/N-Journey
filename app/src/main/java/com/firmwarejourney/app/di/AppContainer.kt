package com.firmwarejourney.app.di

import android.content.Context
import com.firmwarejourney.app.data.local.FirmwareJourneyDatabase
import com.firmwarejourney.app.data.preferences.AppPreferences
import com.firmwarejourney.app.data.repository.FirmwareJourneyRepository
import com.firmwarejourney.app.data.storage.MarkdownFileStorage
import com.firmwarejourney.app.domain.backup.BackupManager
import com.firmwarejourney.app.domain.parser.MarkdownModuleParser
import com.firmwarejourney.app.domain.queue.ContributionGraphCalculator
import com.firmwarejourney.app.domain.queue.QueueEngine
import com.firmwarejourney.app.domain.queue.WidgetRefreshCallback
import com.firmwarejourney.app.domain.update.GitHubUpdateChecker

class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    @Volatile
    var widgetRefreshCallback: WidgetRefreshCallback = WidgetRefreshCallback.NoOp

    val database: FirmwareJourneyDatabase by lazy {
        FirmwareJourneyDatabase.getInstance(appContext)
    }

    val fileStorage: MarkdownFileStorage by lazy {
        MarkdownFileStorage(appContext)
    }

    val preferences: AppPreferences by lazy {
        AppPreferences(appContext)
    }

    val markdownParser: MarkdownModuleParser by lazy {
        MarkdownModuleParser()
    }

    val repository: FirmwareJourneyRepository by lazy {
        FirmwareJourneyRepository(
            database = database,
            fileStorage = fileStorage,
            preferences = preferences
        )
    }

    val queueEngine: QueueEngine by lazy {
        QueueEngine(
            database = database,
            widgetRefreshCallback = WidgetRefreshCallback {
                widgetRefreshCallback.refreshAllWidgets()
            }
        )
    }

    val contributionGraphCalculator: ContributionGraphCalculator by lazy {
        ContributionGraphCalculator(
            completionEventDao = database.completionEventDao()
        )
    }

    val backupManager: BackupManager by lazy {
        BackupManager(
            database = database,
            fileStorage = fileStorage,
            preferences = preferences,
            widgetRefreshCallback = WidgetRefreshCallback {
                widgetRefreshCallback.refreshAllWidgets()
            }
        )
    }

    val updateChecker: GitHubUpdateChecker by lazy {
        GitHubUpdateChecker(appContext)
    }
}
