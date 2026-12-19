package com.firmwarejourney.app.widget

import android.content.Context

object WidgetUpdater {
    suspend fun refreshAllInstances(context: Context) {
        runCatching {
            FirmwareJourneyWidgetReceiver.updateAllWidgets(context.applicationContext)
        }
    }
}
