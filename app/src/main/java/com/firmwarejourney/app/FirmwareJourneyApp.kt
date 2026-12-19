package com.firmwarejourney.app

import android.app.Application
import com.firmwarejourney.app.di.AppContainer
import com.firmwarejourney.app.domain.queue.WidgetRefreshCallback
import com.firmwarejourney.app.widget.WidgetUpdater

class FirmwareJourneyApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.widgetRefreshCallback = WidgetRefreshCallback {
            WidgetUpdater.refreshAllInstances(this)
        }
    }
}
